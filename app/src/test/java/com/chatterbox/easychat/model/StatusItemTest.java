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

    @Test
    public void isValidImagePath_andThumbPath_matchOwnerAndStatusId() {
        assertTrue(StatusItem.isValidImagePath("statusMedia/alice/s1.jpg", "alice", "s1"));
        assertFalse(StatusItem.isValidImagePath("statusMedia/bob/s1.jpg", "alice", "s1"));
        assertFalse(StatusItem.isValidImagePath("statusMedia/alice/s1.png", "alice", "s1"));
        assertFalse(StatusItem.isValidImagePath("chatMedia/alice/s1.jpg", "alice", "s1"));
        assertFalse(StatusItem.isValidImagePath(null, "alice", "s1"));

        assertTrue(StatusItem.isValidThumbPath("statusMedia/alice/s1_thumb.jpg", "alice", "s1"));
        assertFalse(StatusItem.isValidThumbPath("statusMedia/alice/s1.jpg", "alice", "s1"));
        assertFalse(StatusItem.isValidThumbPath("statusMedia/bob/s1_thumb.jpg", "alice", "s1"));
        assertFalse(StatusItem.isValidThumbPath(null, "alice", "s1"));
    }

    @Test
    public void isValidDimensions_acceptsOneToSixteenHundred() {
        assertTrue(StatusItem.isValidDimensions(1, 1));
        assertTrue(StatusItem.isValidDimensions(1600, 1600));
        assertTrue(StatusItem.isValidDimensions(800, 600));
        assertFalse(StatusItem.isValidDimensions(0, 100));
        assertFalse(StatusItem.isValidDimensions(100, 0));
        assertFalse(StatusItem.isValidDimensions(1601, 100));
        assertFalse(StatusItem.isValidDimensions(100, 1601));
        assertFalse(StatusItem.isValidDimensions(null, 100));
        assertFalse(StatusItem.isValidDimensions(100, null));
        assertFalse(StatusItem.isValidDimensions(null, null));
    }

    @Test
    public void isValidCaption_acceptsUpToTwoHundredChars() {
        assertTrue(StatusItem.isValidCaption(null));
        assertTrue(StatusItem.isValidCaption(""));
        assertTrue(StatusItem.isValidCaption("a caption"));
        assertTrue(StatusItem.isValidCaption(repeat('c', StatusItem.MAX_CAPTION_LENGTH)));
        assertFalse(StatusItem.isValidCaption(repeat('c', StatusItem.MAX_CAPTION_LENGTH + 1)));
    }

    @Test
    public void isValidImageStatus_validatesAllFields() {
        assertTrue(StatusItem.isValidImageStatus(
                "statusMedia/alice/s1.jpg", "statusMedia/alice/s1_thumb.jpg",
                800, 600, "caption", "alice", "s1"));
        assertFalse(StatusItem.isValidImageStatus(
                "statusMedia/bob/s1.jpg", "statusMedia/alice/s1_thumb.jpg",
                800, 600, "caption", "alice", "s1"));
        assertFalse(StatusItem.isValidImageStatus(
                "statusMedia/alice/s1.jpg", "statusMedia/bob/s1_thumb.jpg",
                800, 600, "caption", "alice", "s1"));
        assertFalse(StatusItem.isValidImageStatus(
                "statusMedia/alice/s1.jpg", "statusMedia/alice/s1_thumb.jpg",
                0, 600, "caption", "alice", "s1"));
        assertFalse(StatusItem.isValidImageStatus(
                "statusMedia/alice/s1.jpg", "statusMedia/alice/s1_thumb.jpg",
                800, 1601, "caption", "alice", "s1"));
        assertFalse(StatusItem.isValidImageStatus(
                "statusMedia/alice/s1.jpg", "statusMedia/alice/s1_thumb.jpg",
                800, 600, repeat('c', 201), "alice", "s1"));
    }

    @Test
    public void fromMap_parsesImageFields() {
        Map<String, Object> data = new HashMap<>();
        data.put("ownerId", "alice");
        data.put("kind", StatusItem.KIND_IMAGE);
        data.put("imagePath", "statusMedia/alice/s1.jpg");
        data.put("thumbPath", "statusMedia/alice/s1_thumb.jpg");
        data.put("width", 800);
        data.put("height", 600);
        data.put("caption", "a caption");
        data.put("createdAt", 1_700_000_000_000L);
        data.put("expiresAt", new Date(1_700_086_400_000L));

        StatusItem item = StatusItem.from(data, "s1");
        assertEquals("s1", item.getStatusId());
        assertEquals("alice", item.getOwnerId());
        assertEquals(StatusItem.KIND_IMAGE, item.getKind());
        assertTrue(item.isImage());
        assertEquals("statusMedia/alice/s1.jpg", item.getImagePath());
        assertEquals("statusMedia/alice/s1_thumb.jpg", item.getThumbPath());
        assertEquals(Integer.valueOf(800), item.getWidth());
        assertEquals(Integer.valueOf(600), item.getHeight());
        assertEquals("a caption", item.getCaption());
        assertEquals(1_700_000_000_000L, item.createdAtMillis());
        assertEquals(1_700_086_400_000L, item.expiresAtMillis());
    }

    @Test
    public void fromMap_missingKindDefaultsToText() {
        Map<String, Object> data = new HashMap<>();
        data.put("ownerId", "alice");
        data.put("text", "hello");
        data.put("createdAt", 1_700_000_000_000L);
        data.put("expiresAt", new Date(1_700_086_400_000L));

        StatusItem item = StatusItem.from(data, "s1");
        assertNull(item.getKind());
        assertFalse(item.isImage());
    }

    @Test
    public void fromMap_imageMissingOptionalFieldsStaysNull() {
        Map<String, Object> data = new HashMap<>();
        data.put("ownerId", "alice");
        data.put("kind", StatusItem.KIND_IMAGE);
        data.put("imagePath", "statusMedia/alice/s1.jpg");
        data.put("thumbPath", "statusMedia/alice/s1_thumb.jpg");
        data.put("width", 800);
        data.put("height", 600);
        data.put("createdAt", 1_700_000_000_000L);
        data.put("expiresAt", new Date(1_700_086_400_000L));

        StatusItem item = StatusItem.from(data, "s1");
        assertNull(item.getCaption());
        assertTrue(StatusItem.isValidImageStatus(
                item.getImagePath(), item.getThumbPath(),
                item.getWidth(), item.getHeight(), item.getCaption(),
                item.getOwnerId(), item.getStatusId()));
    }

    @Test
    public void isValidTextStatus_andBackground() {
        assertTrue(StatusItem.isValidTextStatus("hello", StatusItem.BACKGROUND_SURFACE));
        assertTrue(StatusItem.isValidTextStatus("hello", null));
        assertFalse(StatusItem.isValidTextStatus("", "surface"));
        assertFalse(StatusItem.isValidTextStatus("hello", "#FFFFFF"));
    }
}
