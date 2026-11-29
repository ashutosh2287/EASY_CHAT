package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.R;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class OtpErrorMessagesTest {

    @Test
    public void mapsSendFailuresWithoutRawSdkText() {
        assertEquals(R.string.otp_error_app_not_authorized,
                OtpErrorMessages.verification("auth/app-not-authorized: internal detail"));
        assertEquals(R.string.otp_error_operation_not_allowed,
                OtpErrorMessages.verification("auth/operation-not-allowed"));
        assertEquals(R.string.otp_error_too_many_requests,
                OtpErrorMessages.verification("auth/too-many-requests"));
        assertEquals(R.string.otp_error_too_many_attempts,
                OtpErrorMessages.verification("auth/too-many-attempts"));
        assertEquals(R.string.otp_error_quota,
                OtpErrorMessages.verification("auth/quota-exceeded"));
        assertEquals(R.string.otp_error_invalid_phone,
                OtpErrorMessages.verification("auth/invalid-phone-number"));
        assertEquals(R.string.otp_error_network,
                OtpErrorMessages.verification("auth/network-error"));
        assertEquals(R.string.otp_error_recaptcha,
                OtpErrorMessages.verification("auth/recaptcha-failed"));
        assertEquals(R.string.otp_error_failed,
                OtpErrorMessages.verification("some unexpected backend text"));
    }

    @Test
    public void mapsVerifyFailuresFromCodeOrMessage() {
        assertEquals(R.string.otp_error_invalid_code,
                OtpErrorMessages.signIn("auth/invalid-verification-code"));
        assertEquals(R.string.otp_error_expired_code,
                OtpErrorMessages.signIn("auth/code-expired"));
        assertEquals(R.string.otp_error_invalid_session,
                OtpErrorMessages.signIn("auth/session-expired"));
        assertEquals(R.string.otp_error_code_used,
                OtpErrorMessages.signIn("auth/credential-already-in-use"));
        assertEquals(R.string.otp_error_network,
                OtpErrorMessages.signIn("auth/unavailable"));
        assertEquals(R.string.otp_error_verification_failed,
                OtpErrorMessages.signIn("weird backend text"));
        assertEquals(R.string.otp_error_verification_failed,
                OtpErrorMessages.signIn(null));
    }
}
