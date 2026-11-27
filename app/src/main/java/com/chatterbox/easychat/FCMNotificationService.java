package com.chatterbox.easychat;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.ChatNotificationPrefs;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class FCMNotificationService extends FirebaseMessagingService {

    public static final String CHANNEL_ID = "easychat_chat_channel";
    public static final String CHANNEL_NAME = "Chat Messages";
    private static final String TAG = "FCMNotificationService";
    private UserRepository userRepository;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        userRepository = new UserRepository();
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        String title = null;
        String body = null;
        String userId = null;

        if (remoteMessage.getNotification() != null) {
            title = remoteMessage.getNotification().getTitle();
            body = remoteMessage.getNotification().getBody();
        }

        if (remoteMessage.getData() != null && !remoteMessage.getData().isEmpty()) {
            if (title == null) {
                title = remoteMessage.getData().get("title");
            }
            if (body == null) {
                body = remoteMessage.getData().get("body");
            }
            userId = remoteMessage.getData().get("userId");
        }

        if (title == null && body == null) {
            return;
        }

        sendNotification(title, body, userId);
    }

    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        updateTokenInFirestore(token);
    }

    void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Notifications for new chat messages");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    void sendNotification(String title, String body, String userId) {
        if (userId != null && ChatNotificationPrefs.isMuted(this, userId)) {
            Log.i(TAG, "Notification suppressed because this conversation is muted");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            android.app.NotificationManager notificationManagerFw = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (notificationManagerFw != null && !notificationManagerFw.areNotificationsEnabled()) {
                Log.w(TAG, "Notifications not enabled, skipping notification");
                return;
            }
        }

        Intent intent = new Intent(this, SplashActivity.class);
        if (userId != null) {
            intent.putExtra("userId", userId);
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);

        int flags = Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK;

        android.app.PendingIntent pendingIntent = android.app.PendingIntent.getActivity(
                this, 0, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        android.app.NotificationManager notificationManager = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        int notificationId = (int) System.currentTimeMillis();
        if (notificationManager != null) {
            notificationManager.notify(notificationId, builder.build());
        }
    }

    void updateTokenInFirestore(String token) {
        if (userRepository.getCurrentUserId() != null) {
            userRepository.updateFcmToken(token, new com.google.android.gms.tasks.OnCompleteListener<Void>() {
                @Override
                public void onComplete(@NonNull com.google.android.gms.tasks.Task<Void> task) {
                    if (task.isSuccessful()) {
                        Log.d(TAG, "Token updated successfully");
                    } else {
                        Log.w(TAG, "Failed to update FCM token", task.getException());
                    }
                }
            });
        }
    }
}
