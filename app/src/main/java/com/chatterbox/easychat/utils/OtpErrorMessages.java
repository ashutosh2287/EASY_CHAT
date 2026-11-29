package com.chatterbox.easychat.utils;

import androidx.annotation.StringRes;

import com.chatterbox.easychat.R;

import java.util.Locale;

/** Maps Firebase phone-auth failures to user-facing messages; never shows raw SDK text. */
public final class OtpErrorMessages {

    private OtpErrorMessages() {
    }

    @StringRes
    public static int verification(String details) {
        String s = normalize(details);
        if (contains(s, "17028", "app-not-authorized")) {
            return R.string.otp_error_app_not_authorized;
        }
        if (contains(s, "17006", "operation-not-allowed")) {
            return R.string.otp_error_operation_not_allowed;
        }
        if (contains(s, "too-many-requests", "too_many_requests")) {
            return R.string.otp_error_too_many_requests;
        }
        if (contains(s, "too-many-attempts", "too_many_attempts")) {
            return R.string.otp_error_too_many_attempts;
        }
        if (contains(s, "quota-exceeded", "quota_exceeded")) {
            return R.string.otp_error_quota;
        }
        if (contains(s, "invalid-phone-number", "invalid_phone_number")) {
            return R.string.otp_error_invalid_phone;
        }
        if (contains(s, "network-error", "network_error", "unavailable", "offline")) {
            return R.string.otp_error_network;
        }
        if (contains(s, "captcha", "recaptcha")) {
            return R.string.otp_error_recaptcha;
        }
        return R.string.otp_error_failed;
    }

    @StringRes
    public static int signIn(String details) {
        String s = normalize(details);
        if (contains(s, "invalid-verification-code", "invalid-verification-credentials",
                "invalid-credentials")) {
            return R.string.otp_error_invalid_code;
        }
        if (contains(s, "code-expired")) {
            return R.string.otp_error_expired_code;
        }
        if (contains(s, "session-expired", "invalid-verification-id")) {
            return R.string.otp_error_invalid_session;
        }
        if (contains(s, "credential-already-in-use")) {
            return R.string.otp_error_code_used;
        }
        if (contains(s, "too-many-requests", "too_many_requests")) {
            return R.string.otp_error_too_many_requests;
        }
        if (contains(s, "network-error", "network_error", "unavailable", "offline")) {
            return R.string.otp_error_network;
        }
        return R.string.otp_error_verification_failed;
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static boolean contains(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
