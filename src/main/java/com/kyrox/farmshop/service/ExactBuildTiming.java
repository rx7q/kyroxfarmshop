package com.kyrox.farmshop.service;

/** Pure tick arithmetic used by the main-thread build task. */
public final class ExactBuildTiming {
    private ExactBuildTiming() { }

    public static long targetBlocks(long totalBlocks, long durationTicks, long elapsedTicks) {
        if (totalBlocks < 0 || durationTicks < 1) throw new IllegalArgumentException("Invalid build timing");
        long elapsed = Math.max(0, Math.min(elapsedTicks, durationTicks));
        return Math.min(totalBlocks, (long) Math.floor(totalBlocks * (elapsed / (double) durationTicks)));
    }
}
