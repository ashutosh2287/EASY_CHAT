package com.chatterbox.easychat.utils;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.util.TypedValue;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import com.chatterbox.easychat.LockActivity;
import com.chatterbox.easychat.repository.AuthRepository;

import java.util.ArrayList;
import java.util.List;

/** Tracks real backgrounding (not rotation or system pickers) and gates the app. */
public final class AppLockGuard implements Application.ActivityLifecycleCallbacks {

    private static final String COVER_TAG = "easychat_app_lock_cover";
    private static final long BACKGROUND_GRACE_MS = 150L;
    private static final String OWN_PACKAGE = "com.chatterbox.easychat.";

    private static AppLockGuard instance;

    private final Application app;
    private final AuthRepository authRepository = new AuthRepository();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Activity> ownActivities = new ArrayList<>();

    private int externalStarted;
    private Runnable backgroundCheck;
    private Activity backgroundCandidate;
    private boolean lockActive;

    private AppLockGuard(Application app) {
        this.app = app;
    }

    public static void install(Application application) {
        instance = new AppLockGuard(application);
        application.registerActivityLifecycleCallbacks(instance);
    }

    /** Called after biometric/credential success. */
    public static void onUnlocked() {
        if (instance != null) {
            instance.unlock();
        }
    }

    /** Called when the signed-in user is removed while the lock screen is up. */
    public static void onLoggedOut() {
        if (instance != null) {
            instance.unlock();
        }
    }

    private static boolean isOwn(Activity activity) {
        return activity.getClass().getName().startsWith(OWN_PACKAGE);
    }

    @Override
    public void onActivityStarted(Activity activity) {
        if (isOwn(activity)) {
            ownActivities.add(activity);
            cancelBackgroundCheck();
        } else {
            externalStarted++;
        }
    }

    @Override
    public void onActivityStopped(Activity activity) {
        if (isOwn(activity)) {
            ownActivities.remove(activity);
            // Rotation recreates the same task; it must never count as backgrounding.
            if (!activity.isChangingConfigurations()) {
                backgroundCandidate = activity;
                scheduleBackgroundCheck();
            }
        } else {
            externalStarted = Math.max(0, externalStarted - 1);
            if (externalStarted == 0) {
                scheduleBackgroundCheck();
            }
        }
    }

    @Override
    public void onActivityResumed(Activity activity) {
        if (!isOwn(activity) || activity instanceof LockActivity || externalStarted > 0) {
            return;
        }
        cancelBackgroundCheck();
        long backgroundMs = AppLockState.lastBackgroundMs(app);
        boolean shouldLock = AppLockTiming.shouldLock(AppLockState.isEnabled(app), backgroundMs,
                System.currentTimeMillis(), AppLockState.delayMs(app));
        AppLockState.clearBackground(app);
        if (shouldLock && authRepository.isLoggedIn()) {
            // Keep the cover in place until unlock succeeds, including on return trips.
            if (!lockActive) {
                lockActive = true;
                Intent intent = new Intent(app, LockActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                app.startActivity(intent);
            }
            return;
        }
        clearCovers();
    }

    private void scheduleBackgroundCheck() {
        cancelBackgroundCheck();
        backgroundCheck = () -> {
            backgroundCheck = null;
            if (!ownActivities.isEmpty() || externalStarted > 0) {
                return;
            }
            if (!AppLockState.isEnabled(app)) {
                return;
            }
            AppLockState.markBackground(app);
            if (backgroundCandidate != null) {
                cover(backgroundCandidate);
            }
        };
        handler.postDelayed(backgroundCheck, BACKGROUND_GRACE_MS);
    }

    private void cancelBackgroundCheck() {
        if (backgroundCheck != null) {
            handler.removeCallbacks(backgroundCheck);
            backgroundCheck = null;
        }
    }

    private void cover(Activity activity) {
        if (AppLockState.isScreenPrivacy(app)) {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            return;
        }
        // No FLAG_SECURE: an opaque view keeps chat out of the recent-apps card.
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        if (decor.findViewWithTag(COVER_TAG) != null) {
            return;
        }
        View cover = new View(activity);
        cover.setTag(COVER_TAG);
        TypedValue value = new TypedValue();
        if (activity.getTheme().resolveAttribute(android.R.attr.colorBackground, value, true)) {
            cover.setBackgroundColor(value.data);
        }
        decor.addView(cover, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void clearCovers() {
        for (Activity activity : new ArrayList<>(ownActivities)) {
            clearCover(activity);
        }
        if (backgroundCandidate != null) {
            clearCover(backgroundCandidate);
        }
    }

    private void clearCover(Activity activity) {
        activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        View cover = decor.findViewWithTag(COVER_TAG);
        if (cover != null && cover.getParent() instanceof ViewGroup) {
            ((ViewGroup) cover.getParent()).removeView(cover);
        }
    }

    private void unlock() {
        lockActive = false;
        AppLockState.clearBackground(app);
        clearCovers();
    }

    @Override
    public void onActivityCreated(Activity activity, android.os.Bundle savedInstanceState) {
    }

    @Override
    public void onActivityPaused(Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(Activity activity, android.os.Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
        ownActivities.remove(activity);
        if (activity == backgroundCandidate) {
            backgroundCandidate = null;
        }
    }
}
