package com.chatterbox.easychat.repository;

import com.google.android.gms.tasks.Task;
import com.google.firebase.functions.FirebaseFunctions;

/** Calls the Admin SDK account-deletion callable; no client-side data deletes. */
public class DeleteAccountRepository {

    private final FirebaseFunctions functions = FirebaseFunctions.getInstance();

    public Task<Void> delete() {
        return functions.getHttpsCallable("deleteAccount").call()
                .continueWith(task -> (Void) null);
    }
}
