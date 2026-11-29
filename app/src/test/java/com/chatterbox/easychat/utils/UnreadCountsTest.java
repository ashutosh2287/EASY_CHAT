package com.chatterbox.easychat.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UnreadCountsTest {

    @Test
    public void negativeCountsAreNeverRendered() {
        assertEquals(0L, UnreadCounts.nonNegative(-5L));
        assertEquals("", UnreadCounts.label(-1L));
        assertFalse(UnreadCounts.hasUnread(-3L));
    }

    @Test
    public void incrementStartsFromNonNegativeBase() {
        assertEquals(1L, UnreadCounts.increment(0L));
        assertEquals(6L, UnreadCounts.increment(5L));
        assertEquals(1L, UnreadCounts.increment(-4L));
    }

    @Test
    public void labelCapsAt99Plus() {
        assertEquals("1", UnreadCounts.label(1L));
        assertEquals("99", UnreadCounts.label(99L));
        assertEquals("99+", UnreadCounts.label(100L));
        assertEquals("99+", UnreadCounts.label(5000L));
    }

    @Test
    public void queryCapStopsAtHundred() {
        assertEquals(100L, UnreadCounts.cap(250L));
        assertTrue(UnreadCounts.hasUnread(100L));
    }
}
