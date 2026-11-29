package com.chatterbox.easychat.utils;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class AvatarResolverTest {

    @Test
    public void avatarPathUsesPerUserJpg() {
        assertEquals("profilePics/alice.jpg", AvatarResolver.avatarPath("alice"));
    }

    @Test
    public void missingUidUsesAlwaysReadableDefault() {
        assertEquals(AvatarResolver.DEFAULT_AVATAR_PATH, AvatarResolver.avatarPath(null));
        assertEquals(AvatarResolver.DEFAULT_AVATAR_PATH, AvatarResolver.avatarPath(""));
    }
}
