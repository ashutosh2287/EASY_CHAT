package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.ChatMessageModel;
import com.google.firebase.Timestamp;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Date;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

@RunWith(RobolectricTestRunner.class)
public class FirebaseUtilTest {

    /*
     * NOTE: the formatted-output branch of timestampToString cannot be asserted here.
     * android.icu.text.DateFormat.format is not implemented by Robolectric and throws
     * "Method format in android.icu.text.DateFormat not mocked", which the production
     * catch block converts to "". Asserting "" would assert a harness artifact, not behavior.
     * Only the null-guard and no-throw contract are genuinely observable under this setup.
     */

    @Test
    public void timestampToString_nullTimestamp_returnsEmpty() {
        assertEquals("", FirebaseUtil.timestampToString(null));
    }

    @Test
    public void timestampToString_neverThrowsOrReturnsNull() {
        for (long millis : new long[]{0L, 1L, -1L, 1705329045000L, 253402300799000L}) {
            assertNotNull(FirebaseUtil.timestampToString(new Timestamp(new Date(millis))));
        }
    }

    @Test
    public void pendingServerTimestampOnModel_displaysEmptyRatherThanThrowing() {
        ChatMessageModel pending = new ChatMessageModel("hello", "alice", null);

        assertEquals("", FirebaseUtil.timestampToString(pending.getTimestamp()));
    }
}