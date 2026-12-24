package com.kyrox.farmshop.service;

import com.kyrox.farmshop.KyroxFarmshopPlugin;
import com.kyrox.farmshop.model.BlockPlacement;
import com.kyrox.farmshop.model.FarmDefinition;
import com.kyrox.farmshop.model.PlacementResult;
import com.kyrox.farmshop.model.PreviewSession;
import com.kyrox.farmshop.model.ToolData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

public final class PreviewManager {
    private final KyroxFarmshopPlugin plugin;
    private final MessageService messages;
    private final BuildManager builds;
    private final BedrockDetector bedrock;
    private final Map<UUID, PreviewSession> sessions = new HashMap<>();
    private final Map<UUID, BukkitTask> fallbackTasks = new HashMap<>();

    public PreviewManager(KyroxFarmshopPlugin plugin, MessageService messages, BuildManager builds) {
        this.plugin = plugin;
        this.messages = messages;
        this.builds = builds;
        this.bedrock = new BedrockDetector(plugin);
    }

    public boolean start(Player player, FarmDefinition farm, ToolData tool, Location origin) {
        clear(player, false);
        PreviewSession session = new PreviewSession(player.getUniqueId(), tool.toolId(), farm, origin);
        sessions.put(player.getUniqueId(), session);
        refresh(player, session);
        messages.send(player, "preview-started", Map.of("farm", farm.displayName()));
        plugin.getGui().openControl(player, session);
        return true;
    }

    public void rotate(Player player, int amount) {
        PreviewSession session = sessions.get(player.getUniqueId());
        if (session == null) return;
        clearRendered(player, session);
        session.rotate(amount);
        refresh(player, session);
        plugin.getGui().openControl(player, session);
    }

    public boolean confirm(Player player) {
        PreviewSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            messages.send(player, "no-preview");
            return false;
        }
        if (session.validation() == null || !session.validation().valid()) {
            messages.send(player, "invalid-placement", Map.of("detail", session.validation() == null ? "" : session.validation().detail()));
            return false;
        }
        if (!builds.start(player, session)) return false;
        clear(player, false);
        return true;
    }

    public boolean hasPreview(UUID player) { return sessions.containsKey(player); }

    public boolean cancel(Player player, boolean notify) {
        boolean existed = sessions.containsKey(player.getUniqueId());
        clear(player, false);
        if (notify && existed) messages.send(player, "preview-cancelled");
        return existed;
    }

    private void refresh(Player player, PreviewSession session) {
        PlacementResult result = builds.validatePlacement(player, session.farm(), session.origin(), session.rotation());
        session.validation(result);
        boolean fallback = useFallback(player);
        if (fallback) renderFallback(player, session);
        else renderGhost(player, session);
    }

    private boolean useFallback(Player player) {
        String mode = plugin.getConfig().getString("preview-mode", "GHOST");
        if ("FALLBACK".equalsIgnoreCase(mode)) return true;
        if (plugin.getConfig().getBoolean("preview.fallback-for-geyser", true)) {
            return bedrock.isBedrock(player);
        }
        return false;
    }

    private void renderGhost(Player player, PreviewSession session) {
        Material marker = session.validation().valid() ? Material.LIME_STAINED_GLASS : Material.RED_STAINED_GLASS;
        for (BlockPlacement placement : session.transformed()) {
            Location location = session.origin().clone().add(placement.x(), placement.y(), placement.z());
            player.sendBlockChange(location, marker.createBlockData());
        }
    }

    private void renderFallback(Player player, PreviewSession session) {
        Color color = session.validation().valid() ? Color.LIME : Color.RED;
        Particle.DustOptions dust = new Particle.DustOptions(color, 0.7F);
        BukkitTask old = fallbackTasks.remove(player.getUniqueId());
        if (old != null) old.cancel();
        BukkitTask task = new BukkitRunnable() {
            @Override public void run() {
                if (!player.isOnline() || !sessions.containsKey(player.getUniqueId())) {
                    cancel();
                    fallbackTasks.remove(player.getUniqueId());
                    return;
                }
                int maxParticles = Math.max(1, plugin.getConfig().getInt("preview.max-particles", 2000));
                int sent = 0;
                for (BlockPlacement placement : session.transformed()) {
                    if (sent++ >= maxParticles) break;
                    Location location = session.origin().clone().add(placement.x() + 0.5,
                            placement.y() + 0.5, placement.z() + 0.5);
                    player.spawnParticle(Particle.DUST, location, 1, 0, 0, 0, 0, dust);
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
        fallbackTasks.put(player.getUniqueId(), task);
    }

    private void clearRendered(Player player, PreviewSession session) {
        if (useFallback(player)) {
            BukkitTask task = fallbackTasks.remove(player.getUniqueId());
            if (task != null) task.cancel();
            return;
        }
        for (BlockPlacement placement : session.transformed()) {
            Location location = session.origin().clone().add(placement.x(), placement.y(), placement.z());
            if (location.getWorld() != null) player.sendBlockChange(location, location.getBlock().getBlockData());
        }
    }

    private void clear(Player player, boolean notify) {
        PreviewSession session = sessions.remove(player.getUniqueId());
        if (session != null) clearRendered(player, session);
        BukkitTask task = fallbackTasks.remove(player.getUniqueId());
        if (task != null) task.cancel();
        if (notify && session != null) messages.send(player, "preview-cancelled");
    }

    public void shutdown() {
        for (BukkitTask task : fallbackTasks.values()) task.cancel();
        fallbackTasks.clear();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            PreviewSession session = sessions.get(player.getUniqueId());
            if (session != null) clearRendered(player, session);
        }
        sessions.clear();
    }
}
