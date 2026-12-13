package com.chatterbox.easychat.utils;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

@RunWith(RobolectricTestRunner.class)
public class DraftPrefsTest {

    @Test
    public void saveAndGetDraft() {
        Context context = RuntimeEnvironment.getApplication();
        String chatroomId = "chatrooms/alice_bob";
        String draft = "Hello world";

        DraftPrefs.saveDraft(context, chatroomId, draft);
        String retrieved = DraftPrefs.getDraft(context, chatroomId);

        assertEquals(draft, retrieved);
    }

    @Test
    public void getDraft_whenNone_returnsNull() {
        Context context = RuntimeEnvironment.getApplication();
        String chatroomId = "chatrooms/nonexistent";

        String retrieved = DraftPrefs.getDraft(context, chatroomId);

        assertNull(retrieved);
    }

    @Test
    public void clearDraft_removesDraft() {
        Context context = RuntimeEnvironment.getApplication();
        String chatroomId = "chatrooms/alice_bob";

        DraftPrefs.saveDraft(context, chatroomId, "Hello");
        DraftPrefs.clearDraft(context, chatroomId);
        String retrieved = DraftPrefs.getDraft(context, chatroomId);

        assertNull(retrieved);
    }

    @Test
    public void saveDraft_truncatesTo5000Chars() {
        Context context = RuntimeEnvironment.getApplication();
        String chatroomId = "chatrooms/alice_bob";
        String longText = "x".repeat(6000);

        DraftPrefs.saveDraft(context, chatroomId, longText);
        String retrieved = DraftPrefs.getDraft(context, chatroomId);

        assertEquals(5000, retrieved.length());
    }

    @Test
    public void saveDraft_nullClearsDraft() {
        Context context = RuntimeEnvironment.getApplication();
        String chatroomId = "chatrooms/alice_bob";

        DraftPrefs.saveDraft(context, chatroomId, "Hello");
        DraftPrefs.saveDraft(context, chatroomId, null);
        String retrieved = DraftPrefs.getDraft(context, chatroomId);

        assertNull(retrieved);
    }

    @Test
    public void saveDraft_emptyStringClearsDraft() {
        Context context = RuntimeEnvironment.getApplication();
        String chatroomId = "chatrooms/alice_bob";

        DraftPrefs.saveDraft(context, chatroomId, "Hello");
        DraftPrefs.saveDraft(context, chatroomId, "");
        String retrieved = DraftPrefs.getDraft(context, chatroomId);

        assertNull(retrieved);
    }

    @Test
    public void pruneExpired_removesOldDrafts() {
        Context context = RuntimeEnvironment.getApplication();
        String chatroomId = "chatrooms/alice_bob";
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(DraftPrefs.getPrefsName(), Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(DraftPrefs.getKeyPrefix() + chatroomId, "old draft");
        editor.putLong(DraftPrefs.getKeyPrefix() + chatroomId + "_at", System.currentTimeMillis() - 31L * 24 * 60 * 60 * 1000);
        editor.apply();

        DraftPrefs.pruneExpired(context);
        String retrieved = DraftPrefs.getDraft(context, chatroomId);

        assertNull(retrieved);
    }

    @Test
    public void pruneExpired_keepsRecentDrafts() {
        Context context = RuntimeEnvironment.getApplication();
        String chatroomId = "chatrooms/alice_bob";
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(DraftPrefs.getPrefsName(), Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(DraftPrefs.getKeyPrefix() + chatroomId, "recent draft");
        editor.putLong(DraftPrefs.getKeyPrefix() + chatroomId + "_at", System.currentTimeMillis() - 15L * 24 * 60 * 60 * 1000);
        editor.apply();

        DraftPrefs.pruneExpired(context);
        String retrieved = DraftPrefs.getDraft(context, chatroomId);

        assertEquals("recent draft", retrieved);
    }
}