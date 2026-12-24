package com.kyrox.farmshop.command;

import com.kyrox.farmshop.KyroxFarmshopPlugin;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Runtime-registered shop command so the server owner can rename it safely. */
public final class DynamicShopCommand extends Command {
    private final KyroxFarmshopPlugin plugin;

    public DynamicShopCommand(KyroxFarmshopPlugin plugin, String name) {
        super(name, "Open the Kyrox farm shop.", "/" + name, List.of());
        this.plugin = plugin;
        setPermission(plugin.shopPermission());
    }

    @Override
    public boolean execute(@NotNull CommandSender sender, @NotNull String label, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessages().send(sender, "players-only");
            return true;
        }
        plugin.openShop(player);
        return true;
    }

    @Override
    public boolean testPermissionSilent(@NotNull CommandSender target) {
        return !(target instanceof Player player) || plugin.hasShopAccess(player);
    }

    @Override
    public boolean testPermission(@NotNull CommandSender target) {
        if (testPermissionSilent(target)) return true;
        plugin.getMessages().send(target, "no-permission");
        return false;
    }

    @Override
    public @NotNull List<String> tabComplete(@NotNull CommandSender sender,
                                             @NotNull String alias,
                                             String[] args) {
        return List.of();
    }
}
