package com.kyrox.farmshop.model;

import java.util.List;
import java.util.Locale;
import org.bukkit.Material;

public final class FarmDefinition {
    private final String id;
    private final String displayName;
    private final String description;
    private final String outputType;
    private final double price;
    private final Material icon;
    private final String schematicPath;
    private final int width;
    private final int length;
    private final int height;
    private final int buildTimeSeconds;
    private final int maxBlocksPerTick;
    private final int guiSlot;
    private final List<BlockPlacement> placements;
    private final String unavailableReason;
    private final String sourceUrl;
    private final double estimatedMaterialCost;
    private final double estimatedMoneyPerHour;
    private final int moneySpeedRating;
    private final String requirements;

    public FarmDefinition(
            String id,
            String displayName,
            String description,
            String outputType,
            double price,
            Material icon,
            String schematicPath,
            int width,
            int length,
            int height,
            int buildTimeSeconds,
            int maxBlocksPerTick,
            int guiSlot,
            List<BlockPlacement> placements,
            String unavailableReason,
            String sourceUrl,
            double estimatedMaterialCost,
            double estimatedMoneyPerHour,
            int moneySpeedRating,
            String requirements) {
        this.id = id.toLowerCase(Locale.ROOT);
        this.displayName = displayName;
        this.description = description;
        this.outputType = outputType;
        this.price = price;
        this.icon = icon;
        this.schematicPath = schematicPath;
        this.width = width;
        this.length = length;
        this.height = height;
        this.buildTimeSeconds = buildTimeSeconds;
        this.maxBlocksPerTick = maxBlocksPerTick;
        this.guiSlot = guiSlot;
        this.placements = List.copyOf(placements);
        this.unavailableReason = unavailableReason;
        this.sourceUrl = sourceUrl == null ? "" : sourceUrl;
        this.estimatedMaterialCost = estimatedMaterialCost;
        this.estimatedMoneyPerHour = estimatedMoneyPerHour;
        this.moneySpeedRating = moneySpeedRating;
        this.requirements = requirements == null ? "Not specified" : requirements;
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public String description() { return description; }
    public String outputType() { return outputType; }
    public double price() { return price; }
    public Material icon() { return icon; }
    public String schematicPath() { return schematicPath; }
    public int width() { return width; }
    public int length() { return length; }
    public int height() { return height; }
    public int buildTimeSeconds() { return buildTimeSeconds; }
    public int maxBlocksPerTick() { return maxBlocksPerTick; }
    /** One-based shop slot, or zero to use the next configured automatic slot. */
    public int guiSlot() { return guiSlot; }
    public List<BlockPlacement> placements() { return placements; }
    public boolean available() { return unavailableReason == null && !placements.isEmpty(); }
    public String unavailableReason() { return unavailableReason; }
    public int blockCount() { return placements.size(); }
    public String sourceUrl() { return sourceUrl; }
    public double estimatedMaterialCost() { return estimatedMaterialCost; }
    public double estimatedMoneyPerHour() { return estimatedMoneyPerHour; }
    public int moneySpeedRating() { return moneySpeedRating; }
    public String requirements() { return requirements; }
}
