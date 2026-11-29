package com.chatterbox.easychat.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class AvatarDisplayUtilsTest {

    @Test
    public void initialsUseFirstTwoWords() {
        assertEquals("A", AvatarDisplayUtils.initials("alice"));
        assertEquals("AL", AvatarDisplayUtils.initials("Ada Lovelace"));
        assertEquals("AL", AvatarDisplayUtils.initials("  ada   lovelace  "));
    }

    @Test
    public void initialsHandleEmojiAndDevanagari() {
        assertEquals("\uD83D\uDE00S", AvatarDisplayUtils.initials("\uD83D\uDE00 Smile"));
        assertEquals("\u0905\u0936", AvatarDisplayUtils.initials("\u0905\u0928\u0902\u0926 \u0936\u0930\u094D\u092E\u093E"));
    }

    @Test
    public void initialsAreEmptyForEmptyNames() {
        assertEquals("", AvatarDisplayUtils.initials(null));
        assertEquals("", AvatarDisplayUtils.initials(""));
        assertEquals("", AvatarDisplayUtils.initials("   \n\t "));
    }

    @Test
    public void toneIndexIsStableAndBounded() {
        assertEquals(0, AvatarDisplayUtils.toneIndex(null));
        assertEquals(0, AvatarDisplayUtils.toneIndex(""));
        assertEquals(0, AvatarDisplayUtils.toneIndex("alice"));
        assertEquals(5, AvatarDisplayUtils.toneIndex("bob"));
        assertEquals(3, AvatarDisplayUtils.toneIndex("group-1"));
        assertEquals(AvatarDisplayUtils.toneIndex("bob"), AvatarDisplayUtils.toneIndex("bob"));
        for (int i = 0; i < 200; i++) {
            int tone = AvatarDisplayUtils.toneIndex("user-" + i);
            assertEquals(true, tone >= 0 && tone < AvatarDisplayUtils.TONE_COUNT);
        }
    }
}
