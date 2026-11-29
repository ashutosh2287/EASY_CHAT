package com.chatterbox.easychat.utils;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AppLockTimingTest {

    private static final long BACKGROUND = 1_000_000L;

    @Test
    public void disabledNeverLocks() {
        assertFalse(AppLockTiming.shouldLock(false, BACKGROUND, BACKGROUND + 600_000L, 0L));
    }

    @Test
    public void missingBackgroundTimestampNeverLocks() {
        assertFalse(AppLockTiming.shouldLock(true, 0L, BACKGROUND + 600_000L, 0L));
    }

    @Test
    public void immediateLocksAsSoonAsTheAppWasBackgrounded() {
        assertTrue(AppLockTiming.shouldLock(true, BACKGROUND, BACKGROUND, 0L));
        assertTrue(AppLockTiming.shouldLock(true, BACKGROUND, BACKGROUND + 1L, 0L));
    }

    @Test
    public void oneMinuteWaitsForTheFullDelay() {
        assertFalse(AppLockTiming.shouldLock(true, BACKGROUND, BACKGROUND + 59_999L, 60_000L));
        assertTrue(AppLockTiming.shouldLock(true, BACKGROUND, BACKGROUND + 60_000L, 60_000L));
        assertTrue(AppLockTiming.shouldLock(true, BACKGROUND, BACKGROUND + 61_000L, 60_000L));
    }

    @Test
    public void fiveMinutesWaitsForTheFullDelay() {
        assertFalse(AppLockTiming.shouldLock(true, BACKGROUND, BACKGROUND + 299_999L, 300_000L));
        assertTrue(AppLockTiming.shouldLock(true, BACKGROUND, BACKGROUND + 300_000L, 300_000L));
    }

    @Test
    public void clockMovingBackwardsNeverLocks() {
        assertFalse(AppLockTiming.shouldLock(true, BACKGROUND, BACKGROUND - 1L, 0L));
    }

    @Test
    public void negativeDelayIsTreatedAsImmediate() {
        assertTrue(AppLockTiming.shouldLock(true, BACKGROUND, BACKGROUND, -1L));
    }
}
