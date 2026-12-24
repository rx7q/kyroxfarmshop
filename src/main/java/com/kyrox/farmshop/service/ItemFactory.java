package com.kyrox.farmshop.service;

import com.kyrox.farmshop.model.FarmDefinition;
import com.kyrox.farmshop.model.ToolData;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class ItemFactory {
    private final NamespacedKey farmKey;
    private final NamespacedKey toolKey;
    private final NamespacedKey ownerKey;
    private final NamespacedKey oneUseKey;
    private final ToolLedger ledger;

    public ItemFactory(JavaPlugin plugin, ToolLedger ledger) {
        this.farmKey = new NamespacedKey(plugin, "farm_id");
        this.toolKey = new NamespacedKey(plugin, "tool_id");
        this.ownerKey = new NamespacedKey(plugin, "owner_uuid");
        this.oneUseKey = new NamespacedKey(plugin, "one_use");
        this.ledger = ledger;
    }

    public ItemStack createTool(FarmDefinition farm, UUID owner) {
        UUID id = UUID.randomUUID();
        ItemStack item = new ItemStack(Material.GOLDEN_SHOVEL, 1);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageService.component("&6&lKyrox Farm Tool"));
        meta.lore(java.util.List.of(
                MessageService.component("&8━━━━━━━━━━━━━━━━"),
                MessageService.component("&7Farm: &f" + farm.displayName()),
                MessageService.component("&eRight-click a block to preview"),
                MessageService.component("&aOne use • drop to transfer safely"),
                MessageService.component("&8Server-verified ownership"),
                MessageService.component("&8━━━━━━━━━━━━━━━━")));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        if (meta instanceof Damageable damageable) {
            damageable.setDamage(Math.max(0, item.getType().getMaxDurability() - 1));
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(farmKey, PersistentDataType.STRING, farm.id());
        pdc.set(toolKey, PersistentDataType.STRING, id.toString());
        pdc.set(ownerKey, PersistentDataType.STRING, owner.toString());
        pdc.set(oneUseKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        ledger.issue(id, owner, farm.id());
        return item;
    }

    public ToolData read(ItemStack item) {
        if (item == null || item.getType() != Material.GOLDEN_SHOVEL || item.getAmount() != 1) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (!Byte.valueOf((byte) 1).equals(pdc.get(oneUseKey, PersistentDataType.BYTE))) {
            return null;
        }
        try {
            String farm = pdc.get(farmKey, PersistentDataType.STRING);
            UUID toolId = UUID.fromString(pdc.get(toolKey, PersistentDataType.STRING));
            UUID owner = UUID.fromString(pdc.get(ownerKey, PersistentDataType.STRING));
            return farm == null ? null : new ToolData(farm, toolId, owner);
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return null;
        }
    }

    public boolean isValidFor(Player player, ItemStack item, FarmDefinition farm) {
        ToolData data = read(item);
        return data != null && data.owner().equals(player.getUniqueId())
                && data.farmId().equalsIgnoreCase(farm.id())
                && ledger.isIssued(data.toolId(), player.getUniqueId(), farm.id());
    }

    public boolean removeExact(Player player, UUID toolId) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ToolData data = read(contents[slot]);
            if (data != null && data.toolId().equals(toolId)) {
                inventory.setItem(slot, null);
                return true;
            }
        }
        return false;
    }

    /** Updates only the owner marker after a verified player-to-player pickup. */
    public boolean transferOwner(ItemStack item, UUID owner) {
        if (item == null || owner == null || !isProtectedTool(item)) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        meta.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.toString());
        item.setItemMeta(meta);
        return true;
    }

    public boolean isTool(ItemStack item) { return read(item) != null; }

    /**
     * Detects both valid tools and malformed/stacked copies carrying our
     * marker. Such a copy must also be blocked from inventory recipes and
     * transport events so it cannot enter a dupe path.
     */
    public boolean isProtectedTool(ItemStack item) {
        if (item == null || item.getType() != Material.GOLDEN_SHOVEL || !item.hasItemMeta()) return false;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        return Byte.valueOf((byte) 1).equals(pdc.get(oneUseKey, PersistentDataType.BYTE))
                && pdc.has(toolKey, PersistentDataType.STRING)
                && pdc.has(farmKey, PersistentDataType.STRING)
                && pdc.has(ownerKey, PersistentDataType.STRING);
    }
}
