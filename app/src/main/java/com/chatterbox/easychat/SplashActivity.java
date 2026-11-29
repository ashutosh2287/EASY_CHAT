package com.chatterbox.easychat;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.InviteRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentSnapshot;

@SuppressLint("CustomSplashScreen")
public class SplashActivity extends BaseActivity {

    private static final String TAG = "SplashActivity";
    private final AuthRepository authRepository = new AuthRepository();
    private final UserRepository userRepository = new UserRepository();
    private final InviteRepository inviteRepository = new InviteRepository();

    private ImageView logoImage;
    private TextView logoText;
    private ProgressBar loadingProgress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        logoImage = findViewById(R.id.logo_image);
        logoText = findViewById(R.id.logo_text);
        loadingProgress = findViewById(R.id.loading_progress);

        startLogoAnimation();

        if (isFinishing()) {
            return;
        }

        Uri inviteUri = getIntent().getData();
        if (inviteUri != null) {
            if (!authRepository.isLoggedIn()) {
                startDefaultFlow();
                return;
            }
            openInvite(inviteUri.toString());
            return;
        }

        String deepLinkGroupId = getIntent().getStringExtra(ChatActivity.EXTRA_GROUP_ID);
        if (deepLinkGroupId != null && !deepLinkGroupId.isEmpty()) {
            if (!authRepository.isLoggedIn()) {
                startDefaultFlow();
                return;
            }
            Intent chatIntent = new Intent(this, ChatActivity.class);
            chatIntent.putExtra(ChatActivity.EXTRA_GROUP_ID, deepLinkGroupId);
            chatIntent.putExtra(ChatActivity.EXTRA_GROUP_NAME,
                    getIntent().getStringExtra(ChatActivity.EXTRA_GROUP_NAME));
            openMainThen(chatIntent);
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
                                Intent chatIntent = new Intent(this, ChatActivity.class);
                                AndroidUtil.passUserModelAsIntent(chatIntent, model);
                                openMainThen(chatIntent);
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

    private void openInvite(String raw) {
        inviteRepository.resolve(raw).addOnCompleteListener(task -> {
            if (isFinishing()) {
                return;
            }
            if (!task.isSuccessful() || task.getResult() == null) {
                AndroidUtil.showToast(this, R.string.invite_invalid);
                startDefaultFlow();
                return;
            }
            Intent chatIntent = new Intent(this, ChatActivity.class);
            AndroidUtil.passUserModelAsIntent(chatIntent, task.getResult());
            openMainThen(chatIntent);
        });
    }

    private void openMainThen(Intent chatIntent) {
        Intent mainIntent = new Intent(this, MainActivity.class);
        mainIntent.setFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivity(mainIntent);
        chatIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(chatIntent);
        finish();
    }

    private void startLogoAnimation() {
        logoImage.setAlpha(0f);
        logoImage.setScaleX(0.5f);
        logoImage.setScaleY(0.5f);

        logoText.setAlpha(0f);
        logoText.setTranslationY(30f);

        loadingProgress.setAlpha(0f);

        logoImage.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(600)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .setStartDelay(100)
                .start();

        logoText.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(500)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .setStartDelay(400)
                .start();

        loadingProgress.animate()
                .alpha(1f)
                .setDuration(400)
                .setStartDelay(800)
                .start();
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
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        }, 1200);
    }
}