package com.chatterbox.easychat.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GroupPhotoPathsTest {

    @Test
    public void pathUsesDeterministicMemberScopedLocation() {
        String path = GroupPhotoPaths.path("g1");
        assertTrue(path.equals("groupPics/g1/photo.jpg"));
        assertTrue(GroupPhotoPaths.isPath(path));
    }

    @Test
    public void rejectsLegacyUrlsAndUnrelatedPaths() {
        assertTrue(GroupPhotoPaths.isDirectUrl("https://example.test/photo.jpg"));
        assertFalse(GroupPhotoPaths.isPath("https://example.test/photo.jpg"));
        assertFalse(GroupPhotoPaths.isPath("groupPics/g1/other.jpg"));
        assertFalse(GroupPhotoPaths.isPath("chatMedia/g1/photo.jpg"));
        assertFalse(GroupPhotoPaths.isDirectUrl(null));
    }
}
