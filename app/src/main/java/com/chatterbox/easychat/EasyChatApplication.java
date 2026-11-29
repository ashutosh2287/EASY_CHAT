package com.chatterbox.easychat;

import android.app.Application;
import android.util.Log;

import com.chatterbox.easychat.utils.AppLockGuard;
import com.google.firebase.FirebaseApp;

public class EasyChatApplication extends Application {

    private static final String TAG = "EasyChatApplication";

    @Override
    public void onCreate() {
        super.onCreate();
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
