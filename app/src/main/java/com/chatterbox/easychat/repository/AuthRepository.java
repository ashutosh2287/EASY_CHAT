package com.chatterbox.easychat.repository;

import android.util.Log;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseException;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;

import com.chatterbox.easychat.utils.RecentLogin;

public class AuthRepository {

    private static final String TAG = "AuthRepository";
    private final FirebaseAuth mAuth;

    public AuthRepository() {
        mAuth = FirebaseAuth.getInstance();
    }

    public String currentUserId() {
        var user = mAuth.getCurrentUser();
        if (user != null) {
            return user.getUid();
        } else {
            Log.e(TAG, "User not authenticated");
            return null;
        }
    }

    public boolean isLoggedIn() {
        return currentUserId() != null;
    }

    public boolean hasRecentLogin() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null || user.getMetadata() == null) {
            return false;
        }
        return RecentLogin.isRecent(user.getMetadata().getLastSignInTimestamp(),
                System.currentTimeMillis(), 5 * 60 * 1000L);
    }

    public void logout() {
        BlockedUsersRepository.clearOnLogout();
        mAuth.signOut();
    }

    public void signInWithCredential(PhoneAuthCredential credential, OnCompleteListener<AuthResult> callback) {
        mAuth.signInWithCredential(credential).addOnCompleteListener(callback);
    }

    public void startPhoneVerification(String phoneNumber, long timeoutSeconds, PhoneAuthProvider.OnVerificationStateChangedCallbacks callbacks) {
        PhoneAuthOptions options = PhoneAuthOptions.newBuilder(mAuth)
                .setPhoneNumber(phoneNumber)
                .setTimeout(timeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)
                .setCallbacks(callbacks)
                .build();
        PhoneAuthProvider.verifyPhoneNumber(options);
    }

    public void startPhoneVerification(String phoneNumber, long timeoutSeconds,
                                       PhoneAuthProvider.ForceResendingToken resendingToken,
                                       PhoneAuthProvider.OnVerificationStateChangedCallbacks callbacks) {
        PhoneAuthOptions options = PhoneAuthOptions.newBuilder(mAuth)
                .setPhoneNumber(phoneNumber)
                .setTimeout(timeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)
                .setForceResendingToken(resendingToken)
                .setCallbacks(callbacks)
                .build();
        PhoneAuthProvider.verifyPhoneNumber(options);
    }
}
