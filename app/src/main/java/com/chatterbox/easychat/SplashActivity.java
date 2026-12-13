package com.chatterbox.easychat;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.InviteRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.OnboardingPrefs;

@SuppressLint("CustomSplashScreen")
public class SplashActivity extends BaseActivity {

    private static final String TAG = "SplashActivity";
    private final AuthRepository authRepository = new AuthRepository();
    private final UserRepository userRepository = new UserRepository();
    private final InviteRepository inviteRepository = new InviteRepository();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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

    private void startDefaultFlow() {
        boolean loggedIn = authRepository.isLoggedIn();
        // SharedPreferences read is a disk hit on first call; do it off the main thread so
        // cold start isn't blocked before the first frame.
        new Thread(() -> {
            boolean onboardingDone = OnboardingPrefs.isDone(this);
            int dest = OnboardingPrefs.nextDestination(loggedIn, onboardingDone);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (isFinishing()) {
                    return;
                }
                launchDestination(dest);
            });
        }).start();
    }

    private void launchDestination(int dest) {
        Class<?> target;
        switch (dest) {
            case OnboardingPrefs.DEST_MAIN:
                target = MainActivity.class;
                break;
            case OnboardingPrefs.DEST_ONBOARDING:
                target = OnboardingActivity.class;
                break;
            default:
                target = LoginPhoneNumberActivity.class;
                break;
        }
        startActivity(new Intent(this, target));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
