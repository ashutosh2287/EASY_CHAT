package com.chatterbox.easychat;

import android.annotation.SuppressLint;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.utils.AppLockGuard;

/** Blank gate: prompts once, then waits for a tap after cancel or failure. */
public class LockActivity extends BaseActivity {

    private static final int REQUEST_CREDENTIAL = 731;
    private static boolean promptAttempted;

    private final AuthRepository authRepository = new AuthRepository();
    private View lockedView;
    private TextView statusText;
    private CancellationSignal cancellation;
    private boolean ignoringCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lock);

        lockedView = findViewById(R.id.lock_locked);
        statusText = findViewById(R.id.lock_status);
        findViewById(R.id.lock_root).setOnClickListener(v -> showPrompt());
        findViewById(R.id.lock_logout).setOnClickListener(v -> logout());

        if (savedInstanceState == null && !promptAttempted) {
            promptAttempted = true;
            showPrompt();
        } else {
            showLocked(null);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!authRepository.isLoggedIn()) {
            logout();
        }
    }

    @Override
    protected void onDestroy() {
        dismissPrompt();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        showLocked(null);
    }

    @SuppressLint("NewApi")
    private void showPrompt() {
        if (!authRepository.isLoggedIn()) {
            logout();
            return;
        }
        dismissPrompt();
        ignoringCallback = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                    .setTitle(getString(R.string.app_lock))
                    .setSubtitle(getString(R.string.app_lock_unlock))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                            | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    .build();
            cancellation = new CancellationSignal();
            prompt.authenticate(cancellation, ContextCompat.getMainExecutor(this), callback());
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                    .setTitle(getString(R.string.app_lock))
                    .setSubtitle(getString(R.string.app_lock_unlock))
                    .setDeviceCredentialAllowed(true)
                    .build();
            cancellation = new CancellationSignal();
            prompt.authenticate(cancellation, ContextCompat.getMainExecutor(this), callback());
        } else {
            KeyguardManager keyguard = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            Intent intent = keyguard == null ? null : keyguard.createConfirmDeviceCredentialIntent(
                    getString(R.string.app_lock), getString(R.string.app_lock_unlock));
            if (intent == null) {
                showLocked(getString(R.string.app_lock_no_screen_lock_message));
                return;
            }
            startActivityForResult(intent, REQUEST_CREDENTIAL);
        }
    }

    @SuppressLint("NewApi")
    private BiometricPrompt.AuthenticationCallback callback() {
        return new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                if (ignoringCallback) {
                    return;
                }
                cancellation = null;
                unlock();
            }

            @Override
            public void onAuthenticationFailed() {
                if (ignoringCallback) {
                    return;
                }
                dismissPrompt();
                showLocked(getString(R.string.app_lock_unlock_failed));
            }

            @Override
            public void onAuthenticationError(int errorCode, CharSequence message) {
                if (ignoringCallback) {
                    return;
                }
                cancellation = null;
                if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT
                        || errorCode == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT) {
                    showLocked(getString(R.string.app_lock_too_many_attempts));
                } else if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        || errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED) {
                    showLocked(null);
                } else {
                    showLocked(message == null
                            ? getString(R.string.app_lock_unlock_failed) : message.toString());
                }
            }
        };
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CREDENTIAL) {
            if (resultCode == RESULT_OK) {
                unlock();
            } else {
                showLocked(null);
            }
        }
    }

    private void showLocked(String message) {
        statusText.setText(message == null ? getString(R.string.app_lock_tap_to_unlock) : message);
        lockedView.setVisibility(View.VISIBLE);
    }

    private void dismissPrompt() {
        if (cancellation != null) {
            ignoringCallback = true;
            cancellation.cancel();
            cancellation = null;
        }
    }

    private void unlock() {
        promptAttempted = false;
        AppLockGuard.onUnlocked();
        finish();
    }

    private void logout() {
        authRepository.logout();
        promptAttempted = false;
        AppLockGuard.onLoggedOut();
        finish();
        Intent intent = new Intent(this, SplashActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }
}
