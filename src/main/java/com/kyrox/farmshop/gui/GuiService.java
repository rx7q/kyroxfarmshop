package com.kyrox.farmshop.gui;

import com.kyrox.farmshop.KyroxFarmshopPlugin;
import com.kyrox.farmshop.model.FarmDefinition;
import com.kyrox.farmshop.model.PreviewSession;
import com.kyrox.farmshop.service.MessageService;
import com.kyrox.farmshop.service.SoundService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class GuiService {
    public static final String ACTION_KEY = "gui_action";
    private final KyroxFarmshopPlugin plugin;

    public GuiService(KyroxFarmshopPlugin plugin) { this.plugin = plugin; }

    public void openShop(Player player) {
        FileConfiguration config = plugin.getConfig();
        int rows = Math.max(1, Math.min(6, config.getInt("gui.shop.rows", 6)));
        int size = rows * 9;
        String title = config.getString("gui.shop.title",
                config.getString("shop-title", "&0&l✦ &6&lKyrox Farmshop &0&l✦"));
        ShopHolder holder = new ShopHolder();
        Inventory inventory = Bukkit.createInventory(holder, size, MessageService.component(title));
        holder.bind(inventory);

        Material fillerMaterial = guiMaterial("gui.shop.filler-material", Material.BLACK_STAINED_GLASS_PANE);
        Material accentMaterial = guiMaterial("gui.shop.accent-material", Material.ORANGE_STAINED_GLASS_PANE);
        ItemStack filler = item(fillerMaterial, "&8", List.of());
        ItemStack accent = item(accentMaterial, "&8", List.of());
        for (int slot = 0; slot < size; slot++) inventory.setItem(slot, filler.clone());
        List<Integer> accents = config.getIntegerList("gui.shop.accent-slots");
        if (accents.isEmpty()) {
            for (int slot = 1; slot <= 9; slot++) accents.add(slot);
            if (rows > 1) for (int slot = size - 8; slot <= size; slot++) accents.add(slot);
        }
        for (int oneBased : accents) {
            int slot = oneBased - 1;
            if (slot >= 0 && slot < size) inventory.setItem(slot, accent.clone());
        }

        int headerSlot = validSlot(config.getInt("gui.shop.header.slot", 5), size);
        int infoSlot = validSlot(config.getInt("gui.shop.info.slot", Math.max(1, size - 4)), size);
        if (headerSlot >= 0) {
            inventory.setItem(headerSlot, item(guiMaterial("gui.shop.header.icon", Material.GOLD_INGOT),
                    config.getString("gui.shop.header.name", "&6&lKYROX FARMS"),
                    globalLore("gui.shop.header.lore", List.of(
                            "&7Compact farms • safe deployment",
                            "&8Use &f/%command% &8to open this menu."))));
        }

        Set<Integer> reserved = new HashSet<>();
        if (headerSlot >= 0) reserved.add(headerSlot);
        if (infoSlot >= 0) reserved.add(infoSlot);
        List<Integer> automaticSlots = configuredFarmSlots(size);
        int automaticIndex = 0;
        for (FarmDefinition farm : plugin.getFarms().all()) {
            int slot = validSlot(farm.guiSlot(), size);
            if (slot < 0 || reserved.contains(slot)) {
                slot = -1;
                while (automaticIndex < automaticSlots.size()) {
                    int candidate = automaticSlots.get(automaticIndex++);
                    if (!reserved.contains(candidate)) {
                        slot = candidate;
                        break;
                    }
                }
            }
            if (slot < 0) break;
            reserved.add(slot);
            String cardName = replaceFarm(config.getString("gui.shop.card.name", "%name%"), farm);
            List<String> cardLore = config.getStringList("gui.shop.card.lore");
            if (cardLore.isEmpty()) cardLore = defaultCardLore();
            List<String> renderedLore = new ArrayList<>(cardLore.size());
            for (String line : cardLore) renderedLore.add(replaceFarm(line, farm));
            ItemStack display = farmItem(farm);
            inventory.setItem(slot, display);
        }

        if (infoSlot >= 0) {
            inventory.setItem(infoSlot, item(guiMaterial("gui.shop.info.icon", Material.NETHER_STAR),
                    config.getString("gui.shop.info.name", "&6&lKyrox Farmshop"),
                    globalLore("gui.shop.info.lore", List.of(
                            "&7Choose a farm to receive a safe",
                            "&7one-use deployment tool.",
                            "",
                            "&7Economy: &f%economy%",
                            "&7Command: &f/%command%",
                            "&8Drop a tool to transfer it safely."))));
        }
        player.openInventory(inventory);
        SoundService.play(player, config.getString("gui.sounds.open", "UI_BUTTON_CLICK"), 1.0f, 1.0f);
    }

    public ItemStack farmItem(FarmDefinition farm) {
        FileConfiguration config = plugin.getConfig();
        String cardName = replaceFarm(config.getString("gui.shop.card.name", "%name%"), farm);
        List<String> cardLore = config.getStringList("gui.shop.card.lore");
        if (cardLore.isEmpty()) cardLore = defaultCardLore();
        List<String> renderedLore = new ArrayList<>(cardLore.size());
        for (String line : cardLore) renderedLore.add(replaceFarm(line, farm));
        ItemStack display = item(farm.icon(), cardName, renderedLore);
        setAction(display, "farm:" + farm.id());
        return display;
    }

    public void openConfirmation(Player player, FarmDefinition farm) {
        FileConfiguration config = plugin.getConfig();
        ConfirmationHolder holder = new ConfirmationHolder(player.getUniqueId(), farm.id());
        String title = config.getString("gui.confirmation.title", "&0&l✦ &6Confirm Purchase &8• %farm%")
                .replace("%farm%", farm.displayName());
        int rows = Math.max(1, Math.min(6, config.getInt("gui.confirmation.rows", 3)));
        int size = rows * 9;
        Inventory inventory = Bukkit.createInventory(holder, size, MessageService.component(title));
        holder.bind(inventory);

        ItemStack filler = item(guiMaterial("gui.confirmation.filler-material", Material.BLACK_STAINED_GLASS_PANE),
                "&8", List.of());
        for (int slot = 0; slot < size; slot++) inventory.setItem(slot, filler.clone());

        ItemStack accent = item(guiMaterial("gui.confirmation.accent-material", Material.ORANGE_STAINED_GLASS_PANE),
                "&8", List.of());
        List<Integer> accentSlots = config.getIntegerList("gui.confirmation.accent-slots");
        if (accentSlots.isEmpty()) {
            accentSlots = List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 19, 20, 21, 22, 23, 24, 25, 26, 27);
        }
        for (int oneBased : accentSlots) {
            int slot = validSlot(oneBased, size);
            if (slot >= 0) inventory.setItem(slot, accent.clone());
        }

        int farmSlot = validSlot(config.getInt("gui.confirmation.farm-slot", 14), size);
        if (farmSlot >= 0) {
            inventory.setItem(farmSlot, farmItem(farm));
        }

        int confirmSlot = validSlot(config.getInt("gui.confirmation.confirm-button.slot", 12), size);
        if (confirmSlot >= 0) {
            Material mat = guiMaterial("gui.confirmation.confirm-button.material", Material.LIME_CONCRETE);
            String name = config.getString("gui.confirmation.confirm-button.name", "&a&l✔ CONFIRM PURCHASE");
            List<String> lore = config.getStringList("gui.confirmation.confirm-button.lore");
            if (lore.isEmpty()) {
                lore = List.of(
                        "&7Click to confirm purchase of &e%farm%&7.",
                        "",
                        "&7Price: &f%price%",
                        "&a▸ Tool will be added to your inventory.");
            }
            List<String> rendered = lore.stream().map(l -> replaceFarm(l, farm)).toList();
            ItemStack confirmBtn = item(mat, replaceFarm(name, farm), rendered);
            setAction(confirmBtn, "confirm_purchase:" + farm.id());
            inventory.setItem(confirmSlot, confirmBtn);
        }

        int cancelSlot = validSlot(config.getInt("gui.confirmation.cancel-button.slot", 16), size);
        if (cancelSlot >= 0) {
            Material mat = guiMaterial("gui.confirmation.cancel-button.material", Material.RED_CONCRETE);
            String name = config.getString("gui.confirmation.cancel-button.name", "&c&l✖ CANCEL");
            List<String> lore = config.getStringList("gui.confirmation.cancel-button.lore");
            if (lore.isEmpty()) {
                lore = List.of(
                        "&7Click to cancel and return to shop.",
                        "&7No money will be charged.");
            }
            List<String> rendered = lore.stream().map(l -> replaceFarm(l, farm)).toList();
            ItemStack cancelBtn = item(mat, replaceFarm(name, farm), rendered);
            setAction(cancelBtn, "cancel_purchase");
            inventory.setItem(cancelSlot, cancelBtn);
        }

        player.openInventory(inventory);
        SoundService.play(player, config.getString("gui.sounds.open", "UI_BUTTON_CLICK"), 1.0f, 1.0f);
    }

    public void openControl(Player player, PreviewSession session) {
        FileConfiguration config = plugin.getConfig();
        ControlHolder holder = new ControlHolder(player.getUniqueId());
        String title = config.getString("gui.control.title", "&0&l✦ &6Place Farm &8• %farm%")
                .replace("%farm%", session.farm().displayName());
        int rows = Math.max(1, Math.min(6, config.getInt("gui.control.rows", 3)));
        int size = rows * 9;
        Inventory inventory = Bukkit.createInventory(holder, size, MessageService.component(title));
        holder.bind(inventory);

        ItemStack filler = item(guiMaterial("gui.control.filler-material", Material.GRAY_STAINED_GLASS_PANE),
                "&8", List.of());
        for (int slot = 0; slot < size; slot++) inventory.setItem(slot, filler.clone());

        ItemStack accent = item(guiMaterial("gui.control.accent-material", Material.ORANGE_STAINED_GLASS_PANE),
                "&8", List.of());
        List<Integer> accentSlots = config.getIntegerList("gui.control.accent-slots");
        if (accentSlots.isEmpty()) {
            for (int slot = 1; slot <= 9; slot++) accentSlots.add(slot);
        }
        for (int oneBased : accentSlots) {
            int slot = validSlot(oneBased, size);
            if (slot >= 0) inventory.setItem(slot, accent.clone());
        }

        int leftSlot = validSlot(config.getInt("gui.control.rotate-left.slot", 11), size);
        if (leftSlot >= 0) {
            Material mat = guiMaterial("gui.control.rotate-left.material", Material.ORANGE_WOOL);
            String name = config.getString("gui.control.rotate-left.name", "&6&lRotate Left");
            List<String> lore = config.getStringList("gui.control.rotate-left.lore");
            if (lore.isEmpty()) lore = List.of("&7Turn the preview 90° left.");
            ItemStack left = item(mat, replaceFarm(name, session.farm()),
                    lore.stream().map(l -> replaceFarm(l, session.farm())).toList());
            setAction(left, "rotate_left");
            inventory.setItem(leftSlot, left);
        }

        int rightSlot = validSlot(config.getInt("gui.control.rotate-right.slot", 17), size);
        if (rightSlot >= 0) {
            Material mat = guiMaterial("gui.control.rotate-right.material", Material.ORANGE_WOOL);
            String name = config.getString("gui.control.rotate-right.name", "&6&lRotate Right");
            List<String> lore = config.getStringList("gui.control.rotate-right.lore");
            if (lore.isEmpty()) lore = List.of("&7Turn the preview 90° right.");
            ItemStack right = item(mat, replaceFarm(name, session.farm()),
                    lore.stream().map(l -> replaceFarm(l, session.farm())).toList());
            setAction(right, "rotate_right");
            inventory.setItem(rightSlot, right);
        }

        int infoSlot = validSlot(config.getInt("gui.control.info.slot", 12), size);
        if (infoSlot >= 0) {
            Material mat = guiMaterial("gui.control.info.material", Material.COMPASS);
            String name = config.getString("gui.control.info.name", "&e&lFarm Info");
            List<String> lore = config.getStringList("gui.control.info.lore");
            if (lore.isEmpty()) {
                lore = List.of(
                        "&7Farm: &f" + session.farm().displayName(),
                        "&7Rotation: &f" + (session.rotation() * 90) + "°",
                        "&7Footprint: &f" + session.farm().width() + 'x' + session.farm().length(),
                        "&7Blocks: &f" + session.farm().blockCount(),
                        "&7Build time: &f" + formatTime(session.farm().buildTimeSeconds()),
                        "&7Safety speed: &f" + session.farm().maxBlocksPerTick() + " blocks/tick");
            } else {
                lore = lore.stream().map(l -> replaceFarm(l, session.farm())
                        .replace("%rotation%", String.valueOf(session.rotation() * 90))).toList();
            }
            ItemStack info = item(mat, replaceFarm(name, session.farm()), lore);
            setAction(info, "info");
            inventory.setItem(infoSlot, info);
        }

        boolean valid = session.validation() != null && session.validation().valid();
        int confirmSlot = validSlot(config.getInt("gui.control.confirm.slot", 14), size);
        if (confirmSlot >= 0) {
            Material validMat = guiMaterial("gui.control.confirm.valid-material", Material.LIME_WOOL);
            Material invalidMat = guiMaterial("gui.control.confirm.invalid-material", Material.GRAY_WOOL);
            String validName = config.getString("gui.control.confirm.valid-name", "&a&lConfirm Build");
            String invalidName = config.getString("gui.control.confirm.invalid-name", "&7Confirm Build");
            List<String> validLore = config.getStringList("gui.control.confirm.valid-lore");
            if (validLore.isEmpty()) {
                validLore = List.of("&7Start the protected " + formatTime(session.farm().buildTimeSeconds()) + " build.");
            }
            List<String> invalidLore = config.getStringList("gui.control.confirm.invalid-lore");
            if (invalidLore.isEmpty()) {
                invalidLore = List.of("&cPlacement is invalid.");
            }
            List<String> lore = (valid ? validLore : invalidLore).stream()
                    .map(l -> replaceFarm(l, session.farm())).toList();
            ItemStack confirm = item(valid ? validMat : invalidMat,
                    replaceFarm(valid ? validName : invalidName, session.farm()), lore);
            setAction(confirm, "confirm");
            inventory.setItem(confirmSlot, confirm);
        }

        int cancelSlot = validSlot(config.getInt("gui.control.cancel.slot", 16), size);
        if (cancelSlot >= 0) {
            Material mat = guiMaterial("gui.control.cancel.material", Material.RED_WOOL);
            String name = config.getString("gui.control.cancel.name", "&c&lCancel");
            List<String> lore = config.getStringList("gui.control.cancel.lore");
            if (lore.isEmpty()) lore = List.of("&7Close this preview safely.");
            ItemStack cancel = item(mat, replaceFarm(name, session.farm()),
                    lore.stream().map(l -> replaceFarm(l, session.farm())).toList());
            setAction(cancel, "cancel");
            inventory.setItem(cancelSlot, cancel);
        }

        player.openInventory(inventory);
        SoundService.play(player, config.getString("gui.sounds.open", "UI_BUTTON_CLICK"), 1.0f, 1.0f);
    }

    private List<Integer> configuredFarmSlots(int size) {
        List<Integer> configured = plugin.getConfig().getIntegerList("gui.shop.farm-slots");
        if (configured.isEmpty()) configured = List.of(11, 12, 13, 14, 15, 16, 17, 20, 21, 22, 23, 24, 25, 26);
        List<Integer> result = new ArrayList<>();
        for (int oneBased : configured) {
            int slot = validSlot(oneBased, size);
            if (slot >= 0 && !result.contains(slot)) result.add(slot);
        }
        return result;
    }

    private int validSlot(int oneBased, int size) {
        int slot = oneBased - 1;
        return slot >= 0 && slot < size ? slot : -1;
    }

    private Material guiMaterial(String path, Material fallback) {
        Material material = Material.matchMaterial(plugin.getConfig().getString(path, fallback.name()));
        return material == null || material.isAir() || !material.isItem() ? fallback : material;
    }

    private List<String> globalLore(String path, List<String> fallback) {
        List<String> configured = plugin.getConfig().getStringList(path);
        if (configured.isEmpty()) configured = fallback;
        List<String> result = new ArrayList<>(configured.size());
        for (String line : configured) result.add(replaceGlobal(line));
        return result;
    }

    private List<String> defaultCardLore() {
        return List.of(
                "&8━━━━━━━━━━━━━━━━",
                "&7%description%",
                "",
                "&eSpecifications",
                "&7Output &8» &f%output%",
                "&7Size &8» &f%size%",
                "&7Blocks &8» &f%blocks%",
                "&7Build time &8» &f%time%",
                "&7Safety speed &8» &f%speed% blocks/tick",
                "&7Requirements &8» &f%requirements%",
                "&7Material cost &8» &e%material_cost%",
                "&7Money speed &8» &f%rating%",
                "&7Est. income &8» &e%income%",
                "",
                "&7Price &8» %price%",
                "&bSource &8» &f%source%",
                "%action%",
                "&8━━━━━━━━━━━━━━━━");
    }

    private String replaceFarm(String input, FarmDefinition farm) {
        return replaceGlobal(input)
                .replace("%id%", farm.id())
                .replace("%name%", farm.displayName())
                .replace("%description%", farm.description())
                .replace("%output%", farm.outputType())
                .replace("%size%", farm.width() + "x" + farm.length() + "x" + farm.height())
                .replace("%blocks%", String.valueOf(farm.blockCount()))
                .replace("%time%", formatTime(farm.buildTimeSeconds()))
                .replace("%speed%", String.valueOf(farm.maxBlocksPerTick()))
                .replace("%requirements%", farm.requirements())
                .replace("%material_cost%", formatCost(farm.estimatedMaterialCost()))
                .replace("%rating%", rating(farm.moneySpeedRating()))
                .replace("%income%", formatEstimate(farm))
                .replace("%price%", plugin.getEconomy().isPaidMode()
                        ? "&e" + plugin.getEconomy().format(farm.price()) : "&aFREE")
                .replace("%source%", farm.sourceUrl().isBlank() ? "bundled" : farm.sourceUrl())
                .replace("%action%", farm.available()
                        ? "&a▸ Click to buy / receive tool" : "&cUnavailable");
    }

    private String replaceGlobal(String input) {
        if (input == null) return "";
        return input.replace("%command%", plugin.shopCommandName())
                .replace("%permission%", plugin.shopPermission())
                .replace("%economy%", plugin.getEconomy().isPaidMode() ? "Vault" : "Free mode")
                .replace("%farm_count%", String.valueOf(plugin.getFarms().size()));
    }

    private ItemStack item(Material material, String name, List<String> lore) {
        Material safeMaterial = material == null || material.isAir() || !material.isItem()
                ? Material.BARRIER : material;
        ItemStack stack = new ItemStack(safeMaterial);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(MessageService.component(name));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE);
        meta.lore(lore.stream().map(MessageService::component).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    private void setAction(ItemStack item, String action) {
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(plugin.key(ACTION_KEY), PersistentDataType.STRING, action);
        item.setItemMeta(meta);
    }

    public String action(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer()
                .get(plugin.key(ACTION_KEY), PersistentDataType.STRING);
    }

    private String formatTime(int seconds) {
        int safeSeconds = Math.max(0, seconds);
        return String.format("%02d:%02d", safeSeconds / 60, safeSeconds % 60);
    }

    private String rating(int rating) {
        if (rating < 1) return "&7Not rated";
        int safe = Math.min(5, rating);
        return "&a" + "★".repeat(safe) + "&8" + "★".repeat(5 - safe);
    }

    private String formatEstimate(FarmDefinition farm) {
        if (farm.estimatedMoneyPerHour() <= 0.0D) return "variable / configure";
        return plugin.getEconomy().formatCurrency(farm.estimatedMoneyPerHour()) + " / hour (estimate)";
    }

    private String formatCost(double amount) {
        return amount <= 0.0D ? "variable / configure" : plugin.getEconomy().formatCurrency(amount);
    }
}
