package com.chatterbox.easychat.utils;

import android.util.Log;

import com.google.firebase.firestore.FirebaseFirestoreException;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class GroupUnreadFallbackTest {

    @Before
    public void clearLogs() {
        ShadowLog.clear();
    }

    @Test
    public void failedPreconditionShowsNoBadgeAndLogsCodeAndMessage() {
        FirebaseFirestoreException error = new FirebaseFirestoreException(
                "index is still building", FirebaseFirestoreException.Code.FAILED_PRECONDITION);

        assertEquals(0L, GroupUnreadFallback.count(false, null, error, "ChatFragment"));

        boolean logged = false;
        for (ShadowLog.LogItem item : ShadowLog.getLogs()) {
            if (item.type == Log.ERROR && "ChatFragment".equals(item.tag)
                    && item.msg.contains("FAILED_PRECONDITION")
                    && item.msg.contains("index is still building")) {
                logged = true;
                break;
            }
        }
        assertTrue("missing index must be logged with code and message", logged);
    }

    @Test
    public void otherFailuresShowNoBadgeWithoutMissingIndexLog() {
        Exception error = new FirebaseFirestoreException(
                "offline", FirebaseFirestoreException.Code.UNAVAILABLE);

        assertEquals(0L, GroupUnreadFallback.count(false, null, error, "ChatFragment"));
        assertTrue(ShadowLog.getLogs().isEmpty());
    }

    @Test
    public void successfulCountIsCapped() {
        assertEquals(100L, GroupUnreadFallback.count(true, 250L, null, "ChatFragment"));
    }
}
