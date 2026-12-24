package com.kyrox.farmshop.service;

import com.kyrox.farmshop.model.BlockPlacement;
import com.kyrox.farmshop.model.FarmDefinition;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class FarmRegistry {
    private static final Set<String> DEFAULT_ENABLED_FARMS = Set.of(
            "kelp_farm", "bonemeal_farm", "sea_pickle_farm", "sugar_cane_farm");
    private final JavaPlugin plugin;
    private final SchematicService schematics;
    private final Map<String, FarmDefinition> farms = new LinkedHashMap<>();

    public FarmRegistry(JavaPlugin plugin) {
        this.plugin = plugin;
        this.schematics = new SchematicService(plugin);
    }

    public void reload() {
        File folder = new File(plugin.getDataFolder(), "farms");
        if (!folder.exists() && !folder.mkdirs()) {
            plugin.getLogger().warning("Could not create farms directory: " + folder.getAbsolutePath());
        }
        Map<String, FarmDefinition> loaded = new LinkedHashMap<>();
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files != null) {
            java.util.Arrays.sort(files, Comparator.comparing(File::getName));
            for (File file : files) {
                FileConfiguration metadata = YamlConfiguration.loadConfiguration(file);
                String candidateId = safeId(metadata.getString("id", stripExtension(file.getName())));
                if (!isEnabled(candidateId)) continue;
                FarmDefinition farm = load(file);
                if (farm != null) {
                    if (loaded.putIfAbsent(farm.id(), farm) != null) {
                        plugin.getLogger().warning("Duplicate farm id ignored: " + farm.id());
                    }
                }
            }
        }
        farms.clear();
        farms.putAll(loaded);
        plugin.getLogger().info("Loaded " + farms.size() + " farm definitions.");
    }

    private boolean isEnabled(String id) {
        List<String> configured = plugin.getConfig().getStringList("enabled-farms");
        if (configured.isEmpty()) return DEFAULT_ENABLED_FARMS.contains(id);
        return configured.stream().map(value -> value.toLowerCase(Locale.ROOT)).anyMatch(id::equals);
    }

    private FarmDefinition load(File file) {
        FileConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        String id = safeId(yaml.getString("id", stripExtension(file.getName())));
        String displayName = yaml.getString("displayName", "&f" + id);
        String description = yaml.getString("description", "A configurable farm.");
        String outputType = yaml.getString("outputType", "Mixed resources");
        double price = yaml.getDouble("price", 0.0D);
        Material icon = material(yaml.getString("icon", "CHEST"), Material.CHEST);
        String schematic = yaml.getString("schematic", "");
        int width = yaml.getInt("width", 1);
        int length = yaml.getInt("length", 1);
        int height = yaml.getInt("height", 1);
        int buildTime = yaml.getInt("buildTimeSeconds", plugin.getConfig().getInt("build-time-seconds", 300));
        int maxBlocksPerTick = yaml.getInt("maxBlocksPerTick",
                plugin.getConfig().getInt("performance.default-blocks-per-tick",
                        plugin.getConfig().getInt("performance.max-blocks-per-tick", 64)));
        int guiSlot = yaml.getInt("guiSlot", 0);
        String sourceUrl = yaml.getString("sourceUrl", "");
        double estimatedMaterialCost = yaml.getDouble("estimatedMaterialCost", 0.0D);
        double estimatedMoneyPerHour = yaml.getDouble("estimatedMoneyPerHour", 0.0D);
        int moneySpeedRating = yaml.getInt("moneySpeedRating", 0);
        String requirements = yaml.getString("requirements", "Not specified");
        String reason = null;

        if (price < 0 || !Double.isFinite(price)) reason = "price must be non-negative";
        if (estimatedMaterialCost < 0 || !Double.isFinite(estimatedMaterialCost)) reason = "estimatedMaterialCost must be non-negative";
        if (estimatedMoneyPerHour < 0 || !Double.isFinite(estimatedMoneyPerHour)) reason = "estimatedMoneyPerHour must be non-negative";
        if (moneySpeedRating < 0 || moneySpeedRating > 5) reason = "moneySpeedRating must be between 0 and 5";
        if (width < 1 || length < 1 || height < 1) reason = "dimensions must be positive";
        if (buildTime < 1) reason = "buildTimeSeconds must be positive";
        if (maxBlocksPerTick < 1) reason = "maxBlocksPerTick must be positive";
        if (guiSlot < 0 || guiSlot > 54) reason = "guiSlot must be between 0 and 54";

        List<BlockPlacement> placements = new ArrayList<>();
        String schematicPath = schematic == null ? "" : schematic.trim();
        if (!schematicPath.isEmpty()) {
            Path farmsRoot = new File(plugin.getDataFolder(), "farms").toPath().toAbsolutePath().normalize();
            Path requested = farmsRoot.resolve(schematicPath).normalize();
            if (!requested.startsWith(farmsRoot)) {
                reason = "schematic path escapes the farms directory";
                requested = farmsRoot.resolve("__invalid__.schem");
            }
            File schematicFile = requested.toFile();
            try {
                if (schematicFile.isFile()) {
                    placements.addAll(schematics.read(schematicFile));
                } else if (yaml.isList("layout")) {
                    plugin.getLogger().warning("Schematic missing for " + id + "; using inline layout.");
                } else {
                    reason = "schematic file is missing: " + schematicPath;
                }
            } catch (IOException | RuntimeException exception) {
                if (yaml.isList("layout")) {
                    plugin.getLogger().warning("Schematic could not be read for " + id
                            + "; using inline layout fallback: " + exception.getMessage());
                } else {
                    reason = "schematic could not be read: " + exception.getMessage();
                }
            }
        }
        if (placements.isEmpty()) {
            placements.addAll(readInlineLayout(yaml, width, length, height));
        }
        if (placements.isEmpty() && reason == null) {
            reason = "no non-air blocks were defined";
        }
        if (placements.stream().anyMatch(p -> p.x() < 0 || p.x() >= width || p.y() < 0 || p.y() >= height
                || p.z() < 0 || p.z() >= length)) {
            reason = "layout contains blocks outside the declared footprint";
        }
        if (reason != null) {
            plugin.getLogger().warning("Farm " + id + " is unavailable: " + reason);
        }
        return new FarmDefinition(id, displayName, description, outputType, price, icon, schematicPath,
                width, length, height, buildTime, maxBlocksPerTick, guiSlot, placements, reason,
                sourceUrl, estimatedMaterialCost,
                estimatedMoneyPerHour, moneySpeedRating, requirements);
    }

    private List<BlockPlacement> readInlineLayout(FileConfiguration yaml, int width, int length, int height) {
        List<BlockPlacement> result = new ArrayList<>();
        for (Map<?, ?> entry : yaml.getMapList("layout")) {
            Object xObject = entry.get("x");
            Object yObject = entry.get("y");
            Object zObject = entry.get("z");
            String materialName = Objects.toString(entry.get("material"), "");
            if (!(xObject instanceof Number x) || !(yObject instanceof Number y) || !(zObject instanceof Number z)) {
                continue;
            }
            Material material = material(materialName, null);
            if (material == null || material.isAir()) {
                continue;
            }
            try {
                result.add(new BlockPlacement(x.intValue(), y.intValue(), z.intValue(), material.createBlockData()));
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Invalid material in farm layout: " + materialName);
            }
        }
        result.sort(Comparator.comparingInt(BlockPlacement::y)
                .thenComparingInt(BlockPlacement::z)
                .thenComparingInt(BlockPlacement::x));
        return result;
    }

    private Material material(String raw, Material fallback) {
        if (raw == null) return fallback;
        Material material = Material.matchMaterial(raw.trim().toUpperCase(Locale.ROOT));
        return material == null ? fallback : material;
    }

    private String safeId(String raw) {
        String id = raw == null ? "farm" : raw.trim().toLowerCase(Locale.ROOT);
        return id.matches("[a-z0-9][a-z0-9_-]{0,31}") ? id : "farm";
    }

    private String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    public FarmDefinition get(String id) { return id == null ? null : farms.get(id.toLowerCase(Locale.ROOT)); }
    public List<FarmDefinition> all() { return List.copyOf(farms.values()); }
    public int size() { return farms.size(); }

    /** Returns every definition id on disk, including currently disabled farms. */
    public List<String> definitionIds() {
        File folder = new File(plugin.getDataFolder(), "farms");
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) return List.of();
        java.util.Arrays.sort(files, Comparator.comparing(File::getName));
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (File file : files) {
            FileConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            ids.add(safeId(yaml.getString("id", stripExtension(file.getName()))));
        }
        return List.copyOf(ids);
    }

    public boolean updateSetting(String id, String path, Object value) {
        return updateSettings(id, Map.of(path, value));
    }

    public boolean updateSettings(String id, Map<String, ?> values) {
        File file = definitionFile(id);
        if (file == null || values == null || values.isEmpty()
                || values.keySet().stream().anyMatch(path -> path == null || path.isBlank())) return false;
        FileConfiguration original = YamlConfiguration.loadConfiguration(file);
        FileConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        values.forEach(yaml::set);
        try {
            yaml.save(file);
            FarmDefinition candidate = load(file);
            if (candidate == null || !candidate.available()) {
                String reason = candidate == null ? "definition could not be loaded" : candidate.unavailableReason();
                original.save(file);
                reload();
                plugin.getLogger().warning("Rejected invalid update for " + id + ": " + reason);
                return false;
            }
            reload();
            return true;
        } catch (IOException exception) {
            try {
                original.save(file);
            } catch (IOException rollbackException) {
                exception.addSuppressed(rollbackException);
            }
            plugin.getLogger().warning("Could not update farm " + id + ": " + exception.getMessage());
            return false;
        }
    }

    public boolean setEnabled(String id, boolean enabled) {
        String normalized = safeId(id);
        if (!definitionIds().contains(normalized)) return false;
        List<String> configured = plugin.getConfig().getStringList("enabled-farms");
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        if (configured.isEmpty()) ids.addAll(DEFAULT_ENABLED_FARMS);
        else configured.stream().map(value -> value.toLowerCase(Locale.ROOT)).forEach(ids::add);
        if (enabled) ids.add(normalized);
        else ids.remove(normalized);
        plugin.getConfig().set("enabled-farms", new ArrayList<>(ids));
        plugin.saveConfig();
        reload();
        return true;
    }

    public boolean schematicExists(String fileName) {
        if (fileName == null || !fileName.matches("[A-Za-z0-9_.-]{1,96}\\.schem")) return false;
        Path root = new File(plugin.getDataFolder(), "farms").toPath().toAbsolutePath().normalize();
        Path requested = root.resolve(fileName).normalize();
        return requested.startsWith(root) && requested.toFile().isFile();
    }

    private File definitionFile(String id) {
        String normalized = safeId(id);
        File folder = new File(plugin.getDataFolder(), "farms");
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) return null;
        for (File file : files) {
            FileConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            String candidate = safeId(yaml.getString("id", stripExtension(file.getName())));
            if (candidate.equals(normalized)) return file;
        }
        return null;
    }
}
