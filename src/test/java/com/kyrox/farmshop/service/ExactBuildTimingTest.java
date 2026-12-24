package com.kyrox.farmshop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

class ExactBuildTimingTest {
    @Test
    void twoAndHalfMinutesAlwaysEndsAtAllBlocks() {
        assertEquals(0, ExactBuildTiming.targetBlocks(23, 3000, 0));
        assertEquals(11, ExactBuildTiming.targetBlocks(23, 3000, 1500));
        assertEquals(23, ExactBuildTiming.targetBlocks(23, 3000, 3000));
        assertEquals(23, ExactBuildTiming.targetBlocks(23, 3000, 4000));
    }

    @Test
    void targetIsMonotonicAndNeverExceedsTotal() {
        long previous = 0;
        for (long tick = 0; tick <= 3000; tick++) {
            long target = ExactBuildTiming.targetBlocks(10_000, 3000, tick);
            assertEquals(true, target >= previous && target <= 10_000);
            previous = target;
        }
        assertEquals(10_000, previous);
    }

    @Test
    void invalidDurationIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> ExactBuildTiming.targetBlocks(1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> ExactBuildTiming.targetBlocks(-1, 6000, 0));
    }
}
