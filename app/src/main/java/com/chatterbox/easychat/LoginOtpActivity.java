package com.chatterbox.easychat;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModelProvider;

import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.OtpErrorMessages;
import com.chatterbox.easychat.utils.OtpInput;
import com.chatterbox.easychat.utils.PhoneFormatter;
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

import java.util.concurrent.TimeUnit;

public class LoginOtpActivity extends BaseActivity implements LoginOtpViewModel.TimerListener {

    private static final String TAG = "LoginOtpActivity";

    private static final int BOX_COUNT = OtpInput.LENGTH;

    private final View[] boxes = new View[BOX_COUNT];
    private final TextView[] digits = new TextView[BOX_COUNT];
    private final View[] cursors = new View[BOX_COUNT];

    private static final int[] BOX_IDS = {R.id.otp_box_0, R.id.otp_box_1, R.id.otp_box_2,
            R.id.otp_box_3, R.id.otp_box_4, R.id.otp_box_5};
    private static final int[] DIGIT_IDS = {R.id.otp_digit_0, R.id.otp_digit_1, R.id.otp_digit_2,
            R.id.otp_digit_3, R.id.otp_digit_4, R.id.otp_digit_5};
    private static final int[] CURSOR_IDS = {R.id.otp_cursor_0, R.id.otp_cursor_1, R.id.otp_cursor_2,
            R.id.otp_cursor_3, R.id.otp_cursor_4, R.id.otp_cursor_5};

    private EditText otpInput;
    private Button nextBtn;
    private ProgressBar progressBar;
    private TextView resendOtpTextView;
    private TextView otpSentToText;
    private TextView otpErrorText;
    private View boxesRow;
    private FirebaseAuth mAuth;

    private boolean submitting;
    private boolean errorState;

    private LoginOtpViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login_otp);

        viewModel = new ViewModelProvider(this).get(LoginOtpViewModel.class);
        mAuth = FirebaseAuth.getInstance();

        otpInput = findViewById(R.id.login_otp);
        nextBtn = findViewById(R.id.login_next_btn);
        progressBar = findViewById(R.id.login_progress_bar);
        resendOtpTextView = findViewById(R.id.resend_otp_textview);
        otpSentToText = findViewById(R.id.otp_sent_to_text);
        otpErrorText = findViewById(R.id.otp_error_text);
        boxesRow = findViewById(R.id.otp_boxes_row);
        changeNumberButton();

        for (int i = 0; i < BOX_COUNT; i++) {
            boxes[i] = findViewById(BOX_IDS[i]);
            digits[i] = findViewById(DIGIT_IDS[i]);
            cursors[i] = findViewById(CURSOR_IDS[i]);
            boxes[i].setOnClickListener(v -> focusInput());
        }

        if (viewModel.getPhoneNumber() == null) {
            String phoneNumber = getIntent().getStringExtra("phone");
            if (phoneNumber != null) {
                String normalizedPhone = PhoneNumberUtil.normalizeToE164(phoneNumber);
                viewModel.init(normalizedPhone);
            }
        }

        if (viewModel.getPhoneNumber() != null) {
            otpSentToText.setText(getString(R.string.otp_sent_to_formatted,
                    PhoneFormatter.format(viewModel.getPhoneNumber())));
        }

        viewModel.setTimerListener(this);
        updateVerifyButtonState();

        otpInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String normalized = OtpInput.normalize(s.toString());
                if (!normalized.equals(s.toString())) {
                    otpInput.setText(normalized);
                    return;
                }
                if (normalized.length() > 0) {
                    clearOtpError();
                }
                renderBoxes();
                updateVerifyButtonState();
                if (OtpInput.isComplete(normalized)) {
                    verifyOtp();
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

        renderBoxes();

        nextBtn.setOnClickListener(v -> verifyOtp());

        resendOtpTextView.setOnClickListener((v) -> {
            if (viewModel.getResendingToken() != null) {
                sendOtp(viewModel.getPhoneNumber(), true);
            }
        });
    }

    private void changeNumberButton() {
        Button changeNumber = findViewById(R.id.change_number_btn);
        changeNumber.setOnClickListener(v -> finish());
    }

    private void focusInput() {
        if (submitting) {
            return;
        }
        otpInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(otpInput, InputMethodManager.SHOW_IMPLICIT);
        }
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
                                AndroidUtil.showToast(LoginOtpActivity.this,
                                        R.string.otp_error_expired_code);
                            }
                        });

        if (isResend && viewModel.getResendingToken() != null) {
            PhoneAuthProvider.verifyPhoneNumber(builder.setForceResendingToken(viewModel.getResendingToken()).build());
        } else {
            PhoneAuthProvider.verifyPhoneNumber(builder.build());
        }
    }

    private String getFirebaseErrorCode(Exception e) {
        if (e instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) e).getErrorCode();
            return code != null ? code : "n/a";
        }
        return "n/a";
    }

    private String getVerificationErrorMessage(FirebaseException e) {
        String msg = e.getMessage();
        String details = getFirebaseErrorCode(e) + " " + (msg != null ? msg : "");
        return getString(OtpErrorMessages.verification(details));
    }

    private void renderBoxes() {
        String value = OtpInput.normalize(otpInput.getText() != null ? otpInput.getText().toString() : "");
        int active = value.length();
        for (int i = 0; i < BOX_COUNT; i++) {
            digits[i].setText(i < active ? String.valueOf(value.charAt(i)) : "");
            if (errorState) {
                boxes[i].setBackgroundResource(R.drawable.otp_box_error);
            } else if (i == active && active < BOX_COUNT) {
                boxes[i].setBackgroundResource(R.drawable.otp_box_active);
            } else {
                boxes[i].setBackgroundResource(R.drawable.otp_box_background);
            }
            boolean showCursor = i == active && active < BOX_COUNT && !submitting;
            cursors[i].setVisibility(showCursor ? View.VISIBLE : View.GONE);
        }
        otpInput.setContentDescription(getString(R.string.otp_talkback, active));
    }

    private void updateVerifyButtonState() {
        String value = otpInput.getText() != null ? otpInput.getText().toString() : "";
        nextBtn.setEnabled(!submitting && OtpInput.isComplete(value));
    }

    private void verifyOtp() {
        if (submitting) {
            return;
        }
        String enteredOtp = OtpInput.normalize(otpInput.getText() != null ? otpInput.getText().toString() : "");
        if (!OtpInput.isComplete(enteredOtp)) {
            return;
        }
        String verificationId = viewModel.getVerificationCode();
        if (verificationId == null) {
            AndroidUtil.showToast(this, R.string.session_expired);
            return;
        }
        clearOtpError();
        setInProgress(true);
        PhoneAuthCredential credential = PhoneAuthProvider.getCredential(verificationId, enteredOtp);
        signIn(credential);
    }

    void setInProgress(boolean inProgress) {
        submitting = inProgress;
        if (inProgress) {
            progressBar.setVisibility(View.VISIBLE);
            resendOtpTextView.setEnabled(false);
            otpInput.setEnabled(false);
            for (View box : boxes) {
                box.setEnabled(false);
            }
        } else {
            progressBar.setVisibility(View.GONE);
            resendOtpTextView.setEnabled(true);
            otpInput.setEnabled(true);
            for (View box : boxes) {
                box.setEnabled(true);
            }
            renderBoxes();
            updateVerifyButtonState();
        }
    }

    private void showOtpError(String message) {
        errorState = true;
        otpErrorText.setText(message);
        otpErrorText.setVisibility(View.VISIBLE);
        renderBoxes();
        ObjectAnimator.ofFloat(boxesRow, "translationX", 0f, -10f, 10f, -8f, 8f, 0f).setDuration(280).start();
    }

    private void clearOtpError() {
        if (!errorState) {
            return;
        }
        errorState = false;
        otpErrorText.setVisibility(View.GONE);
        renderBoxes();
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
                    showOtpError(getSignInErrorMessage(exception));
                }
            }
        });
    }

    private String getSignInErrorMessage(Exception e) {
        if (e == null) {
            return getString(R.string.otp_error_verification_failed);
        }
        String details = getFirebaseErrorCode(e) + " "
                + (e.getMessage() != null ? e.getMessage() : "");
        if (e instanceof FirebaseAuthInvalidCredentialsException) {
            details += " invalid-credentials";
        }
        return getString(OtpErrorMessages.signIn(details));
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