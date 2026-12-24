package com.kyrox.farmshop.model;

import java.util.List;
import java.util.UUID;
import org.bukkit.Location;

public final class PreviewSession {
    private final UUID owner;
    private final UUID toolId;
    private final FarmDefinition farm;
    private final Location origin;
    private int rotation;
    private List<BlockPlacement> transformed;
    private PlacementResult validation;

    public PreviewSession(UUID owner, UUID toolId, FarmDefinition farm, Location origin) {
        this.owner = owner;
        this.toolId = toolId;
        this.farm = farm;
        this.origin = origin.clone();
        this.rotation = 0;
        refresh();
    }

    public void rotate(int amount) {
        rotation = Rotation.normalize(rotation + amount);
        refresh();
    }

    public void refresh() {
        transformed = Rotation.transform(farm, rotation);
    }

    public UUID owner() { return owner; }
    public UUID toolId() { return toolId; }
    public FarmDefinition farm() { return farm; }
    public Location origin() { return origin.clone(); }
    public int rotation() { return rotation; }
    public List<BlockPlacement> transformed() { return transformed; }
    public PlacementResult validation() { return validation; }
    public void validation(PlacementResult validation) { this.validation = validation; }
}
