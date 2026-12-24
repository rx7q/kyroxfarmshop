package com.kyrox.farmshop.model;

public record PlacementResult(boolean valid, String messageKey, String detail) {
    public static PlacementResult ok() {
        return new PlacementResult(true, null, null);
    }

    public static PlacementResult invalid(String key, String detail) {
        return new PlacementResult(false, key, detail);
    }
}
