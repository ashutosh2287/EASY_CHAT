package com.chatterbox.easychat;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.chatterbox.easychat.repository.UserRepository;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;
import com.google.firebase.messaging.FirebaseMessaging;

public class MainActivity extends BaseActivity implements ChatFragment.ArchivedViewListener {

    private static final int CHATS_PAGE = 0;
    private static final int PROFILE_PAGE = 1;

    BottomNavigationView bottomNavigationView;
    Toolbar toolbar;
    ViewPager2 viewPager;

    UserRepository userRepository;

    private ActivityResultLauncher<String> notificationPermissionLauncher;
    private OnBackPressedCallback backToChatsCallback;
    private boolean archivedView;

    private static final String PREFS_NAME = "easychat_prefs";
    private static final String NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                isGranted -> {
                    if (!isGranted) {
                        Log.i("Notification", "POST_NOTIFICATIONS denied; messages will not show as notifications");
                    }
                });

        userRepository = new UserRepository();

        bottomNavigationView = findViewById(R.id.bottom_navigation);

        viewPager = findViewById(R.id.main_view_pager);
        viewPager.setAdapter(new MainPagerAdapter(this));
        viewPager.setCurrentItem(CHATS_PAGE, false);
        backToChatsCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (viewPager.getCurrentItem() == PROFILE_PAGE) {
                    viewPager.setCurrentItem(CHATS_PAGE, true);
                    return;
                }
                ChatFragment chatFragment = chatFragment();
                if (chatFragment != null) {
                    chatFragment.setArchivedView(false);
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backToChatsCallback);
        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
                // Tab indicator follows scroll offset rather than jumping on page selection.
            }

            @Override
            public void onPageSelected(int position) {
                bottomNavigationView.setSelectedItemId(navItemForPage(position));
                updateToolbarState();
            }
        });
        updateToolbarState();

        bottomNavigationView.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem item) {
                viewPager.setCurrentItem(pageForNavItem(item.getItemId()), true);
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
        menu.clear();
        if (viewPager != null && viewPager.getCurrentItem() == CHATS_PAGE && !archivedView) {
            getMenuInflater().inflate(R.menu.main_toolbar_menu, menu);
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home && archivedView) {
            ChatFragment chatFragment = chatFragment();
            if (chatFragment != null) {
                chatFragment.setArchivedView(false);
            }
            return true;
        }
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

    @Override
    public void onArchivedViewChanged(boolean archived) {
        archivedView = archived;
        updateToolbarState();
    }

    private void updateToolbarState() {
        boolean profile = viewPager != null && viewPager.getCurrentItem() == PROFILE_PAGE;
        if (profile) {
            toolbar.setTitle(R.string.profile);
            toolbar.setNavigationIcon(null);
        } else if (archivedView) {
            toolbar.setTitle(R.string.archived);
            Drawable up = AppCompatResources.getDrawable(this, R.drawable.ic_arrow_back);
            if (up != null) {
                up = DrawableCompat.wrap(up).mutate();
                DrawableCompat.setTint(up, ContextCompat.getColor(this, R.color.colorOnSurface));
            }
            toolbar.setNavigationIcon(up);
        } else {
            toolbar.setTitle(R.string.chats);
            toolbar.setNavigationIcon(null);
        }
        if (backToChatsCallback != null) {
            backToChatsCallback.setEnabled(profile || archivedView);
        }
        invalidateOptionsMenu();
    }

    private ChatFragment chatFragment() {
        for (Fragment fragment : getSupportFragmentManager().getFragments()) {
            if (fragment instanceof ChatFragment) {
                return (ChatFragment) fragment;
            }
        }
        return null;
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

    static int pageForNavItem(int itemId) {
        return itemId == R.id.menu_profile ? PROFILE_PAGE : CHATS_PAGE;
    }

    static int navItemForPage(int page) {
        return page == PROFILE_PAGE ? R.id.menu_profile : R.id.menu_chat;
    }

    private static class MainPagerAdapter extends FragmentStateAdapter {

        MainPagerAdapter(FragmentActivity activity) {
            super(activity);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            return position == PROFILE_PAGE ? new ProfileFragment() : new ChatFragment();
        }

        @Override
        public int getItemCount() {
            return 2;
        }
    }
}
