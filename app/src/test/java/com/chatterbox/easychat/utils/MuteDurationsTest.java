package com.chatterbox.easychat.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MuteDurationsTest {

    @Test
    public void offHasNoExpiry() {
        assertEquals(0L, MuteDurations.expiryMillis(MuteDurations.OFF, 1000L));
    }

    @Test
    public void eightHoursIsComputedFromNow() {
        long expected = 1000L + 8L * 60L * 60L * 1000L;
        assertEquals(expected, MuteDurations.expiryMillis(MuteDurations.EIGHT_HOURS, 1000L));
    }

    @Test
    public void sevenDaysIsComputedFromNow() {
        long expected = 1000L + 7L * 24L * 60L * 60L * 1000L;
        assertEquals(expected, MuteDurations.expiryMillis(MuteDurations.SEVEN_DAYS, 1000L));
    }

    @Test
    public void alwaysUsesMaxLong() {
        assertEquals(Long.MAX_VALUE, MuteDurations.expiryMillis(MuteDurations.ALWAYS, 1000L));
    }

    @Test
    public void unknownOptionIsOff() {
        assertEquals(0L, MuteDurations.expiryMillis("unknown", 1000L));
    }
}
