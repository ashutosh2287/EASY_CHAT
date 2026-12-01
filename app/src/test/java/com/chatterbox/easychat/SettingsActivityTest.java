package com.chatterbox.easychat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;

import androidx.fragment.app.Fragment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import com.google.android.material.appbar.MaterialToolbar;

@RunWith(RobolectricTestRunner.class)
@Config(application = MainNavigationTest.TestApp.class)
public class SettingsActivityTest {

    @Test
    public void settingsActivityShowsOnlySettingsRows() {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        activity.getSupportFragmentManager().executePendingTransactions();
        ShadowLooper.runUiThreadTasks();

        View root = ((ViewGroup) activity.findViewById(R.id.settings_frame_layout)).getChildAt(0);
        assertNotNull(root);
        assertEquals(View.GONE, root.findViewById(R.id.profile_header).getVisibility());
        assertEquals(View.GONE, root.findViewById(R.id.settings_btn).getVisibility());
        assertEquals(View.GONE, root.findViewById(R.id.profile_edit_section).getVisibility());
        assertEquals(View.VISIBLE, root.findViewById(R.id.settings_content).getVisibility());
        assertEquals(activity.getString(R.string.settings),
                ((MaterialToolbar) activity.findViewById(R.id.toolbar)).getTitle());

        View swatches = root.findViewById(R.id.accent_swatches);
        assertTrue(swatches instanceof GridLayout);
        assertEquals(6, ((GridLayout) swatches).getChildCount());
    }

    @Test
    public void profileTabStaysCalmWithSettingsEntry() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.runUiThreadTasks();
        activity.bottomNavigationView.setSelectedItemId(R.id.menu_profile);
        ShadowLooper.runUiThreadTasks();

        View root = null;
        for (Fragment fragment : activity.getSupportFragmentManager().getFragments()) {
            if (fragment instanceof ProfileFragment && fragment.getView() != null) {
                root = fragment.getView();
                break;
            }
        }
        assertNotNull(root);
        assertEquals(View.VISIBLE, root.findViewById(R.id.profile_header).getVisibility());
        assertEquals(View.VISIBLE, root.findViewById(R.id.settings_btn).getVisibility());
        assertEquals(View.VISIBLE, root.findViewById(R.id.profile_edit_section).getVisibility());
        assertEquals(View.GONE, root.findViewById(R.id.settings_content).getVisibility());
    }
}
