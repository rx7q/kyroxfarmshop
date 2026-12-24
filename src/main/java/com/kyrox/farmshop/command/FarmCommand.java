package com.kyrox.farmshop.command;

import com.kyrox.farmshop.KyroxFarmshopPlugin;
import com.kyrox.farmshop.model.FarmDefinition;
import com.kyrox.farmshop.model.ToolData;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class FarmCommand implements CommandExecutor, TabCompleter {
    private static final List<String> ADMIN_ACTIONS = List.of(
            "help", "reload", "list", "enable", "disable", "settime", "setspeed",
            "seticon", "setname", "setprice", "setschematic", "setslot", "setcommand",
            "setdimensions", "setdescription", "setoutput", "setrequirements",
            "setpermission", "setpermissiondefault", "grant", "revoke", "guititle",
            "guirows", "guifiller", "guiaccent");
    private final KyroxFarmshopPlugin plugin;

    public FarmCommand(KyroxFarmshopPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "farmreload" -> reload(sender);
            case "farmgive" -> give(sender, args);
            case "farmcancel" -> cancel(sender, args);
            case "farmlist" -> list(sender);
            case "farmdebug" -> debug(sender);
            case "farmadmin" -> admin(sender, args);
            default -> { return false; }
        }
        return true;
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("farmdeployer.reload") && !sender.hasPermission("farmdeployer.admin")) {
            plugin.getMessages().send(sender, "no-permission");
            return;
        }
        reloadAll(sender);
    }

    private void reloadAll(CommandSender sender) {
        plugin.reloadConfig();
        plugin.getMessages().reload();
        plugin.getFarms().reload();
        plugin.getEconomy().setup();
        plugin.registerShopCommand();
        plugin.getMessages().send(sender, "reloaded", Map.of("count", plugin.getFarms().size()));
    }

    private void give(CommandSender sender, String[] args) {
        if (!sender.hasPermission("farmdeployer.give") && !sender.hasPermission("farmdeployer.admin")) {
            plugin.getMessages().send(sender, "no-permission"); return;
        }
        if (args.length < 2) { plugin.getMessages().send(sender, "usage-farmgive"); return; }
        Player target = Bukkit.getPlayerExact(args[0]);
        FarmDefinition farm = plugin.getFarms().get(args[1]);
        if (target == null) { plugin.getMessages().send(sender, "player-not-found"); return; }
        if (farm == null || !farm.available()) {
            plugin.getMessages().send(sender, "farm-unavailable", Map.of("detail",
                    farm == null ? "unknown farm" : farm.unavailableReason()));
            return;
        }
        if (target.getInventory().firstEmpty() < 0) {
            plugin.getMessages().send(sender, "inventory-full"); return;
        }
        ItemStack tool = plugin.getItems().createTool(farm, target.getUniqueId());
        if (!target.getInventory().addItem(tool).isEmpty()) {
            ToolData issuedTool = plugin.getItems().read(tool);
            if (issuedTool != null) {
                plugin.getLedger().revoke(issuedTool.toolId(), target.getUniqueId(), farm.id());
            }
            plugin.getMessages().send(sender, "inventory-full");
            return;
        }
        plugin.getMessages().send(sender, "give-success", Map.of(
                "player", target.getName(), "farm", farm.displayName()));
    }

    private void cancel(CommandSender sender, String[] args) {
        if (!sender.hasPermission("farmdeployer.admin")) {
            plugin.getMessages().send(sender, "no-permission"); return;
        }
        Player target = args.length == 0 && sender instanceof Player ? (Player) sender :
                (args.length > 0 ? Bukkit.getPlayerExact(args[0]) : null);
        if (target == null) { plugin.getMessages().send(sender, "player-not-found"); return; }
        boolean build = plugin.getBuilds().cancel(target.getUniqueId(), true);
        boolean preview = plugin.getPreviews().cancel(target, true);
        plugin.getMessages().send(sender, build || preview ? "cancel-success" : "nothing-to-cancel");
    }

    private void list(CommandSender sender) {
        plugin.getMessages().send(sender, "farm-list-header");
        for (FarmDefinition farm : plugin.getFarms().all()) {
            plugin.getMessages().send(sender, "farm-list-entry", Map.of(
                    "id", farm.id(), "farm", farm.displayName(),
                    "status", farm.available() ? "ready" : "unavailable"));
        }
    }

    private void debug(CommandSender sender) {
        if (!sender.hasPermission("farmdeployer.admin")) {
            plugin.getMessages().send(sender, "no-permission"); return;
        }
        plugin.getMessages().send(sender, "debug", Map.of(
                "farms", plugin.getFarms().size(),
                "builds", plugin.getBuilds().activeCount(),
                "tokens", plugin.getLedger().size()));
    }

    private void admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("farmdeployer.admin")) {
            plugin.getMessages().send(sender, "no-permission");
            return;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            plugin.getMessages().send(sender, "admin-help");
            return;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "reload" -> reloadAll(sender);
            case "list" -> list(sender);
            case "enable", "disable" -> setEnabled(sender, args, action.equals("enable"));
            case "settime" -> setInteger(sender, args, "buildTimeSeconds", 1, 86_400, "build time");
            case "setspeed" -> setSpeed(sender, args);
            case "setslot" -> setInteger(sender, args, "guiSlot", 0, 54, "GUI slot");
            case "seticon" -> setIcon(sender, args);
            case "setname" -> setText(sender, args, "displayName", "display name");
            case "setdescription" -> setText(sender, args, "description", "description");
            case "setoutput" -> setText(sender, args, "outputType", "output");
            case "setrequirements" -> setText(sender, args, "requirements", "requirements");
            case "setprice" -> setPrice(sender, args);
            case "setschematic" -> setSchematic(sender, args);
            case "setdimensions" -> setDimensions(sender, args);
            case "setcommand" -> setCommand(sender, args);
            case "setpermission" -> setPermission(sender, args);
            case "setpermissiondefault" -> setPermissionDefault(sender, args);
            case "grant", "revoke" -> setPlayerAccess(sender, args, action.equals("grant"));
            case "guititle" -> setGuiText(sender, args, "gui.shop.title", "GUI title");
            case "guirows" -> setGuiRows(sender, args);
            case "guifiller" -> setGuiMaterial(sender, args, "gui.shop.filler-material", "GUI filler");
            case "guiaccent" -> setGuiMaterial(sender, args, "gui.shop.accent-material", "GUI accent");
            default -> plugin.getMessages().send(sender, "admin-help");
        }
    }

    private void setEnabled(CommandSender sender, String[] args, boolean enabled) {
        if (args.length < 2 || !plugin.getFarms().setEnabled(args[1], enabled)) {
            invalid(sender, "farm id");
            return;
        }
        updated(sender, args[1], enabled ? "enabled" : "disabled");
    }

    private void setInteger(CommandSender sender, String[] args, String path,
                            int minimum, int maximum, String label) {
        if (args.length < 3) { invalid(sender, label); return; }
        try {
            int value = Integer.parseInt(args[2]);
            if (value < minimum || value > maximum
                    || !plugin.getFarms().updateSetting(args[1], path, value)) {
                invalid(sender, label + " (" + minimum + '-' + maximum + ')');
                return;
            }
            updated(sender, args[1], label + " = " + value);
        } catch (NumberFormatException exception) {
            invalid(sender, label);
        }
    }

    private void setSpeed(CommandSender sender, String[] args) {
        int hardMaximum = Math.max(1,
                plugin.getConfig().getInt("performance.hard-max-blocks-per-tick", 256));
        setInteger(sender, args, "maxBlocksPerTick", 1, hardMaximum, "blocks/tick");
    }

    private void setIcon(CommandSender sender, String[] args) {
        if (args.length < 2) { invalid(sender, "icon"); return; }
        Material material = args.length >= 3 ? Material.matchMaterial(args[2]) : null;
        if (material == null && sender instanceof Player player) {
            material = player.getInventory().getItemInMainHand().getType();
        }
        if (material == null || material.isAir() || !material.isItem()
                || !plugin.getFarms().updateSetting(args[1], "icon", material.name())) {
            invalid(sender, "item material or hold an item");
            return;
        }
        updated(sender, args[1], "icon = " + material.name());
    }

    private void setText(CommandSender sender, String[] args, String path, String label) {
        if (args.length < 3) { invalid(sender, label); return; }
        String value = join(args, 2);
        if (value.length() > 128 || !plugin.getFarms().updateSetting(args[1], path, value)) {
            invalid(sender, label);
            return;
        }
        updated(sender, args[1], label);
    }

    private void setPrice(CommandSender sender, String[] args) {
        if (args.length < 3) { invalid(sender, "price"); return; }
        try {
            double value = Double.parseDouble(args[2]);
            if (!Double.isFinite(value) || value < 0.0D
                    || !plugin.getFarms().updateSetting(args[1], "price", value)) {
                invalid(sender, "non-negative price");
                return;
            }
            updated(sender, args[1], "price = " + value);
        } catch (NumberFormatException exception) {
            invalid(sender, "price");
        }
    }

    private void setSchematic(CommandSender sender, String[] args) {
        if (args.length < 3 || !plugin.getFarms().schematicExists(args[2])) {
            invalid(sender, "existing .schem filename [width length height]");
            return;
        }
        Map<String, Object> changes = new java.util.LinkedHashMap<>();
        changes.put("schematic", args[2]);
        if (args.length != 3 && args.length != 6) {
            invalid(sender, "existing .schem filename [width length height]");
            return;
        }
        if (args.length == 6) {
            try {
                int width = Integer.parseInt(args[3]);
                int length = Integer.parseInt(args[4]);
                int height = Integer.parseInt(args[5]);
                if (width < 1 || length < 1 || height < 1
                        || width > 512 || length > 512 || height > 512) {
                    invalid(sender, "dimensions from 1 to 512");
                    return;
                }
                changes.put("width", width);
                changes.put("length", length);
                changes.put("height", height);
            } catch (NumberFormatException exception) {
                invalid(sender, "width length height");
                return;
            }
        }
        if (!plugin.getFarms().updateSettings(args[1], changes)) {
            invalid(sender, "schematic whose blocks fit the configured dimensions");
            return;
        }
        updated(sender, args[1], "schematic = " + args[2]
                + (args.length == 6 ? " with dimensions " + args[3] + 'x' + args[4] + 'x' + args[5] : ""));
    }

    private void setDimensions(CommandSender sender, String[] args) {
        if (args.length < 5) { invalid(sender, "width length height"); return; }
        try {
            int width = Integer.parseInt(args[2]);
            int length = Integer.parseInt(args[3]);
            int height = Integer.parseInt(args[4]);
            if (width < 1 || length < 1 || height < 1
                    || width > 512 || length > 512 || height > 512
                    || !plugin.getFarms().updateSettings(args[1], Map.of(
                    "width", width, "length", length, "height", height))) {
                invalid(sender, "dimensions from 1 to 512");
                return;
            }
            updated(sender, args[1], "dimensions = " + width + 'x' + length + 'x' + height);
        } catch (NumberFormatException exception) {
            invalid(sender, "width length height");
        }
    }

    private void setCommand(CommandSender sender, String[] args) {
        if (args.length < 2 || !plugin.configureShopCommand(args[1])) {
            invalid(sender, "unused command name without /");
            return;
        }
        updated(sender, "shop", "command = /" + plugin.shopCommandName());
    }

    private void setPermission(CommandSender sender, String[] args) {
        if (args.length < 2 || !args[1].toLowerCase(Locale.ROOT)
                .matches("[a-z0-9][a-z0-9_.-]{0,63}")) {
            invalid(sender, "permission node");
            return;
        }
        String previous = plugin.getConfig().getString("commands.shop.permission");
        plugin.getConfig().set("commands.shop.permission", args[1].toLowerCase(Locale.ROOT));
        plugin.saveConfig();
        if (!plugin.registerShopCommand()) {
            plugin.getConfig().set("commands.shop.permission", previous);
            plugin.saveConfig();
            plugin.registerShopCommand();
            invalid(sender, "permission node that can be applied safely");
            return;
        }
        updated(sender, "shop", "permission = " + plugin.shopPermission());
    }

    private void setPermissionDefault(CommandSender sender, String[] args) {
        if (args.length < 2) { invalid(sender, "TRUE, FALSE, OP, or NOT_OP"); return; }
        String value = args[1].toUpperCase(Locale.ROOT);
        if (!List.of("TRUE", "FALSE", "OP", "NOT_OP").contains(value)) {
            invalid(sender, "TRUE, FALSE, OP, or NOT_OP");
            return;
        }
        String previous = plugin.getConfig().getString("commands.shop.permission-default");
        plugin.getConfig().set("commands.shop.permission-default", value);
        plugin.saveConfig();
        if (!plugin.registerShopCommand()) {
            plugin.getConfig().set("commands.shop.permission-default", previous);
            plugin.saveConfig();
            plugin.registerShopCommand();
            invalid(sender, "permission default that can be applied safely");
            return;
        }
        updated(sender, "shop", "permission default = " + value);
    }

    private void setPlayerAccess(CommandSender sender, String[] args, boolean granted) {
        if (args.length < 2) { invalid(sender, "online player"); return; }
        Player player = Bukkit.getPlayerExact(args[1]);
        if (player == null) { plugin.getMessages().send(sender, "player-not-found"); return; }
        plugin.setDirectShopAccess(player, granted);
        updated(sender, player.getName(), granted ? "shop access granted" : "shop access revoked");
    }

    private void setGuiText(CommandSender sender, String[] args, String path, String label) {
        if (args.length < 2) { invalid(sender, label); return; }
        String value = join(args, 1);
        if (value.length() > 128) { invalid(sender, label); return; }
        plugin.getConfig().set(path, value);
        plugin.saveConfig();
        updated(sender, "shop", label);
    }

    private void setGuiRows(CommandSender sender, String[] args) {
        if (args.length < 2) { invalid(sender, "rows (1-6)"); return; }
        try {
            int rows = Integer.parseInt(args[1]);
            if (rows < 1 || rows > 6) { invalid(sender, "rows (1-6)"); return; }
            plugin.getConfig().set("gui.shop.rows", rows);
            plugin.saveConfig();
            updated(sender, "shop", "GUI rows = " + rows);
        } catch (NumberFormatException exception) {
            invalid(sender, "rows (1-6)");
        }
    }

    private void setGuiMaterial(CommandSender sender, String[] args, String path, String label) {
        if (args.length < 2) { invalid(sender, label); return; }
        Material material = Material.matchMaterial(args[1]);
        if (material == null || material.isAir() || !material.isItem()) {
            invalid(sender, label + " material");
            return;
        }
        plugin.getConfig().set(path, material.name());
        plugin.saveConfig();
        updated(sender, "shop", label + " = " + material.name());
    }

    private void updated(CommandSender sender, String target, String value) {
        plugin.getMessages().send(sender, "admin-updated", Map.of("target", target, "value", value));
    }

    private void invalid(CommandSender sender, String expected) {
        plugin.getMessages().send(sender, "admin-invalid", Map.of("expected", expected));
    }

    private String join(String[] args, int start) {
        return String.join(" ", Arrays.copyOfRange(args, start, args.length));
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command,
                                                 String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("farmgive") && args.length == 2) {
            return filter(plugin.getFarms().all().stream().map(FarmDefinition::id).toList(), args[1]);
        }
        if (name.equals("farmcancel") && args.length == 1) {
            return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[0]);
        }
        if (!name.equals("farmadmin") || !sender.hasPermission("farmdeployer.admin")) return List.of();
        if (args.length == 1) return filter(ADMIN_ACTIONS, args[0]);
        if (args.length == 2 && List.of("enable", "disable", "settime", "setspeed", "seticon",
                "setname", "setdescription", "setoutput", "setrequirements", "setprice",
                "setschematic", "setdimensions", "setslot").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(plugin.getFarms().definitionIds(), args[1]);
        }
        if (args.length == 2 && List.of("grant", "revoke").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("setpermissiondefault")) {
            return filter(List.of("TRUE", "FALSE", "OP", "NOT_OP"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("seticon")) {
            List<String> materials = new ArrayList<>();
            for (Material material : Material.values()) {
                if (material.isItem() && !material.isAir()) materials.add(material.name());
            }
            return filter(materials, args[2]);
        }
        return List.of();
    }

    private List<String> filter(List<String> values, String prefix) {
        String normalized = prefix.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(normalized))
                .limit(100).toList();
    }
}
