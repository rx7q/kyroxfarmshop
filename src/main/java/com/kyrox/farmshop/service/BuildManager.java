package com.kyrox.farmshop.service;

import com.kyrox.farmshop.KyroxFarmshopPlugin;
import com.kyrox.farmshop.model.BlockPlacement;
import com.kyrox.farmshop.model.BuildArea;
import com.kyrox.farmshop.model.FarmDefinition;
import com.kyrox.farmshop.model.PlacementResult;
import com.kyrox.farmshop.model.PreviewSession;
import com.kyrox.farmshop.model.Rotation;
import com.kyrox.farmshop.model.ToolData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

public final class BuildManager {
    private final KyroxFarmshopPlugin plugin;
    private final MessageService messages;
    private final ItemFactory items;
    private final ToolLedger ledger;
    private final ProtectionService protection;
    private final Map<UUID, BuildJob> jobs = new HashMap<>();
    private final Map<ChunkTicketKey, Integer> chunkTicketReferences = new HashMap<>();

    public BuildManager(KyroxFarmshopPlugin plugin, MessageService messages, ItemFactory items,
                        ToolLedger ledger, ProtectionService protection) {
        this.plugin = plugin;
        this.messages = messages;
        this.items = items;
        this.ledger = ledger;
        this.protection = protection;
    }

    public PlacementResult validatePlacement(Player player, FarmDefinition farm, Location origin, int rotation) {
        if (origin == null || origin.getWorld() == null) {
            return PlacementResult.invalid("invalid-placement", "world");
        }
        if (farm == null || !farm.available()) {
            return PlacementResult.invalid("farm-unavailable", farm == null ? "unknown" : farm.unavailableReason());
        }
        if (!player.hasPermission("farmdeployer.use") && !player.hasPermission("farmdeployer.bypass")) {
            return PlacementResult.invalid("no-permission", "use");
        }
        long playerJobs = jobs.values().stream().filter(job -> job.owner.equals(player.getUniqueId())).count();
        int maxActive = Math.max(1, plugin.getConfig().getInt("limits.max-active-builds-per-player", 1));
        if (playerJobs >= maxActive && !player.hasPermission("farmdeployer.bypass")) {
            return PlacementResult.invalid("build-already-in-progress", "player");
        }
        int maxActiveBuilds = Math.max(1, plugin.getConfig().getInt("limits.max-active-builds", 4));
        if (jobs.size() >= maxActiveBuilds) {
            return PlacementResult.invalid("build-capacity-reached", String.valueOf(maxActiveBuilds));
        }
        long activeBlocks = jobs.values().stream().mapToLong(BuildJob::totalBlocks).sum();
        long maxActiveBlocks = Math.max(1L, plugin.getConfig().getLong("limits.max-active-build-blocks", 5_000L));
        if (activeBlocks + deploymentStepCount(farm) > maxActiveBlocks) {
            return PlacementResult.invalid("build-capacity-reached", String.valueOf(maxActiveBlocks));
        }
        int maxBlocks = plugin.getConfig().getInt("limits.max-template-blocks", 100_000);
        long volume = (long) Rotation.width(farm, rotation) * farm.length() * farm.height();
        if (farm.blockCount() > maxBlocks || volume > maxBlocks) {
            return PlacementResult.invalid("farm-too-large", String.valueOf(maxBlocks));
        }
        World world = origin.getWorld();
        BuildArea area = BuildArea.from(world, origin, farm, rotation);
        if (area.minY() < world.getMinHeight() || area.maxY() >= world.getMaxHeight()) {
            return PlacementResult.invalid("invalid-placement", "height");
        }
        if (!chunksLoaded(world, area)) {
            return PlacementResult.invalid("chunks-not-loaded", "chunks");
        }
        if (plugin.getConfig().getBoolean("placement.respect-world-border", true)
                && !insideBorder(world, area)) {
            return PlacementResult.invalid("outside-world-border", "border");
        }
        for (BuildJob existing : jobs.values()) {
            if (existing.area.overlaps(area)) {
                return PlacementResult.invalid("area-reserved", "reserved");
            }
        }
        if (!canBuildArea(player, world, area)) {
            return PlacementResult.invalid("protected-area", "claims");
        }
        Set<Material> replaceable = replaceableMaterials();
        for (BlockPlacement placement : Rotation.transform(farm, rotation)) {
            Block block = world.getBlockAt(origin.getBlockX() + placement.x(),
                    origin.getBlockY() + placement.y(), origin.getBlockZ() + placement.z());
            if (!replaceable.contains(block.getType())) {
                return PlacementResult.invalid("space-occupied", block.getType().name());
            }
        }
        return PlacementResult.ok();
    }

    private boolean canBuildArea(Player player, World world, BuildArea area) {
        int step = 6;
        for (int x = area.minX(); x <= area.maxX(); x += step) {
            for (int z = area.minZ(); z <= area.maxZ(); z += step) {
                if (!protection.canBuild(player, new Location(world, x, area.minY(), z))) return false;
                if (!protection.canBuild(player, new Location(world, x, area.maxY(), z))) return false;
            }
        }
        if (!protection.canBuild(player, new Location(world, area.maxX(), area.minY(), area.maxZ()))) return false;
        if (!protection.canBuild(player, new Location(world, area.maxX(), area.maxY(), area.maxZ()))) return false;
        return true;
    }

    private boolean chunksLoaded(World world, BuildArea area) {
        int minChunkX = area.minX() >> 4;
        int maxChunkX = area.maxX() >> 4;
        int minChunkZ = area.minZ() >> 4;
        int maxChunkZ = area.maxZ() >> 4;
        for (int x = minChunkX; x <= maxChunkX; x++) {
            for (int z = minChunkZ; z <= maxChunkZ; z++) {
                if (!world.isChunkLoaded(x, z)) return false;
            }
        }
        return true;
    }

    private boolean insideBorder(World world, BuildArea area) {
        int[] xs = {area.minX(), area.maxX()};
        int[] zs = {area.minZ(), area.maxZ()};
        for (int x : xs) for (int z : zs) {
            if (!world.getWorldBorder().isInside(new Location(world, x + 0.5, area.minY(), z + 0.5))) return false;
        }
        return true;
    }

    private Set<Material> replaceableMaterials() {
        Set<Material> result = new HashSet<>();
        for (String name : plugin.getConfig().getStringList("placement.replaceable-materials")) {
            Material material = Material.matchMaterial(name);
            if (material != null) result.add(material);
        }
        result.add(Material.AIR);
        Material grass = Material.matchMaterial("GRASS");
        if (grass != null) result.add(grass);
        Material shortGrass = Material.matchMaterial("SHORT_GRASS");
        if (shortGrass != null) result.add(shortGrass);
        return result;
    }

    private int maxBlocksPerTick(BuildJob job) {
        int legacyDefault = plugin.getConfig().getInt("performance.max-blocks-per-tick", 64);
        int configuredDefault = plugin.getConfig().getInt("performance.default-blocks-per-tick", legacyDefault);
        int farmLimit = job.farm.maxBlocksPerTick() > 0
                ? job.farm.maxBlocksPerTick() : configuredDefault;
        int hardLimit = Math.max(1,
                plugin.getConfig().getInt("performance.hard-max-blocks-per-tick", 256));
        return Math.max(1, Math.min(farmLimit, hardLimit));
    }

    private long maxPlacementNanos() {
        long millis = Math.max(1L, plugin.getConfig().getLong("performance.max-millis-per-tick", 2L));
        return millis * 1_000_000L;
    }

    public boolean start(Player player, PreviewSession session) {
        FarmDefinition farm = session.farm();
        PlacementResult validation = validatePlacement(player, farm, session.origin(), session.rotation());
        if (!validation.valid()) {
            messages.send(player, validation.messageKey(), Map.of("detail", validation.detail() == null ? "" : validation.detail()));
            return false;
        }
        ItemStack toolStack = findExactTool(player, session.toolId());
        ToolData tool = items.read(toolStack);
        if (tool == null || !items.isValidFor(player, toolStack, farm)
                || !tool.toolId().equals(session.toolId())) {
            messages.send(player, "invalid-tool");
            return false;
        }
        if (!ledger.reserve(tool.toolId(), player.getUniqueId(), farm.id())) {
            messages.send(player, "invalid-tool");
            return false;
        }
        ItemStack rollbackTool = toolStack.clone();
        if (!items.removeExact(player, tool.toolId())) {
            ledger.release(tool.toolId(), player.getUniqueId(), farm.id());
            messages.send(player, "invalid-tool");
            return false;
        }
        World world = session.origin().getWorld();
        BuildArea area = BuildArea.from(world, session.origin(), farm, session.rotation());
        List<WorldBlock> structuralBlocks = new ArrayList<>();
        List<WorldBlock> fluidBlocks = new ArrayList<>();
        List<WorldBlock> aquaticBlocks = new ArrayList<>();
        for (BlockPlacement placement : Rotation.transform(farm, session.rotation())) {
            Location location = session.origin().clone().add(placement.x(), placement.y(), placement.z());
            Block block = world.getBlockAt(location);
            BlockData before = block.getBlockData().clone();
            BlockData after = placement.data().clone();
            if (after instanceof Waterlogged waterlogged && waterlogged.isWaterlogged()) {
                BlockData dry = after.clone();
                ((Waterlogged) dry).setWaterlogged(false);
                structuralBlocks.add(new WorldBlock(location, before, dry));
                fluidBlocks.add(new WorldBlock(location, dry.clone(), after));
            } else if (isFluid(after.getMaterial())) {
                fluidBlocks.add(new WorldBlock(location, before, after));
            } else if (isAquatic(after.getMaterial())) {
                aquaticBlocks.add(new WorldBlock(location, before, after));
            } else {
                structuralBlocks.add(new WorldBlock(location, before, after));
            }
        }
        // Water/lava and waterlogged states must exist before aquatic blocks receive physics.
        fluidBlocks.addAll(aquaticBlocks);
        BuildJob job = new BuildJob(player.getUniqueId(), player.getName(), tool.toolId(), farm, area,
                structuralBlocks, fluidBlocks,
                Math.max(1L, farm.buildTimeSeconds() * 20L));
        jobs.put(player.getUniqueId(), job);
        try {
            retainChunks(job);
            pushPlayers(job);
            if (plugin.getConfig().getBoolean("progress-display.bossbar.enabled", true)) {
                org.bukkit.boss.BarColor barColor = org.bukkit.boss.BarColor.GREEN;
                try {
                    barColor = org.bukkit.boss.BarColor.valueOf(plugin.getConfig().getString("progress-display.bossbar.color", "GREEN").toUpperCase(Locale.ROOT));
                } catch (Exception ignored) {}
                org.bukkit.boss.BarStyle barStyle = org.bukkit.boss.BarStyle.SOLID;
                try {
                    barStyle = org.bukkit.boss.BarStyle.valueOf(plugin.getConfig().getString("progress-display.bossbar.style", "SOLID").toUpperCase(Locale.ROOT));
                } catch (Exception ignored) {}
                job.bossBar = Bukkit.createBossBar(messages.get("progress-bossbar", Map.of(
                        "farm", MessageService.color(farm.displayName()), "percent", "0", "time", formatTime(job.durationTicks))),
                        barColor, barStyle);
                job.bossBar.addPlayer(player);
            }
            Location center = session.origin().clone().add(Rotation.width(farm, session.rotation()) / 2.0,
                    farm.height() + 1.5, Rotation.length(farm, session.rotation()) / 2.0);
            job.display = world.spawn(center, TextDisplay.class, display -> {
                display.text(MessageService.component(messages.get("progress-hologram", Map.of(
                        "farm", farm.displayName(), "percent", "0", "time", formatTime(job.durationTicks)))));
                display.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                display.setSeeThrough(true);
                display.setShadowed(true);
                display.setPersistent(false);
            });
            job.task = new BuildTask(job).runTaskTimer(plugin, 1L, 1L);
            SoundService.play(player, plugin.getConfig().getString("progress-display.sounds.build-start", "BLOCK_ANVIL_USE"), 1.0f, 1.0f);
            messages.send(player, "build-confirmed", Map.of("farm", farm.displayName(), "time", formatTime(job.durationTicks)));
            return true;
        } catch (RuntimeException exception) {
            jobs.remove(player.getUniqueId());
            ledger.release(tool.toolId(), player.getUniqueId(), farm.id());
            player.getInventory().addItem(rollbackTool);
            cleanupUi(job);
            plugin.getLogger().severe("Could not start build for " + player.getName() + ": " + exception.getMessage());
            return false;
        }
    }

    private ItemStack findExactTool(Player player, UUID id) {
        for (org.bukkit.inventory.ItemStack item : player.getInventory().getContents()) {
            ToolData data = items.read(item);
            if (data != null && data.toolId().equals(id)) return item;
        }
        return null;
    }

    public boolean isReserved(Location location) {
        for (BuildJob job : jobs.values()) if (job.area.contains(location)) return true;
        return false;
    }

    public boolean hasBuild(UUID player) { return jobs.containsKey(player); }
    public int activeCount() { return jobs.size(); }

    /** Pushes a player out of an active build footprint without teleporting them. */
    public boolean pushOut(Player player) {
        return pushOut(player, player.getLocation());
    }

    /** Uses the pending movement destination so entrants are pushed immediately. */
    public boolean pushOut(Player player, Location destination) {
        for (BuildJob job : jobs.values()) {
            if (job.area.contains(destination)) {
                pushPlayer(job, player, destination);
                return true;
            }
        }
        return false;
    }

    public void handleQuit(Player player) {
        BuildJob job = jobs.get(player.getUniqueId());
        if (job != null && job.bossBar != null) job.bossBar.removePlayer(player);
    }

    public void handleJoin(Player player) {
        BuildJob job = jobs.get(player.getUniqueId());
        if (job != null && job.bossBar != null) job.bossBar.addPlayer(player);
    }

    public boolean cancel(UUID owner, boolean rollback) {
        BuildJob job = jobs.remove(owner);
        if (job == null) return false;
        if (job.task != null) job.task.cancel();
        ledger.consume(job.toolId, job.owner, job.farm.id());
        if (rollback) rollback(job);
        cleanupUi(job);
        Player player = Bukkit.getPlayer(owner);
        if (player != null) {
            messages.send(player, "build-cancelled", Map.of("farm", job.farm.displayName()));
            SoundService.play(player, plugin.getConfig().getString("progress-display.sounds.build-cancel", "BLOCK_NOTE_BLOCK_BASS"), 1.0f, 1.0f);
        }
        return true;
    }

    private void rollback(BuildJob job) {
        for (int index = job.placedBlocks.size() - 1; index >= 0; index--) {
            WorldBlock block = job.placedBlocks.get(index);
            if (block.location.getBlock().getType() == block.after.getMaterial()) {
                block.location.getBlock().setBlockData(block.before, false);
            }
        }
    }

    public void shutdown(boolean rollback) {
        for (UUID owner : List.copyOf(jobs.keySet())) cancel(owner, rollback);
    }

    @SuppressWarnings("deprecation")
    private void finish(BuildJob job) {
        jobs.remove(job.owner);
        ledger.consume(job.toolId, job.owner, job.farm.id());
        cleanupUi(job);
        Player player = Bukkit.getPlayer(job.owner);
        if (player != null) {
            messages.send(player, "build-completed", Map.of("farm", job.farm.displayName()));
            if (plugin.getConfig().getBoolean("progress-display.title-on-complete.enabled", true)) {
                String title = plugin.getConfig().getString("progress-display.title-on-complete.title", "&a&lFARM COMPLETED!");
                String subtitle = plugin.getConfig().getString("progress-display.title-on-complete.subtitle", "&f%farm% &7has been successfully built.")
                        .replace("%farm%", job.farm.displayName());
                int fadeIn = plugin.getConfig().getInt("progress-display.title-on-complete.fade-in", 10);
                int stay = plugin.getConfig().getInt("progress-display.title-on-complete.stay", 60);
                int fadeOut = plugin.getConfig().getInt("progress-display.title-on-complete.fade-out", 20);
                player.sendTitle(MessageService.color(title), MessageService.color(subtitle), fadeIn, stay, fadeOut);
            }
            SoundService.play(player, plugin.getConfig().getString("progress-display.sounds.build-complete", "UI_TOAST_CHALLENGE_COMPLETE"), 1.0f, 1.0f);
        }
    }

    private void cleanupUi(BuildJob job) {
        if (job.bossBar != null) job.bossBar.removeAll();
        if (job.display != null && !job.display.isDead()) job.display.remove();
        releaseChunks(job);
    }

    private boolean isFluid(Material material) {
        return material == Material.WATER || material == Material.LAVA;
    }

    private boolean isAquatic(Material material) {
        return switch (material.name()) {
            case "KELP", "KELP_PLANT", "SEAGRASS", "TALL_SEAGRASS", "BUBBLE_COLUMN" -> true;
            default -> false;
        };
    }

    private long deploymentStepCount(FarmDefinition farm) {
        long steps = farm.blockCount();
        for (BlockPlacement placement : farm.placements()) {
            if (placement.data() instanceof Waterlogged waterlogged && waterlogged.isWaterlogged()) {
                steps++;
            }
        }
        return steps;
    }

    private void retainChunks(BuildJob job) {
        World world = Bukkit.getWorld(job.area.worldId());
        if (world == null) throw new IllegalStateException("Build world is unavailable");
        for (int x = job.area.minX() >> 4; x <= job.area.maxX() >> 4; x++) {
            for (int z = job.area.minZ() >> 4; z <= job.area.maxZ() >> 4; z++) {
                ChunkTicketKey key = new ChunkTicketKey(job.area.worldId(), x, z);
                int references = chunkTicketReferences.getOrDefault(key, 0);
                if (references == 0 && !world.addPluginChunkTicket(x, z, plugin)) {
                    throw new IllegalStateException("Could not retain build chunk " + x + ',' + z);
                }
                chunkTicketReferences.put(key, references + 1);
                job.chunkTickets.add(key);
            }
        }
    }

    private void releaseChunks(BuildJob job) {
        for (ChunkTicketKey key : job.chunkTickets) {
            Integer references = chunkTicketReferences.get(key);
            if (references == null) continue;
            if (references > 1) {
                chunkTicketReferences.put(key, references - 1);
                continue;
            }
            chunkTicketReferences.remove(key);
            World world = Bukkit.getWorld(key.worldId);
            if (world != null) world.removePluginChunkTicket(key.x, key.z, plugin);
        }
        job.chunkTickets.clear();
    }

    private void pushPlayers(BuildJob job) {
        if (!plugin.getConfig().getBoolean("placement.push-players.enabled", true)) return;
        World world = Bukkit.getWorld(job.area.worldId());
        if (world == null) return;
        for (Player player : world.getPlayers()) {
            if (job.area.contains(player.getLocation())) pushPlayer(job, player, player.getLocation());
        }
    }

    private void pushPlayer(BuildJob job, Player player, Location reference) {
        if (!plugin.getConfig().getBoolean("placement.push-players.enabled", true)
                || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        double centerX = (job.area.minX() + job.area.maxX() + 1) / 2.0D;
        double centerZ = (job.area.minZ() + job.area.maxZ() + 1) / 2.0D;
        Vector direction = reference.toVector()
                .subtract(new Vector(centerX, reference.getY(), centerZ));
        direction.setY(0.0D);
        if (direction.lengthSquared() < 0.01D) {
            double angle = Math.floorMod(player.getUniqueId().hashCode(), 360) * Math.PI / 180.0D;
            direction.setX(Math.cos(angle)).setZ(Math.sin(angle));
        }
        double horizontal = Math.max(0.1D,
                plugin.getConfig().getDouble("placement.push-players.horizontal-force", 1.1D));
        double vertical = Math.max(0.0D,
                plugin.getConfig().getDouble("placement.push-players.vertical-force", 0.45D));
        direction.normalize().multiply(horizontal).setY(vertical);
        player.setVelocity(direction);
        player.setFallDistance(0.0F);
    }

    private String formatTime(long ticks) {
        long seconds = Math.max(0, ticks / 20L);
        return String.format("%02d:%02d", seconds / 60L, seconds % 60L);
    }

    private final class BuildTask extends BukkitRunnable {
        private final BuildJob job;

        private BuildTask(BuildJob job) { this.job = job; }

        @Override public void run() {
            try {
                tick();
            } catch (RuntimeException exception) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Build task failed for " + job.owner, exception);
                BuildManager.this.cancel(job.owner, true);
            }
        }

        private void tick() {
            if (!plugin.isEnabled() || !jobs.containsKey(job.owner)) {
                cancel();
                return;
            }
            job.elapsedTicks++;
            if (job.elapsedTicks == 1L || job.elapsedTicks % 5L == 0L) pushPlayers(job);
            long target = ExactBuildTiming.targetBlocks(
                    job.structuralBlocks.size(), job.durationTicks, job.elapsedTicks);
            placeStructuralBatch(job, target);
            if (job.elapsedTicks >= job.durationTicks
                    && job.structuralPlaced >= job.structuralBlocks.size()) {
                if (job.activationCursor < job.structuralBlocks.size()) activateBatch(job);
                else placeFluidBatch(job);
            }
            if (job.elapsedTicks % 10L == 0L || job.elapsedTicks >= job.durationTicks
                    || job.processedBlocks() >= job.totalBlocks()) {
                double progress = job.totalBlocks() == 0 ? 1.0
                        : Math.min(1.0, job.processedBlocks() / (double) job.totalBlocks());
                String percent = String.valueOf((int) Math.round(progress * 100.0));
                String time = formatTime(job.durationTicks - job.elapsedTicks);
                if (job.bossBar != null) {
                    job.bossBar.setProgress(progress);
                    job.bossBar.setTitle(messages.get("progress-bossbar", Map.of(
                            "farm", MessageService.color(job.farm.displayName()), "percent", percent, "time", time)));
                }
                if (job.display != null && !job.display.isDead()) {
                    job.display.text(MessageService.component(messages.get("progress-hologram", Map.of(
                            "farm", job.farm.displayName(), "percent", percent, "time", time))));
                }
                if (plugin.getConfig().getBoolean("progress-display.actionbar.enabled", true)) {
                    Player ownerPlayer = Bukkit.getPlayer(job.owner);
                    if (ownerPlayer != null && ownerPlayer.isOnline()) {
                        int barLen = plugin.getConfig().getInt("progress-display.actionbar.bar-length", 20);
                        String bar = buildProgressBar(progress, barLen);
                        String format = plugin.getConfig().getString("progress-display.actionbar.format",
                                "&e&l%farm% &8» &a%percent%% &8[&f%bar%&8] &7%time% left");
                        String actionbarText = format
                                .replace("%farm%", job.farm.displayName())
                                .replace("%percent%", percent)
                                .replace("%bar%", bar)
                                .replace("%time%", time);
                        ownerPlayer.sendActionBar(MessageService.component(actionbarText));
                    }
                }
            }
            if (job.elapsedTicks >= job.durationTicks
                    && job.structuralPlaced >= job.structuralBlocks.size()
                    && job.activationCursor >= job.structuralBlocks.size()
                    && job.fluidPlaced >= job.fluidBlocks.size()) {
                finish(job);
                cancel();
            }
        }

        private String buildProgressBar(double progress, int length) {
            int safeLength = Math.max(5, Math.min(50, length));
            int completed = (int) Math.round(progress * safeLength);
            completed = Math.max(0, Math.min(safeLength, completed));
            int remaining = safeLength - completed;
            String compColor = plugin.getConfig().getString("progress-display.actionbar.bar-completed-color", "&a");
            String remColor = plugin.getConfig().getString("progress-display.actionbar.bar-remaining-color", "&7");
            String ch = plugin.getConfig().getString("progress-display.actionbar.bar-character", "■");
            return compColor + ch.repeat(completed) + remColor + ch.repeat(remaining);
        }

        /**
         * Place a bounded batch on the server thread. The time guard protects
         * the tick even when a schematic contains many block entities or
         * causes more expensive block-state updates than usual.
         */
        private void placeStructuralBatch(BuildJob job, long target) {
            int placedThisTick = 0;
            long deadline = System.nanoTime() + maxPlacementNanos();
            Set<Material> replaceable = replaceableMaterials();
            while (job.structuralPlaced < target
                    && job.structuralPlaced < job.structuralBlocks.size()
                    && placedThisTick < maxBlocksPerTick(job)) {
                if (placedThisTick > 0 && System.nanoTime() >= deadline) break;
                WorldBlock worldBlock = job.structuralBlocks.get(job.structuralPlaced);
                Block current = worldBlock.location.getBlock();
                if (!current.getBlockData().matches(worldBlock.after)) {
                    if (!replaceable.contains(current.getType())) {
                        throw new IllegalStateException("Build space became occupied at " + worldBlock.location);
                    }
                    current.setBlockData(worldBlock.after, false);
                }
                job.structuralPlaced++;
                job.placedBlocks.add(worldBlock);
                placedThisTick++;
            }
        }

        /** Place source fluids only after the structure and mechanism refresh are complete. */
        private void placeFluidBatch(BuildJob job) {
            int placedThisTick = 0;
            long deadline = System.nanoTime() + maxPlacementNanos();
            Set<Material> replaceable = replaceableMaterials();
            while (job.fluidPlaced < job.fluidBlocks.size()
                    && placedThisTick < maxBlocksPerTick(job)) {
                if (placedThisTick > 0 && System.nanoTime() >= deadline) break;
                WorldBlock worldBlock = job.fluidBlocks.get(job.fluidPlaced);
                Block current = worldBlock.location.getBlock();
                if (!current.getBlockData().matches(worldBlock.after)) {
                    boolean expectedIntermediate = current.getBlockData().matches(worldBlock.before);
                    if (!expectedIntermediate && !replaceable.contains(current.getType())) {
                        throw new IllegalStateException("Fluid space became occupied at " + worldBlock.location);
                    }
                    // Physics must be true here. This schedules the normal fluid
                    // ticks that were missing when liquid blocks were pasted silently.
                    current.setBlockData(worldBlock.after, true);
                } else if (isFluid(current.getType())) {
                    // Re-apply an existing source with physics to wake a fluid that
                    // came from a previous no-physics paste.
                    current.setBlockData(current.getBlockData(), true);
                }
                job.fluidPlaced++;
                job.placedBlocks.add(worldBlock);
                placedThisTick++;
            }
        }

        /**
         * A schematic paste intentionally disables physics while placing blocks
         * to avoid cascading redstone and liquid updates on every block. Once
         * the complete structure exists, give only mechanism blocks one bounded
         * neighbour update so observers, pistons, dispensers and hoppers wake up
         * without causing a large end-of-build burst.
         */
        private void activateBatch(BuildJob job) {
            int checkedThisTick = 0;
            long deadline = System.nanoTime() + maxPlacementNanos();
            while (job.activationCursor < job.structuralBlocks.size()
                    && checkedThisTick < maxBlocksPerTick(job)) {
                if (checkedThisTick > 0 && System.nanoTime() >= deadline) break;
                WorldBlock worldBlock = job.structuralBlocks.get(job.activationCursor++);
                if (!needsPhysics(worldBlock.after.getMaterial())) {
                    checkedThisTick++;
                    continue;
                }
                Block current = worldBlock.location.getBlock();
                if (current.getType() == worldBlock.after.getMaterial()) {
                    current.setBlockData(current.getBlockData(), true);
                }
                checkedThisTick++;
            }
        }

        private boolean needsPhysics(Material material) {
            return switch (material.name()) {
                case "REDSTONE_WIRE", "REPEATER", "COMPARATOR", "REDSTONE_TORCH",
                        "REDSTONE_WALL_TORCH", "REDSTONE_BLOCK", "LEVER", "STONE_BUTTON",
                        "POLISHED_BLACKSTONE_BUTTON", "OAK_BUTTON", "SPRUCE_BUTTON",
                        "BIRCH_BUTTON", "JUNGLE_BUTTON", "ACACIA_BUTTON", "DARK_OAK_BUTTON",
                        "MANGROVE_BUTTON", "CHERRY_BUTTON", "BAMBOO_BUTTON",
                        "CRIMSON_BUTTON", "WARPED_BUTTON", "STONE_PRESSURE_PLATE",
                        "LIGHT_WEIGHTED_PRESSURE_PLATE", "HEAVY_WEIGHTED_PRESSURE_PLATE",
                        "OAK_PRESSURE_PLATE", "SPRUCE_PRESSURE_PLATE", "BIRCH_PRESSURE_PLATE",
                        "JUNGLE_PRESSURE_PLATE", "ACACIA_PRESSURE_PLATE", "DARK_OAK_PRESSURE_PLATE",
                        "MANGROVE_PRESSURE_PLATE", "CHERRY_PRESSURE_PLATE", "BAMBOO_PRESSURE_PLATE",
                        "CRIMSON_PRESSURE_PLATE", "WARPED_PRESSURE_PLATE", "PISTON",
                        "STICKY_PISTON", "OBSERVER", "DISPENSER", "DROPPER", "HOPPER",
                        "TRIPWIRE", "TRIPWIRE_HOOK", "TARGET", "DAYLIGHT_DETECTOR",
                        "ACTIVATOR_RAIL", "DETECTOR_RAIL", "POWERED_RAIL" -> true;
                default -> false;
            };
        }
    }

    private static final class BuildJob {
        private final UUID owner;
        private final String ownerName;
        private final UUID toolId;
        private final FarmDefinition farm;
        private final BuildArea area;
        private final List<WorldBlock> structuralBlocks;
        private final List<WorldBlock> fluidBlocks;
        private final List<WorldBlock> placedBlocks = new ArrayList<>();
        private final Set<ChunkTicketKey> chunkTickets = new HashSet<>();
        private final long durationTicks;
        private long elapsedTicks;
        private int structuralPlaced;
        private int fluidPlaced;
        private int activationCursor;
        private BukkitTask task;
        private BossBar bossBar;
        private TextDisplay display;

        private BuildJob(UUID owner, String ownerName, UUID toolId, FarmDefinition farm, BuildArea area,
                         List<WorldBlock> structuralBlocks, List<WorldBlock> fluidBlocks,
                         long durationTicks) {
            this.owner = owner;
            this.ownerName = ownerName;
            this.toolId = toolId;
            this.farm = farm;
            this.area = area;
            this.structuralBlocks = List.copyOf(structuralBlocks);
            this.fluidBlocks = List.copyOf(fluidBlocks);
            this.durationTicks = durationTicks;
        }

        private int totalBlocks() { return structuralBlocks.size() + fluidBlocks.size(); }
        private int processedBlocks() { return structuralPlaced + fluidPlaced; }
    }

    private record ChunkTicketKey(UUID worldId, int x, int z) { }
    private record WorldBlock(Location location, BlockData before, BlockData after) { }
}
