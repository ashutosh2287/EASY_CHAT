package com.chatterbox.easychat;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.Spannable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.PhoneNumberUtil;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseException;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.concurrent.TimeUnit;

public class LoginOtpActivity extends BaseActivity implements LoginOtpViewModel.TimerListener {

    private static final String TAG = "LoginOtpActivity";

    TextInputEditText otpInput;
    TextInputLayout otpInputLayout;
    Button nextBtn;
    ProgressBar progressBar;
    TextView resendOtpTextView;
    TextView otpSentToText;
    ScrollView otpScrollView;
    FirebaseAuth mAuth;

    LoginOtpViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login_otp);

        otpScrollView = findViewById(R.id.login_otp_scroll_view);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(android.R.id.content),
                (v, insets) -> {
                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );

                    v.setPadding(
                            v.getPaddingLeft(),
                            systemBars.top,
                            v.getPaddingRight(),
                            systemBars.bottom
                    );

                    // With adjustResize the ScrollView shrinks when the keyboard
                    // opens. Scroll to the bottom so Verify OTP is never trapped
                    // underneath it.
                    if (insets.getInsets(WindowInsetsCompat.Type.ime()).bottom > 0) {
                        otpScrollView.post(() -> otpScrollView.fullScroll(View.FOCUS_DOWN));
                    }

                    return insets;
                }
        );

        viewModel = new ViewModelProvider(this).get(LoginOtpViewModel.class);
        mAuth = FirebaseAuth.getInstance();

        otpInput = findViewById(R.id.login_otp);
        otpInputLayout = findViewById(R.id.otp_input_layout);
        nextBtn = findViewById(R.id.login_next_btn);
        progressBar = findViewById(R.id.login_progress_bar);
        resendOtpTextView = findViewById(R.id.resend_otp_textview);
        otpSentToText = findViewById(R.id.otp_sent_to_text);

        if (viewModel.getPhoneNumber() == null) {
            String phoneNumber = getIntent().getStringExtra("phone");
            if (phoneNumber != null) {
                String normalizedPhone = PhoneNumberUtil.normalizeToE164(phoneNumber);
                viewModel.init(normalizedPhone);
            }
        }

        // Display the phone number the OTP was sent to
        if (viewModel.getPhoneNumber() != null) {
            otpSentToText.setText(getString(R.string.otp_sent_to, viewModel.getPhoneNumber()));
        }

        viewModel.setTimerListener(this);
        updateVerifyButtonState();

        // Auto-focus and auto-advance for OTP input
        otpInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.length() == 6) {
                    String enteredOtp = s.toString().trim();
                    String verificationId = viewModel.getVerificationCode();
                    if (verificationId != null) {
                        PhoneAuthCredential credential = PhoneAuthProvider.getCredential(verificationId, enteredOtp);
                        signIn(credential);
                    }
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyDigitSpacing(s);
                updateVerifyButtonState();
                if (s.length() > 0) {
                    otpInputLayout.setError(null);
                }
            }
        });

        if (!viewModel.isVerificationSent()) {
            sendOtp(viewModel.getPhoneNumber(), false);
        } else {
            setInProgress(false);
            resendOtpTextView.setText(getString(R.string.resend_otp_in, 0));
            resendOtpTextView.setEnabled(true);
        }

        nextBtn.setOnClickListener(v -> {
            String enteredOtp = otpInput.getText().toString().trim();
            if (enteredOtp.isEmpty()) {
                otpInputLayout.setError(getString(R.string.error_enter_otp));
                return;
            }
            if (enteredOtp.length() != 6) {
                otpInputLayout.setError(getString(R.string.error_otp_length));
                return;
            }
            String verificationId = viewModel.getVerificationCode();
            if (verificationId == null) {
                AndroidUtil.showToast(this, R.string.session_expired);
                return;
            }
            otpInputLayout.setError(null);
            PhoneAuthCredential credential = PhoneAuthProvider.getCredential(verificationId, enteredOtp);
            signIn(credential);
        });

        resendOtpTextView.setOnClickListener((v) -> {
            if (viewModel.getResendingToken() != null) {
                sendOtp(viewModel.getPhoneNumber(), true);
            }
        });
    }

    void sendOtp(String phoneNumber, boolean isResend) {
        if (phoneNumber == null) {
            Log.e(TAG, "Phone number is null");
            AndroidUtil.showToast(this, R.string.invalid_phone_number);
            return;
        }

        if (!PhoneNumberUtil.isValidE164(phoneNumber)) {
            Log.e(TAG, "Invalid E.164 format: " + phoneNumber);
            AndroidUtil.showToast(this, R.string.invalid_phone_number_format);
            return;
        }

        setInProgress(true);

        PhoneAuthOptions.Builder builder =
                PhoneAuthOptions.newBuilder(mAuth)
                        .setPhoneNumber(phoneNumber)
                        .setTimeout(viewModel.getTimeoutSeconds(), TimeUnit.SECONDS)
                        .setActivity(this)
                        .setCallbacks(new PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                            @Override
                            public void onVerificationCompleted(@NonNull PhoneAuthCredential phoneAuthCredential) {
                                Log.d(TAG, "onVerificationCompleted: Auto-retrieved OTP");
                                signIn(phoneAuthCredential);
                                setInProgress(false);
                            }

                            @Override
                            public void onVerificationFailed(@NonNull FirebaseException e) {
                                String errorCode = getFirebaseErrorCode(e);
                                Log.e(TAG, "onVerificationFailed: class=" + e.getClass().getName()
                                        + ", code=" + errorCode
                                        + ", message=" + e.getMessage(), e);
                                String errorMessage = getVerificationErrorMessage(e);
                                AndroidUtil.showToast(LoginOtpActivity.this, errorMessage);
                                setInProgress(false);
                            }

                            @Override
                            public void onCodeSent(@NonNull String s, @NonNull PhoneAuthProvider.ForceResendingToken forceResendingToken) {
                                super.onCodeSent(s, forceResendingToken);
                                viewModel.setVerificationCode(s);
                                viewModel.setResendingToken(forceResendingToken);
                                viewModel.setVerificationSent(true);
                                viewModel.startTimer();
                                AndroidUtil.showToast(LoginOtpActivity.this, R.string.otp_sent_successfully);
                                setInProgress(false);
                            }

                            @Override
                            public void onCodeAutoRetrievalTimeOut(@NonNull String s) {
                                super.onCodeAutoRetrievalTimeOut(s);
                                Log.d(TAG, "onCodeAutoRetrievalTimeOut");
                            }
                        });

        if (isResend && viewModel.getResendingToken() != null) {
            PhoneAuthProvider.verifyPhoneNumber(builder.setForceResendingToken(viewModel.getResendingToken()).build());
        } else {
            PhoneAuthProvider.verifyPhoneNumber(builder.build());
        }
    }

    private String getFirebaseErrorCode(FirebaseException e) {
        if (e instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) e).getErrorCode();
            return code != null ? code : "n/a";
        }
        return "n/a";
    }

    private String getVerificationErrorMessage(FirebaseException e) {
        String code = getFirebaseErrorCode(e);
        String msg = e.getMessage();
        String details = (code != null ? code : "") + " " + (msg != null ? msg : "");

        if (details.contains("17028") || details.contains("APP_NOT_AUTHORIZED")
                || details.contains("app-not-authorized")) {
            return getString(R.string.otp_error_app_not_authorized);
        }
        if (details.contains("17006") || details.contains("OPERATION_NOT_ALLOWED")
                || details.contains("operation-not-allowed")) {
            return getString(R.string.otp_error_operation_not_allowed);
        }
        if (details.contains("INVALID_PHONE_NUMBER") || details.contains("invalid-phone-number")) {
            return getString(R.string.otp_error_invalid_phone);
        }
        if (details.contains("QUOTA_EXCEEDED") || details.contains("quota-exceeded")) {
            return getString(R.string.otp_error_quota);
        }
        if (details.contains("TOO_MANY_ATTEMPTS") || details.contains("too-many-attempts")) {
            return getString(R.string.otp_error_too_many_attempts);
        }
        if (details.contains("RECAPTCHA") || details.contains("recaptcha")
                || details.contains("CAPTCHA")) {
            return getString(R.string.otp_error_recaptcha);
        }

        return getString(R.string.otp_error_failed,
                msg != null ? msg : e.getClass().getSimpleName());
    }

    private void applyDigitSpacing(Editable text) {
        if (text == null || text.length() == 0) {
            return;
        }
        // ScaleXSpan widens only the typed digits; the hint/floating label is untouched.
        text.setSpan(new android.text.style.ScaleXSpan(1.12f),
                0, text.length(), Spannable.SPAN_INCLUSIVE_INCLUSIVE);
    }

    private void updateVerifyButtonState() {
        Editable text = otpInput.getText();
        nextBtn.setEnabled(text != null && text.length() == 6);
    }

    void setInProgress(boolean inProgress) {
        if (inProgress) {
            progressBar.setVisibility(View.VISIBLE);
            nextBtn.setVisibility(View.GONE);
            resendOtpTextView.setEnabled(false);
        } else {
            progressBar.setVisibility(View.GONE);
            nextBtn.setVisibility(View.VISIBLE);
            resendOtpTextView.setEnabled(true);
            updateVerifyButtonState();
        }
    }

    void signIn(PhoneAuthCredential phoneAuthCredential) {
        setInProgress(true);
        mAuth.signInWithCredential(phoneAuthCredential).addOnCompleteListener(new OnCompleteListener<AuthResult>() {
            @Override
            public void onComplete(@NonNull Task<AuthResult> task) {
                setInProgress(false);
                if (task.isSuccessful()) {
                    Log.d(TAG, "signIn successful");
                    Intent intent = new Intent(LoginOtpActivity.this, LoginUsernameActivity.class);
                    intent.putExtra("phone", viewModel.getPhoneNumber());
                    startActivity(intent);
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    finish();
                } else {
                    Exception exception = task.getException();
                    Log.e(TAG, "signIn failed", exception);
                    String errorMessage = getSignInErrorMessage(exception);
                    AndroidUtil.showToast(LoginOtpActivity.this, errorMessage);
                }
            }
        });
    }

    private String getSignInErrorMessage(Exception e) {
        if (e == null) return "OTP verification failed";

        String msg = e.getMessage();
        if (msg != null) {
            if (msg.contains("INVALID_VERIFICATION_CODE") || msg.contains("invalid-verification-code")) {
                return "Invalid OTP. Please check the code and try again.";
            }
            if (msg.contains("CODE_EXPIRED") || msg.contains("code-expired")) {
                return "OTP expired. Please request a new code.";
            }
            if (msg.contains("SESSION_EXPIRED") || msg.contains("session-expired")) {
                return "Session expired. Please request OTP again.";
            }
            if (msg.contains("INVALID_VERIFICATION_ID") || msg.contains("invalid-verification-id")) {
                return "Invalid session. Please request OTP again.";
            }
            if (msg.contains("CREDENTIAL_ALREADY_IN_USE") || msg.contains("credential-already-in-use")) {
                return "This code has already been used. Request a new OTP.";
            }
        }

        if (e instanceof FirebaseAuthInvalidCredentialsException) {
            return "Invalid OTP. Please check the code and try again.";
        }

        return "OTP verification failed: " + e.getMessage();
    }

    @Override
    public void onTick(long secondsRemaining) {
        resendOtpTextView.setText(getString(R.string.resend_otp_in, secondsRemaining));
        resendOtpTextView.setEnabled(false);
    }

    @Override
    public void onExpired() {
        resendOtpTextView.setText(getString(R.string.resend_otp));
        resendOtpTextView.setEnabled(true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            viewModel.stopTimer();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        setInProgress(false);
    }
}