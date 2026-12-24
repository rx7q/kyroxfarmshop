package com.kyrox.farmshop.gui;

import java.util.UUID;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class ConfirmationHolder implements InventoryHolder {
    private final UUID owner;
    private final String farmId;
    private Inventory inventory;

    public ConfirmationHolder(UUID owner, String farmId) {
        this.owner = owner;
        this.farmId = farmId;
    }

    public UUID owner() { return owner; }
    public String farmId() { return farmId; }
    public void bind(Inventory inventory) { this.inventory = inventory; }
    @Override public Inventory getInventory() { return inventory; }
}
