package com.kyrox.farmshop.listener;

import com.kyrox.farmshop.KyroxFarmshopPlugin;
import com.kyrox.farmshop.gui.ControlHolder;
import com.kyrox.farmshop.gui.ShopHolder;
import com.kyrox.farmshop.model.FarmDefinition;
import com.kyrox.farmshop.model.ToolData;
import com.kyrox.farmshop.service.MessageService;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public final class GameplayListener implements Listener {
    private final KyroxFarmshopPlugin plugin;

    public GameplayListener(KyroxFarmshopPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        org.bukkit.block.Block clicked = event.getClickedBlock();
        if (clicked != null && plugin.getBuilds().isReserved(clicked.getLocation())) {
            event.setCancelled(true);
            plugin.getBuilds().pushOut(event.getPlayer());
            plugin.getMessages().send(event.getPlayer(), "area-reserved");
            return;
        }
        ItemStack item = event.getItem();
        ToolData tool = plugin.getItems().read(item);
        if (tool == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        FarmDefinition farm = plugin.getFarms().get(tool.farmId());
        if (farm == null || !farm.available()) {
            plugin.getMessages().send(player, "farm-unavailable", Map.of("detail", farm == null ? "unknown farm" : farm.unavailableReason()));
            return;
        }
        if (!plugin.getItems().isValidFor(player, item, farm)) {
            plugin.getMessages().send(player, "invalid-tool");
            return;
        }
        if (!player.hasPermission("farmdeployer.use") && !player.hasPermission("farmdeployer.bypass")) {
            plugin.getMessages().send(player, "no-permission");
            return;
        }
        if (clicked == null) return;
        plugin.getPreviews().start(player, farm, tool, clicked.getRelative(event.getBlockFace()).getLocation());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        boolean pluginGui = event.getView().getTopInventory().getHolder() instanceof ShopHolder
                || event.getView().getTopInventory().getHolder() instanceof ControlHolder
                || event.getView().getTopInventory().getHolder() instanceof com.kyrox.farmshop.gui.ConfirmationHolder;
        if (!pluginGui) {
            if (!isDropAction(event.getAction()) && (plugin.getItems().isProtectedTool(event.getCurrentItem())
                    || plugin.getItems().isProtectedTool(event.getCursor()))) event.setCancelled(true);
            return;
        }

        // The shop owns only its top inventory. Keep ordinary player inventory
        // clicks usable underneath it, including moving or dropping farm loot.
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            if (!isDropAction(event.getAction()) && (plugin.getItems().isProtectedTool(event.getCurrentItem())
                    || plugin.getItems().isProtectedTool(event.getCursor()))) event.setCancelled(true);
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() == null
                || event.getClickedInventory() != event.getView().getTopInventory()) return;

        if (event.getView().getTopInventory().getHolder() instanceof ShopHolder) {
            String action = plugin.getGui().action(event.getCurrentItem());
            if (action != null && action.startsWith("farm:")) {
                String farmId = action.substring("farm:".length());
                if (plugin.getConfig().getBoolean("gui.confirmation.enabled", true)) {
                    FarmDefinition farm = plugin.getFarms().get(farmId);
                    if (farm != null && farm.available()) {
                        plugin.getGui().openConfirmation(player, farm);
                        return;
                    }
                }
                purchase(player, farmId);
            }
            return;
        }

        if (event.getView().getTopInventory().getHolder() instanceof com.kyrox.farmshop.gui.ConfirmationHolder holder) {
            if (!holder.owner().equals(player.getUniqueId())) return;
            String action = plugin.getGui().action(event.getCurrentItem());
            if (action == null) return;
            if (action.startsWith("confirm_purchase:")) {
                String farmId = action.substring("confirm_purchase:".length());
                player.closeInventory();
                purchase(player, farmId);
            } else if (action.equals("cancel_purchase")) {
                com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.cancel", "UI_BUTTON_CLICK"), 1.0f, 1.0f);
                plugin.getGui().openShop(player);
            }
            return;
        }

        ControlHolder holder = (ControlHolder) event.getView().getTopInventory().getHolder();
        if (!holder.owner().equals(player.getUniqueId())) return;
        String action = plugin.getGui().action(event.getCurrentItem());
        if (action == null) return;
        switch (action) {
            case "rotate_left" -> {
                com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.rotate", "UI_BUTTON_CLICK"), 1.0f, 1.2f);
                plugin.getPreviews().rotate(player, -1);
            }
            case "rotate_right" -> {
                com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.rotate", "UI_BUTTON_CLICK"), 1.0f, 1.2f);
                plugin.getPreviews().rotate(player, 1);
            }
            case "confirm" -> {
                com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.confirm", "ENTITY_PLAYER_LEVELUP"), 1.0f, 1.0f);
                plugin.getPreviews().confirm(player);
            }
            case "cancel" -> {
                com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.cancel", "UI_BUTTON_CLICK"), 1.0f, 0.8f);
                plugin.getPreviews().cancel(player, true);
                player.closeInventory();
            }
            case "info" -> {
                com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.click", "UI_BUTTON_CLICK"), 1.0f, 1.0f);
                plugin.getMessages().send(player, "farm-info", Map.of("farm", plugin.getPreviews().hasPreview(player.getUniqueId()) ? "active" : "none"));
            }
            default -> { }
        }
    }

    private void purchase(Player player, String id) {
        FarmDefinition farm = plugin.getFarms().get(id);
        if (farm == null || !farm.available()) {
            com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.error", "ENTITY_VILLAGER_NO"), 1.0f, 1.0f);
            plugin.getMessages().send(player, "farm-unavailable", Map.of("detail", farm == null ? "unknown farm" : farm.unavailableReason()));
            return;
        }
        if (plugin.getEconomy().isPaidMode() && !plugin.getEconomy().available()
                && farm.price() > 0.0D) {
            com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.error", "ENTITY_VILLAGER_NO"), 1.0f, 1.0f);
            plugin.getMessages().send(player, "economy-unavailable");
            return;
        }
        if (player.getInventory().firstEmpty() < 0) {
            com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.error", "ENTITY_VILLAGER_NO"), 1.0f, 1.0f);
            plugin.getMessages().send(player, "inventory-full");
            return;
        }
        if (!plugin.getEconomy().withdraw(player, farm.price())) {
            com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.error", "ENTITY_VILLAGER_NO"), 1.0f, 1.0f);
            plugin.getMessages().send(player, "not-enough-money", Map.of("price", plugin.getEconomy().format(farm.price())));
            return;
        }
        ItemStack tool = plugin.getItems().createTool(farm, player.getUniqueId());
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(tool);
        if (!leftovers.isEmpty()) {
            ToolData issuedTool = plugin.getItems().read(tool);
            if (issuedTool != null) {
                plugin.getLedger().revoke(issuedTool.toolId(), player.getUniqueId(), farm.id());
            }
            plugin.getEconomy().deposit(player, farm.price());
            com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.error", "ENTITY_VILLAGER_NO"), 1.0f, 1.0f);
            plugin.getMessages().send(player, "inventory-full");
            return;
        }
        com.kyrox.farmshop.service.SoundService.play(player, plugin.getConfig().getString("gui.sounds.purchase", "ENTITY_PLAYER_LEVELUP"), 1.0f, 1.0f);
        plugin.getMessages().send(player, "purchase-success", Map.of("farm", farm.displayName(), "price", plugin.getEconomy().format(farm.price())));
    }

    @EventHandler public void onDrag(InventoryDragEvent event) {
        boolean pluginGui = event.getView().getTopInventory().getHolder() instanceof ShopHolder
                || event.getView().getTopInventory().getHolder() instanceof ControlHolder
                || event.getView().getTopInventory().getHolder() instanceof com.kyrox.farmshop.gui.ConfirmationHolder;
        boolean touchesTop = event.getRawSlots().stream()
                .anyMatch(slot -> slot < event.getView().getTopInventory().getSize());
        if ((pluginGui && touchesTop)
                || plugin.getItems().isProtectedTool(event.getOldCursor())
                || event.getNewItems().values().stream().anyMatch(plugin.getItems()::isProtectedTool)) {
            event.setCancelled(true);
        }
    }

    @EventHandler public void onDrop(PlayerDropItemEvent event) {
        ItemStack item = event.getItemDrop().getItemStack();
        if (!plugin.getItems().isProtectedTool(item)) return;
        ToolData data = plugin.getItems().read(item);
        FarmDefinition farm = data == null ? null : plugin.getFarms().get(data.farmId());
        if (data != null && farm != null && farm.available()
                && plugin.getItems().isValidFor(event.getPlayer(), item, farm)) return;

        // Stale or malformed old tools are disposable. They cannot be reused:
        // the pickup handler removes them and hopper pickup remains blocked.
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryMove(InventoryMoveItemEvent event) {
        if (plugin.getItems().isProtectedTool(event.getItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryPickup(InventoryPickupItemEvent event) {
        if (plugin.getItems().isProtectedTool(event.getItem().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPickup(EntityPickupItemEvent event) {
        ItemStack item = event.getItem().getItemStack();
        if (!plugin.getItems().isProtectedTool(item)) return;
        if (!(event.getEntity() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }
        ToolData data = plugin.getItems().read(item);
        FarmDefinition farm = data == null ? null : plugin.getFarms().get(data.farmId());
        if (data == null || farm == null || !farm.available()
                || !plugin.getLedger().isIssued(data.toolId(), data.owner(), data.farmId())) {
            event.setCancelled(true);
            event.getItem().remove();
            return;
        }
        if (data.owner().equals(player.getUniqueId())) return;
        if (!plugin.getItems().transferOwner(item, player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (!plugin.getLedger().transfer(data.toolId(), data.owner(), player.getUniqueId(), data.farmId())) {
            plugin.getItems().transferOwner(item, data.owner());
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (plugin.getItems().isProtectedTool(item)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnvil(PrepareAnvilEvent event) {
        if (containsProtectedTool(event.getInventory().getContents())) event.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGrindstone(PrepareGrindstoneEvent event) {
        if (containsProtectedTool(event.getInventory().getContents())) event.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        if (plugin.getItems().isProtectedTool(event.getItem())) event.setCancelled(true);
    }

    @EventHandler public void onBreak(BlockBreakEvent event) {
        if (plugin.getBuilds().isReserved(event.getBlock().getLocation())) {
            event.setCancelled(true);
            plugin.getMessages().send(event.getPlayer(), "area-reserved");
        }
    }

    @EventHandler public void onPlace(BlockPlaceEvent event) {
        if (plugin.getBuilds().isReserved(event.getBlock().getLocation())) {
            event.setCancelled(true);
            plugin.getMessages().send(event.getPlayer(), "area-reserved");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        org.bukkit.Location location = event.getInventory().getLocation();
        if (location == null || !plugin.getBuilds().isReserved(location)) return;
        event.setCancelled(true);
        plugin.getBuilds().pushOut(player);
        plugin.getMessages().send(player, "area-reserved");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockY() == event.getTo().getBlockY()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) return;
        if (plugin.getBuilds().isReserved(event.getTo())) {
            plugin.getBuilds().pushOut(event.getPlayer(), event.getTo());
        }
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        plugin.getPreviews().cancel(event.getPlayer(), false);
        plugin.getBuilds().handleQuit(event.getPlayer());
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        plugin.getBuilds().handleJoin(event.getPlayer());
        plugin.getServer().getScheduler().runTask(plugin, event.getPlayer()::updateCommands);
    }

    @EventHandler public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(item -> {
            if (!plugin.getItems().isProtectedTool(item)) return false;
            ToolData data = plugin.getItems().read(item);
            if (data != null) plugin.getLedger().revoke(data.toolId(), data.owner(), data.farmId());
            return true;
        });
        plugin.getPreviews().cancel(event.getEntity(), false);
    }

    private boolean isDropAction(InventoryAction action) {
        return action == InventoryAction.DROP_ALL_SLOT || action == InventoryAction.DROP_ONE_SLOT;
    }

    private boolean containsProtectedTool(ItemStack[] contents) {
        for (ItemStack item : contents) if (plugin.getItems().isProtectedTool(item)) return true;
        return false;
    }
}
