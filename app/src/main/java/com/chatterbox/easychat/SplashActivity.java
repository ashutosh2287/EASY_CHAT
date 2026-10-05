package com.chatterbox.easychat;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;

import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentSnapshot;

@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {

    private static final String TAG = "SplashActivity";
    private final AuthRepository authRepository = new AuthRepository();
    private final UserRepository userRepository = new UserRepository();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        if (isFinishing()) {
            return;
        }

        if (getIntent().getExtras() != null && getIntent().getExtras().getString("userId") != null) {
            if (!authRepository.isLoggedIn()) {
                startDefaultFlow();
                return;
            }
            String userId = getIntent().getExtras().getString("userId");

            assert userId != null;
            userRepository.getUserReference(userId).get()
                    .addOnCompleteListener(task -> {
                        if (isFinishing()) {
                            return;
                        }
                        if (task.isSuccessful() && task.getResult() != null) {
                            UserModel model = task.getResult().toObject(UserModel.class);

                            if (model != null && model.getUserId() != null) {
                                Intent mainIntent = new Intent(this, MainActivity.class);
                                mainIntent.setFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
                                startActivity(mainIntent);

                                Intent intent = new Intent(this, ChatActivity.class);
                                AndroidUtil.passUserModelAsIntent(intent, model);
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(intent);
                                finish();
                            } else {
                                Log.w(TAG, "User model is null or missing userId");
                                startDefaultFlow();
                            }
                        } else {
                            Log.w(TAG, "Failed to fetch user details");
                            startDefaultFlow();
                        }
                    });

        } else {
            startDefaultFlow();
        }
    }

    private void startDefaultFlow() {
        new Handler().postDelayed(() -> {
            if (isFinishing()) {
                return;
            }
            if (authRepository.isLoggedIn()) {
                startActivity(new Intent(SplashActivity.this, MainActivity.class));
            } else {
                startActivity(new Intent(SplashActivity.this, LoginPhoneNumberActivity.class));
            }
            finish();
        }, 1000);
    }
}
