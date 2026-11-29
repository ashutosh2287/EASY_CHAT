package com.chatterbox.easychat.utils;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ForwardTargetsTest {

    @Test
    public void acceptsUpToFiveTargetsInOrder() {
        ForwardTargets targets = new ForwardTargets();
        for (int i = 1; i <= ForwardTargets.MAX_TARGETS; i++) {
            assertTrue(targets.add("u" + i));
        }
        assertEquals(Arrays.asList("u1", "u2", "u3", "u4", "u5"), targets.ids());
    }

    @Test
    public void rejectsSixthTarget() {
        ForwardTargets targets = new ForwardTargets();
        for (int i = 0; i < ForwardTargets.MAX_TARGETS; i++) {
            targets.add("u" + i);
        }
        assertFalse(targets.add("u5"));
        assertEquals(ForwardTargets.MAX_TARGETS, targets.size());
    }

    @Test
    public void removalFreesSlot() {
        ForwardTargets targets = new ForwardTargets();
        for (int i = 0; i < ForwardTargets.MAX_TARGETS; i++) {
            targets.add("u" + i);
        }
        targets.remove("u2");
        assertTrue(targets.add("u5"));
        assertEquals(Arrays.asList("u0", "u1", "u3", "u4", "u5"), targets.ids());
    }
}
