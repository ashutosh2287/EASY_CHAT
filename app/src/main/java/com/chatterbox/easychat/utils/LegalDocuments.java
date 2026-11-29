package com.chatterbox.easychat.utils;

import androidx.annotation.StringRes;

import com.chatterbox.easychat.R;

/** Maps legal document ids to bundled assets and titles. */
public final class LegalDocuments {

    public static final String EXTRA_DOCUMENT = "document";
    public static final String PRIVACY = "privacy";
    public static final String TERMS = "terms";

    private LegalDocuments() {
    }

    public static String asset(String document) {
        return TERMS.equals(document) ? "terms_of_service.txt" : "privacy_policy.txt";
    }

    @StringRes
    public static int title(String document) {
        return TERMS.equals(document) ? R.string.terms_of_service : R.string.privacy_policy;
    }
}
