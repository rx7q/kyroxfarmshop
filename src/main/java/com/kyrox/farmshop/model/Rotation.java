package com.kyrox.farmshop.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Rotation {
    private Rotation() { }

    public static int normalize(int rotation) {
        return Math.floorMod(rotation, 4);
    }

    public static int width(FarmDefinition farm, int rotation) {
        return normalize(rotation) % 2 == 0 ? farm.width() : farm.length();
    }

    public static int length(FarmDefinition farm, int rotation) {
        return normalize(rotation) % 2 == 0 ? farm.length() : farm.width();
    }

    public static List<BlockPlacement> transform(FarmDefinition farm, int rotation) {
        int normalized = normalize(rotation);
        List<BlockPlacement> result = new ArrayList<>(farm.placements().size());
        for (BlockPlacement source : farm.placements()) {
            int x;
            int z;
            switch (normalized) {
                case 1 -> {
                    x = farm.length() - 1 - source.z();
                    z = source.x();
                }
                case 2 -> {
                    x = farm.width() - 1 - source.x();
                    z = farm.length() - 1 - source.z();
                }
                case 3 -> {
                    x = source.z();
                    z = farm.width() - 1 - source.x();
                }
                default -> {
                    x = source.x();
                    z = source.z();
                }
            }
            result.add(new BlockPlacement(x, source.y(), z, source.data()));
        }
        result.sort(Comparator.comparingInt(BlockPlacement::y)
                .thenComparingInt(BlockPlacement::z)
                .thenComparingInt(BlockPlacement::x));
        return List.copyOf(result);
    }
}
