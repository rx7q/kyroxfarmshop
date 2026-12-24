package com.kyrox.farmshop.service;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Multi-claim soft integration point.
 * Supports WorldGuard, GriefPrevention, Towny, and Lands.
 */
public final class ProtectionService {
    private final JavaPlugin plugin;
    private final boolean worldGuardPresent;
    private final boolean griefPreventionPresent;
    private final boolean townyPresent;
    private final boolean landsPresent;
    private final AtomicBoolean wgFailureLogged = new AtomicBoolean();
    private final AtomicBoolean gpFailureLogged = new AtomicBoolean();
    private final AtomicBoolean townyFailureLogged = new AtomicBoolean();

    public ProtectionService(JavaPlugin plugin) {
        this.plugin = plugin;
        PluginManager pm = plugin.getServer().getPluginManager();
        this.worldGuardPresent = pm.isPluginEnabled("WorldGuard");
        this.griefPreventionPresent = pm.isPluginEnabled("GriefPrevention");
        this.townyPresent = pm.isPluginEnabled("Towny");
        this.landsPresent = pm.isPluginEnabled("Lands");

        if (worldGuardPresent) plugin.getLogger().info("WorldGuard detected; farm deployment will respect region flags.");
        if (griefPreventionPresent) plugin.getLogger().info("GriefPrevention detected; farm deployment will respect claim borders.");
        if (townyPresent) plugin.getLogger().info("Towny detected; farm deployment will respect town plot perms.");
        if (landsPresent) plugin.getLogger().info("Lands detected; farm deployment will respect land trust perms.");
    }

    public boolean canBuild(Player player, Location location) {
        if (player.hasPermission("farmdeployer.bypass")) return true;
        if (!player.hasPermission("farmdeployer.use")) return false;

        if (worldGuardPresent && !checkWorldGuard(player, location)) return false;
        if (griefPreventionPresent && !checkGriefPrevention(player, location)) return false;
        if (townyPresent && !checkTowny(player, location)) return false;
        if (landsPresent && !checkLands(player, location)) return false;

        return true;
    }

    private boolean checkWorldGuard(Player player, Location location) {
        try {
            Class<?> worldGuardClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object worldGuard = worldGuardClass.getMethod("getInstance").invoke(null);
            Object platform = worldGuardClass.getMethod("getPlatform").invoke(worldGuard);
            Object regions = platform.getClass().getMethod("getRegionContainer").invoke(platform);
            Object query = regions.getClass().getMethod("createQuery").invoke(regions);
            Class<?> adapter = Class.forName("com.sk89q.worldguard.bukkit.BukkitAdapter");
            Object wgLocation = adapter.getMethod("adapt", Location.class).invoke(null, location);
            Object localPlayer = adapter.getMethod("adapt", Player.class).invoke(null, player);
            Class<?> flagsClass = Class.forName("com.sk89q.worldguard.protection.flags.Flags");
            Object buildFlag = flagsClass.getField("BUILD").get(null);
            Method testState = null;
            for (Method method : query.getClass().getMethods()) {
                if (method.getName().equals("testState") && method.getParameterCount() == 3) {
                    testState = method;
                    break;
                }
            }
            if (testState == null) return false;
            Object flags = Array.newInstance(buildFlag.getClass(), 1);
            Array.set(flags, 0, buildFlag);
            Object result = testState.invoke(query, wgLocation, localPlayer, flags);
            return Boolean.TRUE.equals(result);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            if (wgFailureLogged.compareAndSet(false, true)) {
                plugin.getLogger().warning("WorldGuard check failed closed: " + exception.getMessage());
            }
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private boolean checkGriefPrevention(Player player, Location location) {
        try {
            Class<?> gpClass = Class.forName("me.ryanhamshire.GriefPrevention.GriefPrevention");
            Object gp = gpClass.getField("instance").get(null);
            Object dataStore = gpClass.getField("dataStore").get(gp);
            Class<?> claimClass = Class.forName("me.ryanhamshire.GriefPrevention.Claim");
            Method getClaimAt = dataStore.getClass().getMethod("getClaimAt", Location.class, boolean.class, claimClass);
            Object claim = getClaimAt.invoke(dataStore, location, false, null);
            if (claim != null) {
                Method allowBuild = claim.getClass().getMethod("allowBuild", Player.class, Material.class);
                Object denialReason = allowBuild.invoke(claim, player, location.getBlock().getType());
                return denialReason == null;
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            if (gpFailureLogged.compareAndSet(false, true)) {
                plugin.getLogger().warning("GriefPrevention check failed: " + exception.getMessage());
            }
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private boolean checkTowny(Player player, Location location) {
        try {
            Class<?> playerCacheUtil = Class.forName("com.palmergames.bukkit.towny.utils.PlayerCacheUtil");
            Class<?> actionTypeClass = Class.forName("com.palmergames.bukkit.towny.object.TownyPermission$ActionType");
            Object buildAction = Enum.valueOf((Class<Enum>) actionTypeClass, "BUILD");
            Method getActionResult = playerCacheUtil.getMethod("getActionResult", Player.class, Location.class, Material.class, actionTypeClass);
            Object result = getActionResult.invoke(null, player, location, location.getBlock().getType());
            return !Boolean.FALSE.equals(result);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            if (townyFailureLogged.compareAndSet(false, true)) {
                plugin.getLogger().warning("Towny check failed: " + exception.getMessage());
            }
            return false;
        }
    }

    private boolean checkLands(Player player, Location location) {
        try {
            Class<?> landsIntegrationClass = Class.forName("me.angeschossen.lands.api.LandsIntegration");
            Method ofMethod = landsIntegrationClass.getMethod("of", org.bukkit.plugin.Plugin.class);
            Object landsApi = ofMethod.invoke(null, plugin);
            Method getAreaMethod = landsApi.getClass().getMethod("getArea", Location.class);
            Object area = getAreaMethod.invoke(landsApi, location);
            if (area != null) {
                Method canBuildMethod = area.getClass().getMethod("canBuild", Player.class);
                return Boolean.TRUE.equals(canBuildMethod.invoke(area, player));
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return true;
        }
    }
}
