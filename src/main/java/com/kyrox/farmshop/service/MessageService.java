package com.kyrox.farmshop.service;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class MessageService {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final LegacyComponentSerializer LEGACY_SECTION = LegacyComponentSerializer.legacySection();
    private final JavaPlugin plugin;
    private FileConfiguration config;

    public MessageService(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        config = YamlConfiguration.loadConfiguration(file);
        try (InputStream input = plugin.getResource("messages.yml")) {
            if (input != null) {
                FileConfiguration defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(input, StandardCharsets.UTF_8));
                config.setDefaults(defaults);
            }
        } catch (java.io.IOException exception) {
            plugin.getLogger().warning("Could not load bundled message defaults: " + exception.getMessage());
        }
    }

    public String get(String key, Map<String, ?> values) {
        String message = config.getString(key, key);
        if (message == null) {
            return key;
        }
        message = message.replace("{prefix}", config.getString("prefix", ""));
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            message = message.replace("{" + entry.getKey() + "}", String.valueOf(entry.getValue()));
        }
        return color(message);
    }

    public String get(String key) {
        return get(key, Map.of());
    }

    public void send(CommandSender sender, String key, Map<String, ?> values) {
        sender.sendMessage(component(get(key, values)));
    }

    public void send(CommandSender sender, String key) {
        send(sender, key, Map.of());
    }

    public static String color(String text) {
        return LEGACY_SECTION.serialize(component(text));
    }

    /** Supports both raw ampersand text and already translated section colors. */
    public static Component component(String text) {
        return LEGACY.deserialize((text == null ? "" : text).replace('§', '&'));
    }
}
