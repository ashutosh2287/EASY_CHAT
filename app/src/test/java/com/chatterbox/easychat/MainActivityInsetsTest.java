package com.chatterbox.easychat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
@Config(application = MainNavigationTest.TestApp.class)
public class MainActivityInsetsTest {

    @Test
    public void gestureInsetsDoNotInsetMainContentHorizontally() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.runUiThreadTasks();

        View root = activity.findViewById(R.id.main_root);
        View pager = activity.findViewById(R.id.main_view_pager);
        View bottomBar = activity.findViewById(R.id.bottom_navigation);
        View toolbar = activity.findViewById(R.id.toolbar);

        int sideGesture = dp(activity, 30);
        int topInset = dp(activity, 24);
        int bottomInset = dp(activity, 16);
        WindowInsetsCompat fakeInsets = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(),
                        Insets.of(0, topInset, 0, bottomInset))
                .setInsets(WindowInsetsCompat.Type.systemGestures(),
                        Insets.of(sideGesture, 0, sideGesture, bottomInset))
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.NONE)
                .build();

        ViewCompat.dispatchApplyWindowInsets(root, fakeInsets);
        ShadowLooper.runUiThreadTasks();

        assertNoHorizontalInset(root);
        assertNoHorizontalInset(pager);
        assertNoHorizontalInset(bottomBar);
        assertEquals(topInset, toolbar.getPaddingTop());

        int navHeight = activity.getResources().getDimensionPixelSize(R.dimen.bottom_nav_height);
        assertEquals(navHeight + bottomInset, bottomBar.getLayoutParams().height);
        assertEquals(bottomInset, bottomBar.getPaddingBottom());

        // A second dispatch must not stack the inset onto the bar again.
        ViewCompat.dispatchApplyWindowInsets(root, fakeInsets);
        ShadowLooper.runUiThreadTasks();
        assertEquals(navHeight + bottomInset, bottomBar.getLayoutParams().height);
        assertEquals(bottomInset, bottomBar.getPaddingBottom());
        assertNoHorizontalInset(root);
        assertNoHorizontalInset(pager);
        assertNoHorizontalInset(bottomBar);
    }

    private static void assertNoHorizontalInset(View view) {
        assertEquals(0, view.getPaddingLeft());
        assertEquals(0, view.getPaddingRight());
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        assertTrue(lp instanceof ViewGroup.MarginLayoutParams);
        ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
        assertEquals(0, mlp.leftMargin);
        assertEquals(0, mlp.rightMargin);
    }

    private static int dp(MainActivity activity, float value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                activity.getResources().getDisplayMetrics());
    }
}
