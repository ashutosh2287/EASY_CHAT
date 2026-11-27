package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class StatusItemTest {

    @Test
    public void expiryFor_isExactlyTwentyFourHours() {
        long created = 1_700_000_000_000L;
        assertEquals(created + 86_400_000L, StatusItem.expiryFor(created));
        assertEquals(24L * 60 * 60 * 1000, StatusItem.DURATION_MS);
    }

    @Test
    public void isValidText_rejectsBlankNullAndOverlong() {
        assertFalse(StatusItem.isValidText(null));
        assertFalse(StatusItem.isValidText(""));
        assertFalse(StatusItem.isValidText("   \n"));
        assertTrue(StatusItem.isValidText("hello"));
        assertTrue(StatusItem.isValidText(repeat('x', StatusItem.MAX_TEXT_LENGTH)));
        assertFalse(StatusItem.isValidText(repeat('x', StatusItem.MAX_TEXT_LENGTH + 1)));
    }

    @Test
    public void isValidBackground_acceptsOnlyKnownTokens() {
        assertTrue(StatusItem.isValidBackground(StatusItem.BACKGROUND_SURFACE));
        assertTrue(StatusItem.isValidBackground(StatusItem.BACKGROUND_PRIMARY_CONTAINER));
        assertTrue(StatusItem.isValidBackground(StatusItem.BACKGROUND_SECONDARY_CONTAINER));
        assertFalse(StatusItem.isValidBackground("#FFFFFF"));
        assertFalse(StatusItem.isValidBackground("primary_container"));
        assertFalse(StatusItem.isValidBackground(null));
    }

    @Test
    public void isExpired_usesExclusiveBoundaryAndHidesMissingTimestamps() {
        long now = 1_700_000_000_000L;
        StatusItem item = new StatusItem();
        item.setExpiresAt(new Timestamp(new Date(now)));
        assertTrue(item.isExpired(now));
        assertFalse(item.isExpired(now - 1));

        StatusItem missing = new StatusItem();
        assertTrue(missing.isExpired(now));
        assertEquals(Long.MIN_VALUE, missing.expiresAtMillis());
    }

    @Test
    public void fromMap_parsesFieldsAndCoercesLegacyTimestampTypes() {
        Map<String, Object> data = new HashMap<>();
        data.put("ownerId", "alice");
        data.put("kind", StatusItem.KIND_TEXT);
        data.put("text", "hello");
        data.put("backgroundToken", StatusItem.BACKGROUND_SURFACE);
        data.put("createdAt", 1_700_000_000_000L);
        data.put("expiresAt", new Date(1_700_086_400_000L));

        StatusItem item = StatusItem.from(data, "s1");
        assertEquals("s1", item.getStatusId());
        assertEquals("alice", item.getOwnerId());
        assertEquals(StatusItem.KIND_TEXT, item.getKind());
        assertEquals("hello", item.getText());
        assertEquals(StatusItem.BACKGROUND_SURFACE, item.getBackgroundToken());
        assertEquals(1_700_000_000_000L, item.createdAtMillis());
        assertEquals(1_700_086_400_000L, item.expiresAtMillis());
    }

    @Test
    public void fromMap_handlesNullAndWrongTypesWithoutThrowing() {
        StatusItem empty = StatusItem.from(null, "s1");
        assertEquals("s1", empty.getStatusId());
        assertNull(empty.getText());
        assertTrue(empty.isExpired(0));

        Map<String, Object> bad = new HashMap<>();
        bad.put("text", 42);
        bad.put("expiresAt", "not a timestamp");
        StatusItem item = StatusItem.from(bad, null);
        assertNull(item.getText());
        assertTrue(item.isExpired(0));
    }

    @Test
    public void sortNewestFirst_ordersByCreationAndToleratesNull() {
        StatusItem older = item("old", 1_000L);
        StatusItem newer = item("new", 3_000L);
        StatusItem middle = item("mid", 2_000L);
        List<StatusItem> items = new ArrayList<>(Arrays.asList(older, newer, middle));

        StatusItem.sortNewestFirst(items);
        assertEquals(Arrays.asList(newer, middle, older), items);

        StatusItem.sortNewestFirst(null);
    }

    private static StatusItem item(String text, long createdAtMillis) {
        StatusItem item = new StatusItem();
        item.setText(text);
        item.setCreatedAt(new Timestamp(new Date(createdAtMillis)));
        return item;
    }

    private static String repeat(char value, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, value);
        return new String(chars);
    }
}
