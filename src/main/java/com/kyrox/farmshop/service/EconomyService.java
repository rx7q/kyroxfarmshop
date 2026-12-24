package com.kyrox.farmshop.service;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.Locale;

public final class EconomyService {
    private final JavaPlugin plugin;
    private Economy economy;

    public EconomyService(JavaPlugin plugin) {
        this.plugin = plugin;
        setup();
    }

    public void setup() {
        economy = null;
        if (!isPaidMode()) {
            plugin.getLogger().info("Economy disabled in config; all farm purchases are free.");
            return;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            plugin.getLogger().warning("Vault is not installed; paid farm purchases are disabled.");
            return;
        }
        RegisteredServiceProvider<Economy> registration = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (registration == null) {
            plugin.getLogger().warning("No Vault economy provider is registered; farm purchases are disabled.");
            return;
        }
        economy = registration.getProvider();
        plugin.getLogger().info("Economy provider detected: " + economy.getName());
    }

    public boolean available() { return economy != null; }

    public boolean isPaidMode() {
        return plugin.getConfig().getBoolean("economy.enabled", false);
    }

    public boolean withdraw(Player player, double amount) {
        if (amount < 0 || !Double.isFinite(amount)) {
            return false;
        }
        if (!isPaidMode() || amount == 0.0D) return true;
        if (!available()) return false;
        if (economy.getBalance(player) + 1.0E-8 < amount) {
            return false;
        }
        EconomyResponse response = economy.withdrawPlayer(player, amount);
        return response.transactionSuccess();
    }

    public boolean deposit(Player player, double amount) {
        return available() && amount >= 0 && economy.depositPlayer(player, amount).transactionSuccess();
    }

    public String format(double amount) {
        if (!isPaidMode() || amount <= 0.0D) return "Free";
        return formatCurrency(amount);
    }

    public String formatCurrency(double amount) {
        if (amount < 0.0D || !Double.isFinite(amount)) return "N/A";
        String display = plugin.getConfig().getString("economy.currency-display", "").trim();
        if (!display.isEmpty()) {
            return String.format(Locale.ROOT, "%,.2f %s", amount, display);
        }
        return economy == null ? String.format(Locale.ROOT, "%,.2f", amount) : economy.format(amount);
    }
}
