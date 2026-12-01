package com.chatterbox.easychat;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentSnapshot;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Date;

public class LoginUsernameActivity extends BaseActivity {

    TextInputEditText usernameInput;
    TextInputLayout usernameInputLayout;
    Button letMeInBtn;
    ProgressBar progressBar;
    TextView usernameCounter;
    String phoneNumber;
    UserModel userModel;
    UserRepository userRepository;
    AuthRepository authRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login_username);

        usernameInput = findViewById(R.id.login_username);
        usernameInputLayout = findViewById(R.id.username_input_layout);
        letMeInBtn = findViewById(R.id.login_let_me_in_btn);
        progressBar = findViewById(R.id.login_progress_bar);
        usernameCounter = findViewById(R.id.username_counter);
        userRepository = new UserRepository();
        authRepository = new AuthRepository();

        phoneNumber = getIntent().getStringExtra("phone");
        getUsername();

        usernameInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                usernameCounter.setText(getString(R.string.username_counter, s.length()));
                usernameInputLayout.setError(null);
            }
        });
        usernameCounter.setText(getString(R.string.username_counter, usernameInput.length()));

        letMeInBtn.setOnClickListener((v -> {
            setUsername();
        }));
    }

    void setUsername() {
        String username = usernameInput.getText().toString().trim();
        if (username.isEmpty() || username.length() < 3) {
            usernameInputLayout.setError(getString(R.string.username_min_length));
            return;
        }
        usernameInputLayout.setError(null);
        setInProgress(true);

        String userId = authRepository.currentUserId();
        if (userId == null) {
            setInProgress(false);
            AndroidUtil.showToast(this, R.string.please_sign_in_again);
            return;
        }

        if (userModel != null) {
            userModel.setUsername(username);
            userModel.setUserId(userId);
            userRepository.updateUsername(username, new OnCompleteListener<Void>() {
                @Override
                public void onComplete(@NonNull Task<Void> task) {
                    setInProgress(false);
                    if (task.isSuccessful()) {
                        Intent intent = new Intent(LoginUsernameActivity.this, MainActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    } else {
                        AndroidUtil.showToast(LoginUsernameActivity.this, R.string.failed_set_username);
                    }
                }
            });
        } else {
            userRepository.createUser(userId, phoneNumber, username, new OnCompleteListener<Void>() {
                @Override
                public void onComplete(@NonNull Task<Void> task) {
                    setInProgress(false);
                    if (task.isSuccessful()) {
                        Intent intent = new Intent(LoginUsernameActivity.this, MainActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    } else {
                        AndroidUtil.showToast(LoginUsernameActivity.this, R.string.failed_set_username);
                    }
                }
            });
        }
    }

    void getUsername() {
        setInProgress(true);
        if (userRepository.getCurrentUserDetails() == null) {
            setInProgress(false);
            return;
        }
        userRepository.getCurrentUserDetails().get().addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull Task<DocumentSnapshot> task) {
                setInProgress(false);
                if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                    userModel = task.getResult().toObject(UserModel.class);
                    if (userModel != null && userModel.getUsername() != null) {
                        usernameInput.setText(userModel.getUsername());
                    }
                }
            }
        });
    }

    void setInProgress(boolean inProgress) {
        if (inProgress) {
            progressBar.setVisibility(View.VISIBLE);
            letMeInBtn.setVisibility(View.GONE);
        } else {
            progressBar.setVisibility(View.GONE);
            letMeInBtn.setVisibility(View.VISIBLE);
        }
    }

}