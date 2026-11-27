package com.chatterbox.easychat;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

/** Release-variant App Check provider (Play Integrity). */
final class AppCheckInitializer {

    private AppCheckInitializer() {
    }

    static void install() {
        FirebaseAppCheck.getInstance()
                .installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance());
    }
}
