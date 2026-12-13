package com.chatterbox.easychat;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.chatterbox.easychat.adapter.CommonGroupsAdapter;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.DisappearDurations;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.BlockedUsersRepository;
import com.chatterbox.easychat.repository.ChatroomRepository;
import com.chatterbox.easychat.repository.GroupRepository;
import com.chatterbox.easychat.repository.ReportRepository;
import com.chatterbox.easychat.repository.MessageRepository;
import com.chatterbox.easychat.repository.PresenceRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.ui.MediaGalleryFragment;
import com.chatterbox.easychat.ui.PhotosFragment;
import com.chatterbox.easychat.ui.VoiceFragment;
import com.chatterbox.easychat.ui.LinksFragment;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.Motion;
import com.chatterbox.easychat.utils.MotionTokens;
import com.chatterbox.easychat.utils.ChatNotificationPrefs;
import com.chatterbox.easychat.utils.MuteDurations;
import com.chatterbox.easychat.utils.SafetyDialogs;
import com.chatterbox.easychat.utils.PhoneFormatter;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** WhatsApp-inspired details screen for a one-to-one conversation. */
public class ContactInfoActivity extends BaseActivity {

    public static final String EXTRA_USER_ID = "userId";
    public static final String EXTRA_USERNAME = "username";
    public static final String EXTRA_CHATROOM_ID = "chatroomId";

    private static final String TAG = "ContactInfoActivity";

    private String currentUserId;
    private String otherUserId;
    private String otherUsername;
    private String chatroomId;
    private String profilePicUrl;
    private String formattedPhone;
    private String myUserName;
    private ChatroomModel chatroomModel;
    private AuthRepository authRepository;

    private final UserRepository userRepository = new UserRepository();
    private final GroupRepository groupRepository = new GroupRepository();
    private final ChatroomRepository chatroomRepository = new ChatroomRepository();
    private final MessageRepository messageRepository = new MessageRepository();
    private final BlockedUsersRepository blockedUsers = new BlockedUsersRepository();
    private final ReportRepository reportRepository = new ReportRepository();

    private AvatarView avatar;
    private TextView nameText;
    private TextView statusText;
    private TextView phoneText;
    private TextView phoneHintText;
    private ImageButton copyPhoneButton;
    private TextView blockActionText;
    private ImageView muteIcon;
    private TextView muteStatusText;
    private LinearLayout disappearingRow;
    private TextView disappearingStatusText;
    private ProgressBar commonGroupsProgress;
    private TextView commonGroupsEmpty;
    private RecyclerView commonGroupsRecycler;
    private CommonGroupsAdapter commonGroupsAdapter;

    // Media Gallery
    private TabLayout mediaTabs;
    private androidx.viewpager2.widget.ViewPager2 mediaViewPager;
    private MediaPagerAdapter mediaPagerAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_contact_info);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());

        otherUserId = getIntent().getStringExtra(EXTRA_USER_ID);
        otherUsername = getIntent().getStringExtra(EXTRA_USERNAME);
        chatroomId = getIntent().getStringExtra(EXTRA_CHATROOM_ID);
        AuthRepository authRepository = new AuthRepository();
        this.authRepository = authRepository;
        currentUserId = authRepository.currentUserId();
        myUserName = otherUsername != null ? otherUsername : "You";
        if (otherUserId == null || otherUserId.isEmpty() || currentUserId == null) {
            AndroidUtil.showToast(this, R.string.contact_load_failed);
            finish();
            return;
        }

        bindViews();
        nameText.setText(otherUsername == null || otherUsername.isEmpty()
                ? getString(R.string.group_unknown_member) : otherUsername);
        setupActions();
        loadContact();
        loadLastSeen();
        loadPhone();
        loadCommonGroups();
        refreshMuteState();
        setupMediaGallery();
    }

    private void bindViews() {
        avatar = findViewById(R.id.contact_avatar);
        nameText = findViewById(R.id.contact_name_text);
        statusText = findViewById(R.id.contact_status_text);
        phoneText = findViewById(R.id.contact_phone_text);
        phoneHintText = findViewById(R.id.phone_hint_text);
        copyPhoneButton = findViewById(R.id.copy_phone_button);
        blockActionText = findViewById(R.id.block_action_text);
        muteIcon = findViewById(R.id.mute_icon);
        muteStatusText = findViewById(R.id.mute_status_text);
        disappearingRow = findViewById(R.id.disappearing_row);
        disappearingStatusText = findViewById(R.id.disappearing_status_text);
        commonGroupsProgress = findViewById(R.id.common_groups_progress);
        commonGroupsEmpty = findViewById(R.id.common_groups_empty);
        commonGroupsRecycler = findViewById(R.id.common_groups_recycler);
        commonGroupsAdapter = new CommonGroupsAdapter(this::openGroup);
        commonGroupsRecycler.setLayoutManager(new LinearLayoutManager(this));
        commonGroupsRecycler.setAdapter(commonGroupsAdapter);

        // Media Gallery
        mediaTabs = findViewById(R.id.media_tabs);
        mediaViewPager = findViewById(R.id.media_viewpager);
        mediaPagerAdapter = new MediaPagerAdapter(this);
        mediaViewPager.setAdapter(mediaPagerAdapter);
        new TabLayoutMediator(mediaTabs, mediaViewPager,
                (tab, position) -> {
                    switch (position) {
                        case 0:
                            tab.setText(R.string.tab_photos);
                            break;
                        case 1:
                            tab.setText(R.string.tab_voice);
                            break;
                        case 2:
                            tab.setText(R.string.tab_links);
                            break;
                    }
                }).attach();
    }

    private void setupActions() {
        MaterialButton messageAction = findViewById(R.id.message_action);
        messageAction.setOnClickListener(v -> finish());

        MaterialButton searchAction = findViewById(R.id.search_action);
        searchAction.setOnClickListener(v -> openSearch());

        avatar.setOnClickListener(v -> {
            Intent intent = new Intent(this, ProfilePicViewActivity.class);
            intent.putExtra("uid", otherUserId);
            intent.putExtra("imgUrl", profilePicUrl);
            if (profilePicUrl != null && !profilePicUrl.isEmpty() && Motion.enabled(this)) {
                avatar.setSharedElementTransitionName("profilePic");
                android.app.ActivityOptions options = android.app.ActivityOptions
                        .makeSceneTransitionAnimation(this, avatar.sharedElementView(), "profilePic");
                startActivity(intent, options.toBundle());
            } else {
                startActivity(intent);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            }
        });

        copyPhoneButton.setOnClickListener(v -> copyPhone());
        findViewById(R.id.mute_row).setOnClickListener(v -> showMuteDialog());
        findViewById(R.id.disappearing_row).setOnClickListener(v -> showDisappearingMessagesDialog());
        findViewById(R.id.block_row).setOnClickListener(v -> SafetyDialogs.showBlockDialog(
                this, blockedUsers, otherUserId, otherUsername, this::refreshBlockState));
        findViewById(R.id.report_row).setOnClickListener(v -> SafetyDialogs.showReportDialog(
                this, reportRepository, blockedUsers, otherUserId, otherUsername,
                chatroomId, null, null, null));
    }

    @Override
    protected void onStart() {
        super.onStart();
        blockedUsers.start(blocked -> refreshBlockState());
    }

    @Override
    protected void onStop() {
        blockedUsers.stop();
        super.onStop();
    }

    private void refreshBlockState() {
        if (blockActionText != null) {
            blockActionText.setText(blockedUsers.isBlocked(otherUserId)
                    ? R.string.unblock : R.string.block);
        }
    }

    private void loadContact() {
        userRepository.getUser(otherUserId, new OnCompleteListener<com.google.firebase.firestore.DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull Task<com.google.firebase.firestore.DocumentSnapshot> task) {
                if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                    return;
                }
                UserModel user = task.getResult().toObject(UserModel.class);
                if (user == null) {
                    return;
                }
                if (user.getUsername() != null && !user.getUsername().isEmpty()) {
                    otherUsername = user.getUsername();
                    nameText.setText(otherUsername);
                }
                profilePicUrl = user.getProfilePic();
                loadAvatar();
            }
        });
        
        // Load chatroom model for disappearing messages
        if (chatroomId != null) {
            chatroomRepository.getChatroom(chatroomId, task -> {
                if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                    chatroomModel = ChatroomModel.from(task.getResult());
                    refreshDisappearingState();
                }
            });
        }
    }

    private void loadLastSeen() {
        new PresenceRepository().getLastSeen(otherUserId, task -> {
            String status = UserRepository.formatLastSeen(
                    task.isSuccessful() ? task.getResult() : null);
            statusText.setText(status == null ? "" : status);
        });
    }

    private void loadAvatar() {
        avatar.setUser(otherUserId, otherUsername);
    }

    private void loadPhone() {
        userRepository.getContactPhone(currentUserId, otherUserId,
                new OnCompleteListener<com.google.firebase.firestore.DocumentSnapshot>() {
                    @Override
                    public void onComplete(@NonNull Task<com.google.firebase.firestore.DocumentSnapshot> task) {
                        if (!task.isSuccessful() || task.getResult() == null
                                || !task.getResult().exists()) {
                            showPhoneUnavailable();
                            return;
                        }
                        Object value = task.getResult().get("phone");
                        formattedPhone = value instanceof String
                                ? PhoneFormatter.format((String) value) : null;
                        if (formattedPhone == null) {
                            showPhoneUnavailable();
                            return;
                        }
                        phoneText.setText(formattedPhone);
                        phoneHintText.setVisibility(View.GONE);
                        copyPhoneButton.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void showPhoneUnavailable() {
        Log.w(TAG, "Phone number is unavailable for this contact");
        phoneText.setText(R.string.phone_not_available);
        phoneHintText.setVisibility(View.VISIBLE);
        copyPhoneButton.setVisibility(View.GONE);
    }

    private void copyPhone() {
        if (formattedPhone == null) {
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(
                    getString(R.string.contact_phone_label), formattedPhone));
            AndroidUtil.showToast(this, R.string.phone_copied);
        }
    }

    private void loadCommonGroups() {
        // TODO: implement
    }

    private void refreshDisappearingState() {
        if (chatroomModel == null || disappearingStatusText == null) {
            return;
        }
        long disappearAfterSec = chatroomModel.getDisappearAfterSecOrDefault();
        if (disappearingStatusText != null) {
            disappearingStatusText.setText(DisappearDurations.toDisplayString(disappearAfterSec));
        }
        if (disappearingRow != null) {
            disappearingRow.setVisibility(chatroomModel != null ? View.VISIBLE : View.GONE);
        }
    }

    private void showDisappearingMessagesDialog() {
        if (chatroomModel == null) {
            return;
        }
        String[] options = new String[]{
                getString(R.string.disappearing_off),
                getString(R.string.disappearing_24h),
                getString(R.string.disappearing_7d),
                getString(R.string.disappearing_90d)
        };
        long currentValue = chatroomModel.getDisappearAfterSecOrDefault();
        int checkedIndex = 0;
        if (currentValue == DisappearDurations.DAY_1) checkedIndex = 1;
        else if (currentValue == DisappearDurations.DAY_7) checkedIndex = 2;
        else if (currentValue == DisappearDurations.DAY_90) checkedIndex = 3;

        new AlertDialog.Builder(this)
                .setTitle(R.string.disappearing_messages)
                .setSingleChoiceItems(options, checkedIndex, (dialog, which) -> {
                    long newValue = DisappearDurations.ALLOWED[which];
                    if (newValue == chatroomModel.getDisappearAfterSecOrDefault()) {
                        dialog.dismiss();
                        return;
                    }
                    // Update the chatroom
                    new ChatroomRepository().updateDisappearAfterSec(chatroomId, newValue, task -> {
                        if (task.isSuccessful()) {
                            chatroomModel.setDisappearAfterSec(newValue);
                            refreshDisappearingState();
                            // Post system message
                            postDisappearSettingSystemMessage(newValue);
                            AndroidUtil.showToast(this, newValue == 0
                                    ? getString(R.string.disappearing_turned_off)
                                    : getString(R.string.disappearing_turned_on, DisappearDurations.toDisplayString(newValue)));
                        } else {
                            AndroidUtil.showToast(this, getString(R.string.failed_update_disappearing));
                            Log.e(TAG, "Failed to update disappearing messages", task.getException());
                        }
                    });
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void postDisappearSettingSystemMessage(long disappearAfterSec) {
        if (chatroomId == null) return;
        String text = disappearAfterSec == 0
                ? getString(R.string.disappearing_turned_off)
                : getString(R.string.disappearing_turned_on, DisappearDurations.toDisplayString(disappearAfterSec));
        String currentUserId = authRepository.currentUserId();
        String senderName = myUserName != null ? myUserName : "You";
        Map<String, Object> messageData = GroupModel.toSystemMessageMap(
                "system", "System", FieldValue.serverTimestamp(), "disappearSettingChanged", currentUserId);
        messageData.put("disappearSetting", Map.of(
                "disappearAfterSec", disappearAfterSec,
                "changedBy", Map.of("id", currentUserId, "name", senderName)
        ));
        messageRepository.sendMessageWithServerTimestamp(chatroomId, "", "system",
                null, true, null, new OnCompleteListener<DocumentReference>() {
            @Override
            public void onComplete(@NonNull Task<DocumentReference> task) {
                if (!task.isSuccessful()) {
                    Log.w(TAG, "Failed to post disappearing setting system message", task.getException());
                }
            }
        });
    }

    private void showNoCommonGroups() {
        commonGroupsEmpty.setVisibility(View.VISIBLE);
        commonGroupsRecycler.setVisibility(View.GONE);
        commonGroupsAdapter.setGroups(null);
    }

    private void openGroup(GroupModel group) {
        if (group == null || group.getGroupId() == null) {
            return;
        }
        Intent intent = new Intent(this, ChatActivity.class);
        intent.putExtra(ChatActivity.EXTRA_GROUP_ID, group.getGroupId());
        intent.putExtra(ChatActivity.EXTRA_GROUP_NAME, group.getName());
        startActivity(intent);
    }

    private void openSearch() {
        Intent intent = new Intent(this, SearchInChatActivity.class);
        intent.putExtra(SearchInChatActivity.EXTRA_CHATROOM_ID, chatroomId);
        intent.putExtra(SearchInChatActivity.EXTRA_USER_ID, otherUserId);
        intent.putExtra(SearchInChatActivity.EXTRA_USERNAME, otherUsername);
        intent.putExtra(SearchInChatActivity.EXTRA_MY_USER_ID, currentUserId);
        startActivity(intent);
    }

    private void showMuteDialog() {
        CharSequence[] options = {
                getString(R.string.mute_off),
                getString(R.string.mute_eight_hours),
                getString(R.string.mute_seven_days),
                getString(R.string.mute_always)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.mute_dialog_title)
                .setItems(options, (dialog, which) -> {
                    String choice;
                    switch (which) {
                        case 1:
                            choice = MuteDurations.EIGHT_HOURS;
                            break;
                        case 2:
                            choice = MuteDurations.SEVEN_DAYS;
                            break;
                        case 3:
                            choice = MuteDurations.ALWAYS;
                            break;
                        default:
                            choice = MuteDurations.OFF;
                            break;
                    }
                    long expiry = MuteDurations.expiryMillis(choice, System.currentTimeMillis());
                    String conversationId = chatroomId == null ? otherUserId : chatroomId;
                    if (expiry == 0L) {
                        ChatNotificationPrefs.unmute(this, conversationId, otherUserId);
                        AndroidUtil.showToast(this, R.string.notifications_unmuted);
                    } else {
                        ChatNotificationPrefs.mute(this, conversationId, otherUserId, expiry);
                        AndroidUtil.showToast(this, R.string.notifications_muted);
                    }
                    refreshMuteState();
                })
                .show();
    }

    private void refreshMuteState() {
        String conversationId = chatroomId == null ? otherUserId : chatroomId;
        boolean muted = ChatNotificationPrefs.isMutedCached(this, conversationId, otherUserId);
        muteIcon.setImageResource(muted
                ? R.drawable.ic_notifications_off : R.drawable.ic_notifications);
        muteStatusText.setText(muted
                ? R.string.muted_state_on : R.string.muted_state_off);
    }

    private void setupMediaGallery() {
        if (mediaTabs == null || mediaViewPager == null) {
            return;
        }
        mediaPagerAdapter = new MediaPagerAdapter(this);
        mediaViewPager.setAdapter(mediaPagerAdapter);
        new TabLayoutMediator(mediaTabs, mediaViewPager,
                (tab, position) -> {
                    switch (position) {
                        case 0:
                            tab.setText(R.string.tab_photos);
                            break;
                        case 1:
                            tab.setText(R.string.tab_voice);
                            break;
                        case 2:
                            tab.setText(R.string.tab_links);
                            break;
                    }
                }).attach();
    }

    /** Adapter for the Media Gallery ViewPager2 (Photos, Voice, Links). */
    private static class MediaPagerAdapter extends FragmentStateAdapter {
        private final String conversationId;
        private final String currentUserId;

        MediaPagerAdapter(ContactInfoActivity activity) {
            super(activity);
            this.conversationId = activity.chatroomId;
            this.currentUserId = activity.currentUserId;
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            Fragment fragment;
            switch (position) {
                case 0:
                    fragment = new PhotosFragment();
                    break;
                case 1:
                    fragment = new VoiceFragment();
                    break;
                case 2:
                    fragment = new LinksFragment();
                    break;
                default:
                    fragment = new PhotosFragment();
                    break;
            }
            Bundle args = new Bundle();
            args.putString("conversationId", conversationId);
            args.putString("currentUserId", currentUserId);
            fragment.setArguments(args);
            return fragment;
        }

        @Override
        public int getItemCount() {
            return 3;
        }
    }
}