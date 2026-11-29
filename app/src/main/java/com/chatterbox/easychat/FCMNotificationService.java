package com.chatterbox.easychat;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.ChatForegroundTracker;
import com.chatterbox.easychat.utils.ChatNotificationPrefs;
import com.chatterbox.easychat.utils.FcmNotificationPayload;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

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

        FcmNotificationPayload payload = FcmNotificationPayload.from(remoteMessage.getData());
        if (payload != null) {
            String legacyKey = payload.isGroup() ? payload.getGroupId() : payload.getSenderId();
            if (suppressed(payload.muteKey(), legacyKey, payload.foregroundKey())) {
                return;
            }
            Intent intent = new Intent(this, SplashActivity.class);
            if (payload.isGroup()) {
                intent.putExtra(ChatActivity.EXTRA_GROUP_ID, payload.getGroupId());
                intent.putExtra(ChatActivity.EXTRA_GROUP_NAME, payload.title());
            } else {
                intent.putExtra("userId", payload.getSenderId());
            }
            intent.putExtra(ChatActivity.EXTRA_MESSAGE_ID, payload.getMessageId());
            showNotification(payload.title(), payload.text(), payload.foregroundKey(), intent);
            return;
        }

        // Legacy notification payloads still open the old 1:1 deep link.
        RemoteMessage.Notification notification = remoteMessage.getNotification();
        Map<String, String> data = remoteMessage.getData();
        String title = notification != null ? notification.getTitle() : null;
        String body = notification != null ? notification.getBody() : null;
        String userId = data == null ? null : data.get("userId");
        if (title == null && data != null) {
            title = data.get("title");
        }
        if (body == null && data != null) {
            body = data.get("body");
        }
        if (title == null && body == null) {
            return;
        }
        if (suppressed(userId, userId, null)) {
            return;
        }

        Intent intent = new Intent(this, SplashActivity.class);
        if (userId != null) {
            intent.putExtra("userId", userId);
        }
        showNotification(title, body, null, intent);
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
            channel.setDescription(getString(R.string.notification_channel_description));
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private boolean suppressed(String muteKey, String legacyKey, String foregroundKey) {
        if (ChatNotificationPrefs.isMuted(this, muteKey, legacyKey)) {
            Log.i(TAG, "Notification suppressed because this conversation is muted");
            return true;
        }
        if (ChatForegroundTracker.isOpen(foregroundKey)) {
            Log.i(TAG, "Notification suppressed because the chat is open");
            return true;
        }
        return false;
    }

    void showNotification(String title, String body, String conversationKey, Intent intent) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !manager.areNotificationsEnabled()) {
            Log.w(TAG, "Notifications not enabled, skipping notification");
            return;
        }

        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        int requestCode = conversationKey == null ? 0 : conversationKey.hashCode();
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_small)
                .setColor(ContextCompat.getColor(this, R.color.my_primary))
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);
        if (conversationKey != null) {
            builder.setGroup(conversationKey);
        }
        manager.notify((int) System.currentTimeMillis(), builder.build());

        if (conversationKey != null) {
            NotificationCompat.Builder summary = new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification_small)
                    .setColor(ContextCompat.getColor(this, R.color.my_primary))
                    .setContentTitle(title)
                    .setContentText(getString(R.string.notification_group_summary))
                    .setGroup(conversationKey)
                    .setGroupSummary(true)
                    .setContentIntent(pendingIntent);
            manager.notify(conversationKey.hashCode(), summary.build());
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
