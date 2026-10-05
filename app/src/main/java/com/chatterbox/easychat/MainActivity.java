package com.chatterbox.easychat;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.widget.ImageButton;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.repository.UserRepository;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.Objects;

 public class MainActivity extends AppCompatActivity {

     BottomNavigationView bottomNavigationView;
     ImageButton searchButton;

     ChatFragment chatFragment;
     ProfileFragment profileFragment;
     UserRepository userRepository;

     private static final String PREFS_NAME = "easychat_prefs";
     private static final String NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested";

     @Override
     protected void onCreate(Bundle savedInstanceState) {
         super.onCreate(savedInstanceState);
         setContentView(R.layout.activity_main);

         chatFragment = new ChatFragment();
         profileFragment = new ProfileFragment();
         userRepository = new UserRepository();

         bottomNavigationView = findViewById(R.id.bottom_navigation);
         searchButton = findViewById(R.id.main_search_btn);

         searchButton.setOnClickListener((v)->{
             startActivity(new Intent(MainActivity.this,SearchUserActivity.class));
         });

         bottomNavigationView.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
             @Override
             public boolean onNavigationItemSelected(@NonNull MenuItem item) {
                 if(item.getItemId()==R.id.menu_chat){
                     getSupportFragmentManager().beginTransaction().replace(R.id.main_frame_layout,chatFragment).commit();
                 }
                 if(item.getItemId()==R.id.menu_profile){
                     getSupportFragmentManager().beginTransaction().replace(R.id.main_frame_layout,profileFragment).commit();
                 }
                 return true;
             }
         });
         bottomNavigationView.setSelectedItemId(R.id.menu_chat);

         getFCMToken();

         requestNotificationPermission();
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
         if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
             SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
             boolean alreadyRequested = prefs.getBoolean(NOTIFICATION_PERMISSION_REQUESTED, false);
             if (!alreadyRequested) {
                 prefs.edit().putBoolean(NOTIFICATION_PERMISSION_REQUESTED, true).apply();
                 android.app.NotificationManager notificationManager = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                 if (notificationManager != null && !notificationManager.areNotificationsEnabled()) {
                     Intent settingsIntent = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                     settingsIntent.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
                     settingsIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                     try {
                         startActivity(settingsIntent);
                     } catch (Exception e) {
                         Log.w("Notification", "Could not open notification settings", e);
                     }
                 }
             }
         }
     }

 }
