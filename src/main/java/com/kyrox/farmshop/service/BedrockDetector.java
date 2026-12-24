package com.kyrox.farmshop.service;

import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Detects the current player through the public Geyser/Floodgate APIs when present. */
public final class BedrockDetector {
    private final JavaPlugin plugin;
    private boolean failureLogged;

    public BedrockDetector(JavaPlugin plugin) { this.plugin = plugin; }

    public boolean isBedrock(Player player) {
        UUID uniqueId = player.getUniqueId();
        Boolean floodgate = invoke("org.geysermc.floodgate.api.FloodgateApi", "getInstance", "isFloodgatePlayer", uniqueId);
        if (Boolean.TRUE.equals(floodgate)) return true;
        Boolean geyser = invoke("org.geysermc.geyser.api.GeyserApi", "api", "isBedrockPlayer", uniqueId);
        return Boolean.TRUE.equals(geyser);
    }

    private Boolean invoke(String apiClassName, String singletonMethod, String checkMethod, UUID player) {
        try {
            Class<?> apiClass = Class.forName(apiClassName);
            Object api = apiClass.getMethod(singletonMethod).invoke(null);
            Method method = apiClass.getMethod(checkMethod, UUID.class);
            Object result = method.invoke(api, player);
            return result instanceof Boolean value ? value : Boolean.FALSE;
        } catch (ClassNotFoundException ignored) {
            return Boolean.FALSE;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            if (!failureLogged) {
                plugin.getLogger().warning("Could not query Geyser/Floodgate Bedrock status: " + exception.getMessage());
                failureLogged = true;
            }
            return Boolean.FALSE;
        }
    }
}
