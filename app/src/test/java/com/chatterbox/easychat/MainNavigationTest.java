package com.chatterbox.easychat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLooper;

import androidx.viewpager2.widget.ViewPager2;

import com.google.firebase.FirebaseApp;

@RunWith(RobolectricTestRunner.class)
@Config(application = MainNavigationTest.TestApp.class)
public class MainNavigationTest {

    public static class TestApp extends Application {
        @Override
        public void onCreate() {
            super.onCreate();
            FirebaseApp.initializeApp(this);
        }
    }

    @Before
    public void skipPermissionPrompt() {
        RuntimeEnvironment.getApplication()
                .getSharedPreferences("easychat_prefs", Application.MODE_PRIVATE)
                .edit()
                .putBoolean("notification_permission_requested", true)
                .apply();
    }

    @Test
    public void selectingBottomNavItemUpdatesPagerAndToolbar() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.runUiThreadTasks();
        assertEquals(activity.getString(R.string.chats), activity.toolbar.getTitle());

        activity.bottomNavigationView.setSelectedItemId(R.id.menu_profile);
        ShadowLooper.runUiThreadTasks();

        assertEquals(1, activity.viewPager.getCurrentItem());
        assertEquals(activity.getString(R.string.profile), activity.toolbar.getTitle());
        assertNull(activity.toolbar.getMenu().findItem(R.id.action_search));
        assertNull(activity.toolbar.getMenu().findItem(R.id.action_new_group));
        assertEquals(R.id.menu_profile, MainActivity.navItemForPage(activity.viewPager.getCurrentItem()));
    }

    @Test
    public void swipingToProfileUpdatesSelectedNavItemAndMenu() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.runUiThreadTasks();
        assertNotNull(activity.toolbar.getMenu().findItem(R.id.action_search));

        activity.viewPager.setCurrentItem(1, false);
        ShadowLooper.runUiThreadTasks();

        assertTrue(activity.bottomNavigationView.getMenu().findItem(R.id.menu_profile).isChecked());
        assertEquals(activity.getString(R.string.profile), activity.toolbar.getTitle());
        assertNull(activity.toolbar.getMenu().findItem(R.id.action_search));
    }

    @Test
    public void backGoesFromProfileToChatsThenFinishes() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.runUiThreadTasks();

        activity.bottomNavigationView.setSelectedItemId(R.id.menu_profile);
        ShadowLooper.runUiThreadTasks();
        assertEquals(1, activity.viewPager.getCurrentItem());

        activity.getOnBackPressedDispatcher().onBackPressed();
        ShadowLooper.runUiThreadTasks();
        assertEquals(0, activity.viewPager.getCurrentItem());
        assertFalse(activity.isFinishing());

        activity.getOnBackPressedDispatcher().onBackPressed();
        ShadowLooper.runUiThreadTasks();
        assertTrue(activity.isFinishing());
    }
}
