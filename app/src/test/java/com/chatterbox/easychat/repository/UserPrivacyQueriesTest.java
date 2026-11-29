package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.model.UserModel;
import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UserPrivacyQueriesTest {

    @Test
    public void searchSpecIsDiscoverableOnlyAndBounded() {
        UserRepository.SearchQuerySpec spec = UserRepository.buildSearchSpec("  AyUsH ");

        assertTrue(spec.discoverableOnly);
        assertEquals(20, spec.limit);
        assertEquals("ayush", spec.lowerBound);
    }

    @Test
    public void avatarAllowedUidsAreDedupedBlanksDroppedAndCapped() {
        List<String> input = new ArrayList<>();
        input.add("alice");
        input.add("alice");
        input.add("");
        input.add(null);
        for (int i = 0; i < 205; i++) {
            input.add("uid" + i);
        }

        List<String> result = UserRepository.normalizeAvatarAllowedUids(input);

        assertEquals(UserRepository.MAX_AVATAR_ALLOWED_UIDS, result.size());
        assertEquals(Arrays.asList("alice", "uid0", "uid1"), result.subList(0, 3));
        assertFalse(result.contains(null));
        assertFalse(result.contains(""));
        assertTrue(UserRepository.normalizeAvatarAllowedUids(null).isEmpty());
    }

    @Test
    public void formatLastSeenTimestampOverloadMatchesLegacyModelRead() {
        Timestamp recent = new Timestamp(new Date(System.currentTimeMillis() - 60_000L));
        UserModel legacy = new UserModel();
        legacy.setLastSeenTimestamp(recent);

        assertEquals(UserRepository.formatLastSeen(recent),
                UserRepository.formatLastSeen(legacy));
    }
}
