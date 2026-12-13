package com.chatterbox.easychat;

import android.app.Application;
import android.content.pm.ApplicationInfo;
import android.os.StrictMode;
import android.util.Log;

import com.chatterbox.easychat.utils.AppLockGuard;
import com.google.firebase.FirebaseApp;

public class EasyChatApplication extends Application {

    private static final String TAG = "EasyChatApplication";

    @Override
    public void onCreate() {
        super.onCreate();
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
                    .detectAll()
                    .penaltyLog()
                    .build());
            StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                    .detectAll()
                    .penaltyLog()
                    .build());
        }
        initializeFirebase();
        AppLockGuard.install(this);
    }

    private void initializeFirebase() {
        FirebaseApp.initializeApp(this);
        try {
            // Variant-specific implementation: debug provider in debug builds,
            // Play Integrity in release builds.
            AppCheckInitializer.install();
        } catch (Exception e) {
            // Never block app startup if App Check is unavailable (e.g. emulators/tests).
            Log.w(TAG, "App Check initialization failed", e);
        }
    }
}
