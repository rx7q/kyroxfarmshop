package com.kyrox.farmshop.gui;

import java.util.UUID;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class ControlHolder implements InventoryHolder {
    private final UUID owner;
    private Inventory inventory;

    public ControlHolder(UUID owner) { this.owner = owner; }
    public UUID owner() { return owner; }
    public void bind(Inventory inventory) { this.inventory = inventory; }
    @Override public Inventory getInventory() { return inventory; }
}
