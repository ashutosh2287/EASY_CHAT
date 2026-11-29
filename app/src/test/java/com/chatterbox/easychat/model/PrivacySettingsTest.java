package com.chatterbox.easychat.model;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class PrivacySettingsTest {

    @Test
    public void defaultsAreContactsAndReceiptsOn() {
        PrivacySettings settings = PrivacySettings.defaults();
        assertTrue(settings.isValid());
        assertTrue(settings.isReadReceipts());
        assertTrue(settings.isLinkPreviews());
        assertTrue(settings.isNotifyPreview());
        assertTrue(settings.isUsernameDiscoverable());
        assertFalse(settings.canSeeStatus("owner", "stranger", false, false));
    }

    @Test
    public void everyoneAllowsContactAndStrangerButNotBlocked() {
        PrivacySettings settings = PrivacySettings.defaults();
        settings.setLastSeen(PrivacySettings.EVERYONE);
        settings.setProfilePhoto(PrivacySettings.EVERYONE);
        assertTrue(settings.canSeeLastSeen("viewer", false, false));
        assertTrue(settings.canSeeProfilePhoto("viewer", false, false));
        assertFalse(settings.canSeeLastSeen("viewer", false, true));
    }

    @Test
    public void contactsRequiresSharedChatroom() {
        PrivacySettings settings = PrivacySettings.defaults();
        assertTrue(settings.canSeeLastSeen("viewer", true, false));
        assertFalse(settings.canSeeLastSeen("viewer", false, false));
        assertFalse(settings.canSeeLastSeen("viewer", true, true));
    }

    @Test
    public void nobodyHidesFromEveryone() {
        PrivacySettings settings = PrivacySettings.defaults();
        settings.setLastSeen(PrivacySettings.NOBODY);
        settings.setProfilePhoto(PrivacySettings.NOBODY);
        assertFalse(settings.canSeeLastSeen("viewer", true, false));
        assertFalse(settings.canSeeProfilePhoto("viewer", true, false));
    }

    @Test
    public void selectedAndExceptUseUidList() {
        PrivacySettings settings = PrivacySettings.defaults();
        settings.setStatus(PrivacySettings.SELECTED);
        settings.setStatusUids(Collections.singletonList("friend"));
        assertTrue(settings.canSeeStatus("owner", "friend", false, false));
        assertFalse(settings.canSeeStatus("owner", "other", true, false));
        assertTrue(settings.canSeeStatus("owner", "owner", false, false));

        settings.setStatus(PrivacySettings.EXCEPT);
        assertTrue(settings.canSeeStatus("owner", "other", false, false));
        assertFalse(settings.canSeeStatus("owner", "friend", true, false));
        assertFalse(settings.canSeeStatus("owner", "other", false, true));
    }

    @Test
    public void statusListIsBoundedAndUnique() {
        PrivacySettings settings = PrivacySettings.defaults();
        settings.setStatusUids(Arrays.asList("a", "a"));
        assertFalse(settings.isValid());

        settings.setStatusUids(Collections.nCopies(PrivacySettings.MAX_STATUS_UIDS + 1, "a"));
        assertFalse(settings.isValid());
    }

    @Test
    public void findByUsernameNobodyDisablesDiscovery() {
        PrivacySettings settings = PrivacySettings.defaults();
        assertTrue(settings.isUsernameDiscoverable());
        settings.setFindByUsername(PrivacySettings.NOBODY);
        assertFalse(settings.isUsernameDiscoverable());
    }
}
