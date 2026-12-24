package com.kyrox.farmshop.model;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;

public record BuildArea(UUID worldId, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public static BuildArea from(World world, Location origin, FarmDefinition farm, int rotation) {
        return new BuildArea(world.getUID(), origin.getBlockX(), origin.getBlockY(), origin.getBlockZ(),
                origin.getBlockX() + Rotation.width(farm, rotation) - 1,
                origin.getBlockY() + farm.height() - 1,
                origin.getBlockZ() + Rotation.length(farm, rotation) - 1);
    }

    public boolean contains(Location location) {
        if (location.getWorld() == null || !location.getWorld().getUID().equals(worldId)) {
            return false;
        }
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public boolean overlaps(BuildArea other) {
        return worldId.equals(other.worldId)
                && minX <= other.maxX && maxX >= other.minX
                && minY <= other.maxY && maxY >= other.minY
                && minZ <= other.maxZ && maxZ >= other.minZ;
    }
}
