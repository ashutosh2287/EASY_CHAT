package com.chatterbox.easychat.utils;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ReactionsTest {

    private static final String LIKE = "\uD83D\uDC4D";
    private static final String HEART = "\u2764\uFE0F";
    private static final String LAUGH = "\uD83D\uDE02";

    @Test
    public void parse_keepsOnlyBoundedValidEntries() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("alice", LIKE);
        raw.put("bob", "nope");
        raw.put("", HEART);
        raw.put("carol", 7);

        Map<String, String> parsed = Reactions.parse(raw);

        assertEquals(1, parsed.size());
        assertEquals(LIKE, parsed.get("alice"));
    }

    @Test
    public void parse_oversizedMapIsIgnored() {
        Map<String, Object> raw = new HashMap<>();
        for (int i = 0; i <= Reactions.MAX_REACTIONS; i++) {
            raw.put("user" + i, LIKE);
        }

        assertTrue(Reactions.parse(raw).isEmpty());
    }

    @Test
    public void summary_countsInStableEmojiOrder() {
        Map<String, String> reactions = new HashMap<>();
        reactions.put("alice", LAUGH);
        reactions.put("bob", LIKE);
        reactions.put("carol", LAUGH);

        assertEquals(LIKE + " 1  " + LAUGH + " 2", Reactions.summary(reactions));
        assertEquals("", Reactions.summary(null));
    }

    @Test
    public void toggle_sameEmojiRemovesOnlyThatUsersReaction() {
        Map<String, String> reactions = new HashMap<>();
        reactions.put("alice", LIKE);
        reactions.put("bob", HEART);

        Map<String, String> removed = Reactions.toggle(reactions, "alice", LIKE);
        assertFalse(removed.containsKey("alice"));
        assertEquals(HEART, removed.get("bob"));
        assertEquals(LIKE, reactions.get("alice"));

        Map<String, String> changed = Reactions.toggle(removed, "alice", LAUGH);
        assertEquals(LAUGH, changed.get("alice"));
        assertEquals(HEART, changed.get("bob"));
    }
}
