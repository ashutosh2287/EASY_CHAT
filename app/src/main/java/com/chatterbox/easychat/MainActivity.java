package com.chatterbox.easychat;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.chatterbox.easychat.repository.UserRepository;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.Objects;

public class MainActivity extends BaseActivity {

    BottomNavigationView bottomNavigationView;
    Toolbar toolbar;

    ChatFragment chatFragment;
    ProfileFragment profileFragment;
    UserRepository userRepository;

    private ActivityResultLauncher<String> notificationPermissionLauncher;

    private static final String PREFS_NAME = "easychat_prefs";
    private static final String NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // Edge-to-edge: the root owns all system-bar and gesture padding so the
        // 64dp bar sits above the gesture area without changing its content height.
        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main_root),
                (v, insets) -> {
                    Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                    Insets gestures = insets.getInsets(WindowInsetsCompat.Type.systemGestures());

                    v.setPadding(
                            Math.max(bars.left, gestures.left),
                            bars.top,
                            Math.max(bars.right, gestures.right),
                            Math.max(bars.bottom, gestures.bottom)
                    );

                    return insets;
                }
        );

        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                isGranted -> {
                    if (!isGranted) {
                        Log.i("Notification", "POST_NOTIFICATIONS denied; messages will not show as notifications");
                    }
                });

        chatFragment = new ChatFragment();
        profileFragment = new ProfileFragment();
        userRepository = new UserRepository();

        bottomNavigationView = findViewById(R.id.bottom_navigation);
        // Material adds system-bar padding to BottomNavigationView itself. The root
        // already does that; leave the bar's own 64dp content height intact.
        ViewCompat.setOnApplyWindowInsetsListener(bottomNavigationView, (v, insets) -> insets);

        bottomNavigationView.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem item) {
                Fragment selectedFragment = null;
                if (item.getItemId() == R.id.menu_chat) {
                    selectedFragment = chatFragment;
                } else if (item.getItemId() == R.id.menu_profile) {
                    selectedFragment = profileFragment;
                }

                if (selectedFragment != null) {
                    FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
                    transaction.setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out);
                    transaction.replace(R.id.main_frame_layout, selectedFragment);
                    transaction.commit();
                }
                return true;
            }
        });
        bottomNavigationView.setSelectedItemId(R.id.menu_chat);

        getFCMToken();

        requestNotificationPermission();

        String currentUserId = userRepository.getCurrentUserId();
        if (currentUserId != null) {
            userRepository.backfillUsernameLowerIfNeeded(currentUserId);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        updateMyLastSeen();
    }

    private void updateMyLastSeen() {
        String currentUserId = userRepository.getCurrentUserId();
        if (currentUserId != null) {
            userRepository.updateLastSeen(currentUserId, null);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_toolbar_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_search) {
            startActivity(new Intent(MainActivity.this, SearchUserActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.action_new_group) {
            startActivity(new Intent(MainActivity.this, NewGroupActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    void getFCMToken() {
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                Log.w("FCM", "Fetching FCM token failed", task.getException());
                return;
            }

            String token = task.getResult();
            if (token == null) {
                Log.w("FCM", "Token is null");
                return;
            }

            if (userRepository.getCurrentUserDetails() != null) {
                userRepository.getCurrentUserDetails()
                        .update("fcmToken", token)
                        .addOnSuccessListener(unused -> Log.d("FCM", "Token saved to Firestore"))
                        .addOnFailureListener(e -> Log.w("FCM", "Failed to save token", e));
            } else {
                Log.w("FCM", "User not signed in; skipping token update");
            }
        });
    }

    void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (!prefs.getBoolean(NOTIFICATION_PERMISSION_REQUESTED, false)) {
            prefs.edit().putBoolean(NOTIFICATION_PERMISSION_REQUESTED, true).apply();
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
        // If the user denied and chose "Don't ask again", the Settings screen
        // provides an explicit entry point; we do not hijack the app to open it.
    }
}