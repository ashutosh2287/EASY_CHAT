package com.chatterbox.easychat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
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
public class LoginInsetsTest {

    @Test
    public void loginScreensKeepStepIndicatorBelowStatusBarAnd24dpSideMargins() {
        assertAuthInsets(LoginPhoneNumberActivity.class, "phone");
        assertAuthInsets(LoginOtpActivity.class, "otp");
        assertAuthInsets(LoginUsernameActivity.class, "username");
    }

    private <T extends Activity> void assertAuthInsets(Class<T> activityClass, String label) {
        Activity activity = Robolectric.buildActivity(activityClass).setup().get();
        ShadowLooper.runUiThreadTasks();

        View content = activity.findViewById(R.id.auth_content);
        assertNotNull(label + " auth content", content);

        int sideGesture = dp(activity, 30);
        int topInset = dp(activity, 24);
        int bottomInset = dp(activity, 16);
        WindowInsetsCompat insets = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(),
                        Insets.of(0, topInset, 0, bottomInset))
                .setInsets(WindowInsetsCompat.Type.systemGestures(),
                        Insets.of(sideGesture, 0, sideGesture, bottomInset))
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.NONE)
                .build();

        ViewCompat.dispatchApplyWindowInsets(content, insets);
        ShadowLooper.runUiThreadTasks();

        int sideMargin = dp(activity, 24);
        assertEquals(label + " start margin", sideMargin, content.getPaddingStart());
        assertEquals(label + " end margin", sideMargin, content.getPaddingEnd());
        assertEquals(label + " top inset", topInset, content.getPaddingTop());
        assertEquals(label + " gesture bottom inset", bottomInset, content.getPaddingBottom());

        int width = activity.getResources().getDisplayMetrics().widthPixels;
        int height = activity.getResources().getDisplayMetrics().heightPixels;
        content.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, width, height);

        View step = activity.findViewById(R.id.step_1);
        assertNotNull(label + " step indicator", step);
        int stepTop = ((ViewGroup) content).getChildAt(0).getTop() + step.getTop();
        assertTrue(label + " step indicator is below the status bar", stepTop >= topInset);
    }

    private static int dp(Activity activity, float value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                activity.getResources().getDisplayMetrics());
    }
}
