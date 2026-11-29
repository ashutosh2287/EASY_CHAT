package com.chatterbox.easychat.utils;

import androidx.annotation.StringRes;

import com.chatterbox.easychat.R;

import java.util.Locale;

/** Maps delete-account callable failures to user-facing messages. */
public final class DeleteAccountErrors {

    private DeleteAccountErrors() {
    }

    @StringRes
    public static int forCode(String code) {
        String value = code == null ? "" : code.toLowerCase(Locale.ROOT);
        if (value.contains("permission-denied") || value.contains("unauthenticated")) {
            return R.string.delete_account_recent_login;
        }
        if (value.contains("unavailable") || value.contains("network")) {
            return R.string.delete_account_network;
        }
        return R.string.delete_account_failed;
    }
}
