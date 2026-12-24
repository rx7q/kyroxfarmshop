package com.kyrox.farmshop;

import com.kyrox.farmshop.command.FarmCommand;
import com.kyrox.farmshop.command.DynamicShopCommand;
import com.kyrox.farmshop.gui.GuiService;
import com.kyrox.farmshop.listener.GameplayListener;
import com.kyrox.farmshop.service.BuildManager;
import com.kyrox.farmshop.service.EconomyService;
import com.kyrox.farmshop.service.FarmRegistry;
import com.kyrox.farmshop.service.ItemFactory;
import com.kyrox.farmshop.service.MessageService;
import com.kyrox.farmshop.service.PreviewManager;
import com.kyrox.farmshop.service.ProtectionService;
import com.kyrox.farmshop.service.ToolLedger;
import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;

public final class KyroxFarmshopPlugin extends JavaPlugin {
    private MessageService messages;
    private FarmRegistry farms;
    private EconomyService economy;
    private ToolLedger ledger;
    private ItemFactory items;
    private ProtectionService protection;
    private BuildManager builds;
    private PreviewManager previews;
    private GuiService gui;
    private DynamicShopCommand dynamicShopCommand;
    private final Set<String> managedShopPermissions = new HashSet<>(Set.of("farmdeployer.shop"));

    @Override public void onEnable() {
        saveDefaultConfig();
        saveIfMissing("messages.yml");
        for (String farm : new String[]{"kelp_farm", "bonemeal_farm", "sea_pickle_farm", "sugar_cane_farm"}) {
            saveIfMissing("farms/" + farm + ".yml");
            saveIfMissing("farms/" + farm + ".schem");
        }
        migrateBundledFarmDefaults();
        messages = new MessageService(this);
        ledger = new ToolLedger(this);
        farms = new FarmRegistry(this);
        farms.reload();
        economy = new EconomyService(this);
        items = new ItemFactory(this, ledger);
        protection = new ProtectionService(this);
        builds = new BuildManager(this, messages, items, ledger, protection);
        previews = new PreviewManager(this, messages, builds);
        gui = new GuiService(this);
        GameplayListener listener = new GameplayListener(this);
        getServer().getPluginManager().registerEvents(listener, this);
        FarmCommand command = new FarmCommand(this);
        register("farmreload", command);
        register("farmgive", command);
        register("farmcancel", command);
        register("farmlist", command);
        register("farmdebug", command);
        register("farmadmin", command);
        registerShopCommand();
        getLogger().info("kyroxFarmshop enabled with " + farms.size() + " farm definitions.");
    }

    private void register(String name, FarmCommand command) {
        PluginCommand pluginCommand = getCommand(name);
        if (pluginCommand == null) {
            getLogger().severe("Command missing from plugin.yml: " + name);
            return;
        }
        pluginCommand.setExecutor(command);
        pluginCommand.setTabCompleter(command);
    }

    private void saveIfMissing(String resource) {
        File target = new File(getDataFolder(), resource);
        if (!target.isFile()) saveResource(resource, false);
    }

    public String shopCommandName() {
        return normalizeCommand(getConfig().getString("commands.shop.name", "shopfarms"));
    }

    public String shopPermission() {
        String value = getConfig().getString("commands.shop.permission", "farmdeployer.shop");
        if (value == null) return "farmdeployer.shop";
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.matches("[a-z0-9][a-z0-9_.-]{0,63}") ? normalized : "farmdeployer.shop";
    }

    public void openShop(Player player) {
        if (!hasShopAccess(player)) {
            messages.send(player, "no-permission");
            return;
        }
        gui.openShop(player);
    }

    public boolean hasShopAccess(Player player) {
        if (player.hasPermission(shopPermission())) return true;
        String id = player.getUniqueId().toString();
        return getConfig().getStringList("commands.shop.allowed-players").contains(id);
    }

    public void setDirectShopAccess(Player player, boolean granted) {
        List<String> configured = new ArrayList<>(getConfig()
                .getStringList("commands.shop.allowed-players"));
        String id = player.getUniqueId().toString();
        configured.removeIf(value -> value.equalsIgnoreCase(id));
        if (granted) configured.add(id);
        getConfig().set("commands.shop.allowed-players", configured);
        saveConfig();
        player.updateCommands();
    }

    public boolean configureShopCommand(String requestedName) {
        String normalized = normalizeCommand(requestedName);
        if (requestedName == null || !requestedName.trim().toLowerCase(Locale.ROOT).equals(normalized)) {
            return false;
        }
        Command existing = getServer().getCommandMap().getCommand(normalized);
        if (existing != null && existing != dynamicShopCommand) return false;
        if (!replaceShopCommand(normalized)) return false;
        getConfig().set("commands.shop.name", normalized);
        saveConfig();
        return true;
    }

    public boolean registerShopCommand() {
        return replaceShopCommand(shopCommandName());
    }

    private boolean replaceShopCommand(String name) {
        CommandMap commandMap = getServer().getCommandMap();
        Command existing = commandMap.getCommand(name);
        if (existing != null && existing != dynamicShopCommand) {
            getLogger().severe("Cannot register /" + name + ": another plugin already owns that command.");
            return false;
        }
        registerShopPermission();
        DynamicShopCommand previous = dynamicShopCommand;
        if (!removeShopCommand(commandMap, previous)) return false;
        DynamicShopCommand replacement = new DynamicShopCommand(this, name);
        boolean primary = commandMap.register(getName().toLowerCase(Locale.ROOT), replacement);
        if (!primary) {
            removeShopCommand(commandMap, replacement);
            if (previous != null) {
                commandMap.register(getName().toLowerCase(Locale.ROOT), previous);
                dynamicShopCommand = previous;
            }
            getLogger().severe("Could not register configurable shop command /" + name + '.');
            return false;
        }
        dynamicShopCommand = replacement;
        for (Player player : getServer().getOnlinePlayers()) player.updateCommands();
        getLogger().info("Farm shop command registered as /" + name
                + " with permission " + shopPermission() + '.');
        return true;
    }

    @SuppressWarnings("unchecked")
    private boolean removeShopCommand(CommandMap commandMap, DynamicShopCommand command) {
        if (command == null) return true;
        command.unregister(commandMap);
        try {
            Field field = null;
            Class<?> type = commandMap.getClass();
            while (type != null && field == null) {
                try {
                    field = type.getDeclaredField("knownCommands");
                } catch (NoSuchFieldException ignored) {
                    type = type.getSuperclass();
                }
            }
            if (field == null) throw new NoSuchFieldException("knownCommands");
            field.setAccessible(true);
            Object value = field.get(commandMap);
            if (!(value instanceof Map<?, ?> rawCommands)) {
                throw new IllegalStateException("knownCommands is not a map");
            }
            Map<String, Command> knownCommands = (Map<String, Command>) rawCommands;
            List<String> commandKeys = knownCommands.entrySet().stream()
                    .filter(entry -> entry.getValue() == command)
                    .map(Map.Entry::getKey)
                    .toList();
            for (String key : commandKeys) knownCommands.remove(key, command);
            return knownCommands.values().stream().noneMatch(known -> known == command);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            // Keep the previous command operational if this Paper build changes
            // its command-map internals; never leave a half-renamed command.
            command.register(commandMap);
            getLogger().severe("Could not remove the previous shop command safely: "
                    + exception.getMessage());
            return false;
        }
    }

    private void registerShopPermission() {
        String node = shopPermission();
        String configuredDefault = getConfig().getString("commands.shop.permission-default", "TRUE");
        PermissionDefault permissionDefault = switch ((configuredDefault == null ? "TRUE" : configuredDefault)
                .trim().toUpperCase(Locale.ROOT)) {
            case "OP" -> PermissionDefault.OP;
            case "NOT_OP" -> PermissionDefault.NOT_OP;
            case "FALSE" -> PermissionDefault.FALSE;
            default -> PermissionDefault.TRUE;
        };
        Permission permission = getServer().getPluginManager().getPermission(node);
        if (permission == null) {
            permission = new Permission(node, "Use the configurable Kyrox farm shop command.", permissionDefault);
            getServer().getPluginManager().addPermission(permission);
            managedShopPermissions.add(node);
        } else if (managedShopPermissions.contains(node)) {
            permission.setDefault(permissionDefault);
            getServer().getPluginManager().recalculatePermissionDefaults(permission);
        }
    }

    private String normalizeCommand(String raw) {
        String value = raw == null ? "shopfarms" : raw.trim().toLowerCase(Locale.ROOT);
        if (value.startsWith("/")) value = value.substring(1);
        return value.matches("[a-z0-9][a-z0-9_-]{0,31}") ? value : "shopfarms";
    }

    /**
     * Update the bundled defaults on an existing installation without
     * replacing a server owner's custom prices or custom schematic paths.
     */
    private void migrateBundledFarmDefaults() {
        String[] bundled = {"kelp_farm", "bonemeal_farm", "sea_pickle_farm", "sugar_cane_farm"};
        for (String id : bundled) {
            File file = new File(getDataFolder(), "farms/" + id + ".yml");
            if (!file.isFile()) continue;
            FileConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            int designVersion = yaml.getInt("designVersion", 0);
            if (designVersion >= 4) continue;
            boolean changed = false;
            if (designVersion < 3) {
                if (yaml.getInt("buildTimeSeconds", 300) == 300 || yaml.getInt("buildTimeSeconds", 300) == 180) {
                    yaml.set("buildTimeSeconds", 150);
                    changed = true;
                }
                if (isBundledSchematic(yaml, id)) {
                    applyCurrentBundledFarm(yaml, id);
                    saveResource("farms/" + id + ".schem", true);
                    changed = true;
                }
            }
            if (!yaml.contains("maxBlocksPerTick")) {
                yaml.set("maxBlocksPerTick", 64);
                changed = true;
            }
            if (!yaml.contains("guiSlot")) {
                yaml.set("guiSlot", switch (id) {
                    case "kelp_farm" -> 11;
                    case "bonemeal_farm" -> 12;
                    case "sea_pickle_farm" -> 13;
                    case "sugar_cane_farm" -> 14;
                    default -> 0;
                });
                changed = true;
            }
            yaml.set("designVersion", 4);
            changed = true;
            if (changed) {
                try {
                    yaml.save(file);
                } catch (java.io.IOException exception) {
                    getLogger().warning("Could not migrate bundled farm " + id + ": " + exception.getMessage());
                }
            }
        }
    }

    private boolean isBundledSchematic(FileConfiguration yaml, String id) {
        return yaml.getString("schematic", "").trim().equalsIgnoreCase(id + ".schem");
    }

    private void applyCurrentBundledFarm(FileConfiguration yaml, String id) {
        switch (id) {
            case "kelp_farm" -> applyFarmMetadata(yaml, "&bFast Kelp",
                    "Small redstone kelp module from donut.build.", 4, 5, 7,
                    "Kelp, water, storage", 166_157.06, 2_550_000, 4,
                    "https://www.donut.build/schematic/small-fast-kelp-farm");
            case "bonemeal_farm" -> applyFarmMetadata(yaml, "&fBeginner Bone",
                    "Compact redstone bonemeal design from donut.build.", 17, 21, 12,
                    "Seeds, moss, bonemeal, storage", 1_653_651.74, 600_000, 2,
                    "https://www.donut.build/schematic/beginner-bonemeal-farm");
            case "sea_pickle_farm" -> applyFarmMetadata(yaml, "&aEasy Pickle",
                    "Small bonemeal-powered sea pickle farm from donut.build.", 11, 12, 4,
                    "Bonemeal, sea pickle, storage", 302_602.00, 900_000, 3,
                    "https://www.donut.build/schematic/easy-sea-pickle-farm");
            case "sugar_cane_farm" -> applyFarmMetadata(yaml, "&2Sugar Cane",
                    "Compact sugar cane module from donut.build; add collection below.", 7, 34, 5,
                    "Sugar cane, sand, water, collection hoppers", 1_400_255.85, 2_800_000, 4,
                    "https://www.donut.build/schematic/sugar-cane-farm-module");
            default -> { }
        }
    }

    private void applyFarmMetadata(FileConfiguration yaml, String displayName, String description,
                                   int width, int length, int height, String requirements,
                                   double estimatedMaterialCost, double estimatedMoneyPerHour,
                                   int moneySpeedRating, String sourceUrl) {
        yaml.set("displayName", displayName);
        yaml.set("description", description);
        yaml.set("width", width);
        yaml.set("length", length);
        yaml.set("height", height);
        yaml.set("buildTimeSeconds", 150);
        yaml.set("requirements", requirements);
        yaml.set("estimatedMaterialCost", estimatedMaterialCost);
        yaml.set("estimatedMoneyPerHour", estimatedMoneyPerHour);
        yaml.set("moneySpeedRating", moneySpeedRating);
        yaml.set("sourceUrl", sourceUrl);
        yaml.set("layout", null);
    }

    @Override public void onDisable() {
        if (dynamicShopCommand != null) {
            removeShopCommand(getServer().getCommandMap(), dynamicShopCommand);
            dynamicShopCommand = null;
        }
        if (previews != null) previews.shutdown();
        if (builds != null) builds.shutdown(getConfig().getBoolean("safety.rollback-on-disable", true));
        if (ledger != null) ledger.save();
        getLogger().info("kyroxFarmshop disabled safely.");
    }

    public NamespacedKey key(String value) { return new NamespacedKey(this, value); }
    public MessageService getMessages() { return messages; }
    public FarmRegistry getFarms() { return farms; }
    public EconomyService getEconomy() { return economy; }
    public ToolLedger getLedger() { return ledger; }
    public ItemFactory getItems() { return items; }
    public BuildManager getBuilds() { return builds; }
    public PreviewManager getPreviews() { return previews; }
    public GuiService getGui() { return gui; }
}
