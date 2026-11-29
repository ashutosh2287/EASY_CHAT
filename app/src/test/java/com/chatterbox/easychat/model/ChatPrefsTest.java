package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ChatPrefsTest {

    @Test
    public void fromParsesDefensiveNullsAndBooleanFlags() {
        Map<String, Object> data = new HashMap<>();
        data.put("pinned", true);
        data.put("archived", "not-a-boolean");
        data.put("mutedUntil", new Timestamp(new Date(4000L)));
        data.put("updatedAt", new Timestamp(new Date(1000L)));

        ChatPrefs prefs = ChatPrefs.from(data);
        assertTrue(prefs.isPinned());
        assertFalse(prefs.isArchived());
        assertTrue(prefs.isMuted(3000L));
        assertFalse(prefs.isMuted(5000L));
        assertEquals(1000L, prefs.updatedAtMillis());
    }

    @Test
    public void clampExpiryMapsLegacyForeverToAValidDate() {
        assertEquals(ChatPrefs.FOREVER_MILLIS, ChatPrefs.clampExpiry(Long.MAX_VALUE));
        assertEquals(2000L, ChatPrefs.clampExpiry(2000L));
        assertEquals(0L, ChatPrefs.clampExpiry(-5L));
    }

    @Test
    public void withArchivedKeepsOtherPreferences() {
        Map<String, Object> data = new HashMap<>();
        data.put("pinned", true);
        data.put("archived", true);
        data.put("mutedUntil", new Timestamp(new Date(5000L)));
        data.put("updatedAt", new Timestamp(new Date(1000L)));

        ChatPrefs updated = ChatPrefs.from(data).withArchived(false);
        assertTrue(updated.isPinned());
        assertFalse(updated.isArchived());
        assertEquals(5000L, updated.getMutedUntil().toDate().getTime());
    }
}
