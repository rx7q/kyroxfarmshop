package com.kyrox.farmshop.model;

import org.bukkit.block.data.BlockData;

/** A single non-air block in a farm template. */
public record BlockPlacement(int x, int y, int z, BlockData data) {
    public BlockPlacement {
        if (data == null) {
            throw new IllegalArgumentException("Block data cannot be null");
        }
        data = data.clone();
    }
}
