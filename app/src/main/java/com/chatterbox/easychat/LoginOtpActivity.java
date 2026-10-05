package com.chatterbox.easychat;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.chatterbox.easychat.utils.AndroidUtil;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseException;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;

import java.util.concurrent.TimeUnit;

public class LoginOtpActivity extends AppCompatActivity implements LoginOtpViewModel.TimerListener {

    EditText otpInput;
    Button nextBtn;
    ProgressBar progressBar;
    TextView resendOtpTextView;
    FirebaseAuth mAuth;

    LoginOtpViewModel viewModel;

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

        if (viewModel.getPhoneNumber() == null) {
            String phoneNumber = getIntent().getExtras().getString("phone");
            if (phoneNumber != null) {
                viewModel.init(phoneNumber);
            }
        }

        viewModel.setTimerListener(this);

        if (!viewModel.isVerificationSent()) {
            sendOtp(viewModel.getPhoneNumber(), false);
        } else {
            setInProgress(false);
            resendOtpTextView.setText("Resend OTP in 0 seconds");
            resendOtpTextView.setEnabled(true);
        }

        nextBtn.setOnClickListener(v -> {
            String enteredOtp = otpInput.getText().toString();
            PhoneAuthCredential credential = PhoneAuthProvider.getCredential(
                    viewModel.getVerificationCode(), enteredOtp);
            signIn(credential);
        });

        resendOtpTextView.setOnClickListener((v) -> {
            if (viewModel.getResendingToken() != null) {
                sendOtp(viewModel.getPhoneNumber(), true);
            }
        });
    }

    void sendOtp(String phoneNumber, boolean isResend) {
        if (phoneNumber == null) return;
        setInProgress(true);

        PhoneAuthOptions.Builder builder =
                PhoneAuthOptions.newBuilder(mAuth)
                        .setPhoneNumber(phoneNumber)
                        .setTimeout(viewModel.getTimeoutSeconds(), TimeUnit.SECONDS)
                        .setActivity(this)
                        .setCallbacks(new PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                            @Override
                            public void onVerificationCompleted(@NonNull PhoneAuthCredential phoneAuthCredential) {
                                signIn(phoneAuthCredential);
                                setInProgress(false);
                            }

                            @Override
                            public void onVerificationFailed(@NonNull FirebaseException e) {
                                Toast.makeText(getApplicationContext(), "OTP verification failed", Toast.LENGTH_LONG).show();
                                setInProgress(false);
                            }

                            @Override
                            public void onCodeSent(@NonNull String s, @NonNull PhoneAuthProvider.ForceResendingToken forceResendingToken) {
                                super.onCodeSent(s, forceResendingToken);
                                viewModel.setVerificationCode(s);
                                viewModel.setResendingToken(forceResendingToken);
                                viewModel.setVerificationSent(true);
                                viewModel.startTimer();
                                Toast.makeText(getApplicationContext(), "OTP sent successfully", Toast.LENGTH_LONG).show();
                                setInProgress(false);
                            }
                        });

        if (isResend && viewModel.getResendingToken() != null) {
            PhoneAuthProvider.verifyPhoneNumber(builder.setForceResendingToken(viewModel.getResendingToken()).build());
        } else {
            PhoneAuthProvider.verifyPhoneNumber(builder.build());
        }
    }

    void setInProgress(boolean inProgress) {
        if (inProgress) {
            progressBar.setVisibility(View.VISIBLE);
            nextBtn.setVisibility(View.GONE);
        } else {
            progressBar.setVisibility(View.GONE);
            nextBtn.setVisibility(View.VISIBLE);
        }
    }

    void signIn(PhoneAuthCredential phoneAuthCredential) {
        setInProgress(true);
        mAuth.signInWithCredential(phoneAuthCredential).addOnCompleteListener(new OnCompleteListener<AuthResult>() {
            @Override
            public void onComplete(@NonNull Task<AuthResult> task) {
                setInProgress(false);
                if (task.isSuccessful()) {
                    Intent intent = new Intent(LoginOtpActivity.this, LoginUsernameActivity.class);
                    intent.putExtra("phone", viewModel.getPhoneNumber());
                    startActivity(intent);
                } else {
                    Toast.makeText(getApplicationContext(), "OTP verification failed", Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    @Override
    public void onTick(long secondsRemaining) {
        resendOtpTextView.setText("Resend OTP in " + secondsRemaining + " seconds");
        resendOtpTextView.setEnabled(false);
    }

    @Override
    public void onExpired() {
        resendOtpTextView.setText("Resend OTP");
        resendOtpTextView.setEnabled(true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            viewModel.stopTimer();
        }
    }
}
