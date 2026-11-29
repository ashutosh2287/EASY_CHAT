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
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.CommonGroupsAdapter;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.BlockedUsersRepository;
import com.chatterbox.easychat.repository.GroupRepository;
import com.chatterbox.easychat.repository.ReportRepository;
import com.chatterbox.easychat.repository.PresenceRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.AvatarResolver;
import com.chatterbox.easychat.utils.ChatNotificationPrefs;
import com.chatterbox.easychat.utils.MuteDurations;
import com.chatterbox.easychat.utils.SafetyDialogs;
import com.chatterbox.easychat.utils.PhoneFormatter;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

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

    private final UserRepository userRepository = new UserRepository();
    private final GroupRepository groupRepository = new GroupRepository();
    private final BlockedUsersRepository blockedUsers = new BlockedUsersRepository();
    private final ReportRepository reportRepository = new ReportRepository();

    private ImageView avatar;
    private TextView nameText;
    private TextView statusText;
    private TextView phoneText;
    private TextView phoneHintText;
    private ImageButton copyPhoneButton;
    private TextView blockActionText;
    private ImageView muteIcon;
    private TextView muteStatusText;
    private ProgressBar commonGroupsProgress;
    private TextView commonGroupsEmpty;
    private RecyclerView commonGroupsRecycler;
    private CommonGroupsAdapter commonGroupsAdapter;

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
        currentUserId = authRepository.currentUserId();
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
        commonGroupsProgress = findViewById(R.id.common_groups_progress);
        commonGroupsEmpty = findViewById(R.id.common_groups_empty);
        commonGroupsRecycler = findViewById(R.id.common_groups_recycler);

        commonGroupsRecycler.setLayoutManager(new LinearLayoutManager(this));
        commonGroupsAdapter = new CommonGroupsAdapter(this::openGroup);
        commonGroupsRecycler.setAdapter(commonGroupsAdapter);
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
            startActivity(intent);
        });

        copyPhoneButton.setOnClickListener(v -> copyPhone());
        findViewById(R.id.mute_row).setOnClickListener(v -> showMuteDialog());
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
    }

    private void loadLastSeen() {
        new PresenceRepository().getLastSeen(otherUserId, task -> {
            String status = UserRepository.formatLastSeen(
                    task.isSuccessful() ? task.getResult() : null);
            statusText.setText(status == null ? "" : status);
        });
    }

    private void loadAvatar() {
        AvatarResolver.load(avatar, otherUserId, R.drawable.ic_person_placeholder);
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
        groupRepository.getGroupsForUser(currentUserId).get()
                .addOnCompleteListener(new OnCompleteListener<QuerySnapshot>() {
                    @Override
                    public void onComplete(@NonNull Task<QuerySnapshot> task) {
                        commonGroupsProgress.setVisibility(View.GONE);
                        if (!task.isSuccessful() || task.getResult() == null) {
                            AndroidUtil.showToast(ContactInfoActivity.this,
                                    R.string.failed_load_common_groups);
                            showNoCommonGroups();
                            return;
                        }
                        List<GroupModel> common = new ArrayList<>();
                        for (com.google.firebase.firestore.DocumentSnapshot snapshot
                                : task.getResult().getDocuments()) {
                            GroupModel group = snapshot.toObject(GroupModel.class);
                            if (group != null && group.isMember(otherUserId)) {
                                common.add(group);
                            }
                        }
                        Collections.sort(common, (a, b) -> {
                            String left = a.getName() == null ? "" : a.getName().toLowerCase(Locale.ROOT);
                            String right = b.getName() == null ? "" : b.getName().toLowerCase(Locale.ROOT);
                            return left.compareTo(right);
                        });

                        if (common.isEmpty()) {
                            showNoCommonGroups();
                            return;
                        }
                        commonGroupsEmpty.setVisibility(View.GONE);
                        commonGroupsRecycler.setVisibility(View.VISIBLE);
                        commonGroupsAdapter.setGroups(common);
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
}
