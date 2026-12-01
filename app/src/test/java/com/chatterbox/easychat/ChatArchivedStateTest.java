package com.chatterbox.easychat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import androidx.fragment.app.Fragment;

@RunWith(RobolectricTestRunner.class)
@Config(application = MainNavigationTest.TestApp.class)
public class ChatArchivedStateTest {

    @Before
    public void skipPermissionPrompt() {
        RuntimeEnvironment.getApplication()
                .getSharedPreferences("easychat_prefs", Application.MODE_PRIVATE)
                .edit()
                .putBoolean("notification_permission_requested", true)
                .apply();
    }

    @Test
    public void archivedIsItsOwnToolbarStateAndHidesChatsChrome() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.runUiThreadTasks();
        ChatFragment fragment = chatFragment(activity);
        assertNotNull(fragment);
        View fragmentView = fragment.getView();
        assertNotNull(fragmentView);

        assertEquals(View.VISIBLE,
                fragmentView.findViewById(R.id.chat_header_content).getVisibility());
        assertEquals(View.VISIBLE, fragmentView.findViewById(R.id.search_fab).getVisibility());

        fragment.setArchivedView(true);
        ShadowLooper.runUiThreadTasks();

        assertEquals(activity.getString(R.string.archived), activity.toolbar.getTitle());
        assertNotNull(activity.toolbar.getNavigationIcon());
        assertNull(activity.toolbar.getMenu().findItem(R.id.action_search));
        assertNull(activity.toolbar.getMenu().findItem(R.id.action_new_group));
        assertEquals(View.GONE,
                fragmentView.findViewById(R.id.chat_header_content).getVisibility());
        assertEquals(View.GONE, fragmentView.findViewById(R.id.search_fab).getVisibility());

        activity.getOnBackPressedDispatcher().onBackPressed();
        ShadowLooper.runUiThreadTasks();

        assertFalse(fragment.isArchivedView());
        assertEquals(activity.getString(R.string.chats), activity.toolbar.getTitle());
        assertNull(activity.toolbar.getNavigationIcon());
        assertEquals(View.VISIBLE,
                fragmentView.findViewById(R.id.chat_header_content).getVisibility());
        assertEquals(View.VISIBLE, fragmentView.findViewById(R.id.search_fab).getVisibility());
        assertTrue(activity.toolbar.getMenu().findItem(R.id.action_search) != null);
    }

    private static ChatFragment chatFragment(MainActivity activity) {
        for (Fragment fragment : activity.getSupportFragmentManager().getFragments()) {
            if (fragment instanceof ChatFragment) {
                return (ChatFragment) fragment;
            }
        }
        return null;
    }
}
