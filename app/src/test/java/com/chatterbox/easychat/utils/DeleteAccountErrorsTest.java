package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.R;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DeleteAccountErrorsTest {

    @Test
    public void recentLoginWindowUsesPureClock() {
        assertTrue(RecentLogin.isRecent(1000L, 1000L + 60_000L, 300_000L));
        assertFalse(RecentLogin.isRecent(1000L, 1000L + 300_001L, 300_000L));
        assertFalse(RecentLogin.isRecent(0L, 1000L, 300_000L));
    }

    @Test
    public void mapsCallableCodes() {
        assertEquals(R.string.delete_account_recent_login,
                DeleteAccountErrors.forCode("permission-denied"));
        assertEquals(R.string.delete_account_network,
                DeleteAccountErrors.forCode("unavailable"));
        assertEquals(R.string.delete_account_failed,
                DeleteAccountErrors.forCode("internal"));
        assertEquals(R.string.delete_account_failed,
                DeleteAccountErrors.forCode(null));
    }
}
