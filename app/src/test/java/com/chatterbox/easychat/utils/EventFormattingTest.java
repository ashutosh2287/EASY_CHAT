package com.chatterbox.easychat.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** Pure JVM tests for date formatting, RSVP counts and reminder timing. */
public class EventFormattingTest {

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final Locale US = Locale.US;

    private static Date at(String iso) {
        return new Date(java.time.Instant.parse(iso).toEpochMilli());
    }

    @Test
    public void formatWhen_handlesNoEndSameDayAndCrossDay() {
        Date start = at("2026-11-29T10:00:00Z");
        assertEquals("Sun, 29 Nov · 10:00",
                EventFormatting.formatWhen(start, null, UTC, US));
        assertEquals("Sun, 29 Nov · 10:00–12:30",
                EventFormatting.formatWhen(start, at("2026-11-29T12:30:00Z"), UTC, US));
        assertEquals("Sun, 29 Nov · 22:00 → Mon, 30 Nov · 01:00",
                EventFormatting.formatWhen(at("2026-11-29T22:00:00Z"),
                        at("2026-11-30T01:00:00Z"), UTC, US));
        assertEquals("", EventFormatting.formatWhen(null, null, UTC, US));
    }

    @Test
    public void rsvpCounts_countsOnlyKnownStatuses() {
        Map<String, String> rsvp = new HashMap<>();
        rsvp.put("a", "going");
        rsvp.put("b", "going");
        rsvp.put("c", "maybe");
        rsvp.put("d", "no");
        rsvp.put("e", "unknown");
        assertArrayEquals(new int[] {2, 1, 1}, EventFormatting.rsvpCounts(rsvp));
        assertArrayEquals(new int[] {0, 0, 0}, EventFormatting.rsvpCounts(null));
    }
}
