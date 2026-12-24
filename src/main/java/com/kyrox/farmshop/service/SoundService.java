package com.kyrox.farmshop.service;

import java.util.Locale;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

public final class SoundService {
    private SoundService() {}

    public static void play(Player player, String soundName, float volume, float pitch) {
        if (player == null || soundName == null || soundName.isBlank() || soundName.equalsIgnoreCase("none")) return;
        try {
            Sound sound = Sound.valueOf(soundName.trim().toUpperCase(Locale.ROOT));
            player.playSound(player.getLocation(), sound, volume, pitch);
        } catch (IllegalArgumentException ignored) {
            // Sound enum values may differ slightly across Minecraft versions
        }
    }
}
