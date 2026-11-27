package com.chatterbox.easychat;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

/** Debug-variant App Check provider (uses the debug token from logcat). */
final class AppCheckInitializer {

    private AppCheckInitializer() {
    }

    static void install() {
        FirebaseAppCheck.getInstance()
                .installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance());
    }
}
