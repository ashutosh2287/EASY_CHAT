package com.chatterbox.easychat.utils;

import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BlockedUsersTest {

    @Test
    public void hidesOnlyBlockedSenders() {
        Set<String> blocked = new HashSet<>();
        blocked.add("bob");
        assertTrue(BlockedUsers.hides("bob", blocked));
        assertFalse(BlockedUsers.hides("carol", blocked));
    }

    @Test
    public void missingDataNeverHides() {
        assertFalse(BlockedUsers.hides(null, Collections.singleton("bob")));
        assertFalse(BlockedUsers.hides("bob", null));
        assertFalse(BlockedUsers.hides("bob", Collections.emptySet()));
    }
}
