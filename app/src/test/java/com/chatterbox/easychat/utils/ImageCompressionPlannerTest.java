package com.chatterbox.easychat.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ImageCompressionPlannerTest {

    private static int walkUntilStable(int[] sampleBytes) {
        int attempt = 0;
        while (true) {
            int next = ImageCompressionPlanner.nextAttempt(attempt, sampleBytes[attempt]);
            if (next == attempt) {
                return attempt;
            }
            attempt = next;
        }
    }

    @Test
    public void qualityDropsBeforeLongSide() {
        assertEquals(1, ImageCompressionPlanner.nextAttempt(0, 1_100_000));
        assertEquals(2, ImageCompressionPlanner.nextAttempt(1, 1_050_000));
        assertEquals(3, ImageCompressionPlanner.nextAttempt(2, 1_000_001));
        assertEquals(4, ImageCompressionPlanner.nextAttempt(3, 990_001));
        assertEquals(5, ImageCompressionPlanner.nextAttempt(4, 960_001));
        assertEquals(1600, ImageCompressionPlanner.longSide(3));
        assertEquals(1280, ImageCompressionPlanner.longSide(4));
        assertEquals(1024, ImageCompressionPlanner.longSide(5));
        assertEquals(50, ImageCompressionPlanner.quality(5));
    }

    @Test
    public void stopsAtFirstSizeUnderTarget() {
        int attempt = walkUntilStable(new int[] {
                1_200_000, 1_050_000, 920_000, 900_000, 880_000, 860_000
        });

        assertEquals(2, attempt);
        assertEquals(1600, ImageCompressionPlanner.longSide(attempt));
        assertEquals(60, ImageCompressionPlanner.quality(attempt));
    }

    @Test
    public void fallsBackToSmallestLongSideWhenQualityIsNotEnough() {
        int attempt = walkUntilStable(new int[] {
                1_500_000, 1_400_000, 1_300_000, 1_200_000, 1_100_000, 940_000
        });

        assertEquals(5, attempt);
        assertEquals(1024, ImageCompressionPlanner.longSide(attempt));
        assertEquals(50, ImageCompressionPlanner.quality(attempt));
    }

    @Test
    public void keepsLastAttemptWhenStillAboveTarget() {
        assertEquals(5, ImageCompressionPlanner.nextAttempt(5, 2_000_000));
        assertTrue(ImageCompressionPlanner.isUnderTarget(950_000));
        assertFalse(ImageCompressionPlanner.isUnderTarget(950_001));
    }

    @Test
    public void blocksOnlyAboveFourAndAHalfMiB() {
        assertFalse(ImageCompressionPlanner.isTooLarge(4_718_592));
        assertTrue(ImageCompressionPlanner.isTooLarge(4_718_593));
        assertTrue(ImageCompressionPlanner.isTooLarge(5 * 1024 * 1024));
    }
}
