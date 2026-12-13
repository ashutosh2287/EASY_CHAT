package com.chatterbox.easychat.utils;

import android.content.Context;
import android.provider.Settings;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class MotionTest {

    @Test
    public void enabled_whenAnimationsOn_returnsTrue() {
        Context context = RuntimeEnvironment.getApplication();
        Settings.Global.putFloat(
                context.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f);
        assertTrue(Motion.enabled(context));
    }

    @Test
    public void enabled_whenAnimationsOff_returnsFalse() {
        Context context = RuntimeEnvironment.getApplication();
        Settings.Global.putFloat(
                context.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE,
                0f);
        assertFalse(Motion.enabled(context));
    }

    @Test
    public void enabled_whenScaleInjected_zeroReturnsFalse() {
        Context context = RuntimeEnvironment.getApplication();
        assertFalse(Motion.enabled(context, 0f));
    }

    @Test
    public void enabled_whenScaleInjected_nonzeroReturnsTrue() {
        Context context = RuntimeEnvironment.getApplication();
        assertTrue(Motion.enabled(context, 1f));
    }
}
