package com.chatterbox.easychat;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.util.Log;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.DefaultItemAnimator;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.ChatRecyclerAdapter;
import com.chatterbox.easychat.model.ChatListEntry;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.DisplayMessage;
import com.chatterbox.easychat.model.GroupMessageModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.ImageMessage;
import com.chatterbox.easychat.model.PendingImageMessage;
import com.chatterbox.easychat.model.StarredMessage;
import com.chatterbox.easychat.model.DisappearDurations;
import com.chatterbox.easychat.utils.LiveMessageAnimator;
import com.chatterbox.easychat.utils.Motion;
import com.chatterbox.easychat.utils.MotionTokens;
import com.chatterbox.easychat.utils.DraftPrefs;
import com.chatterbox.easychat.model.PrivacySettings;
import com.chatterbox.easychat.model.ReplyTo;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.BlockedUsersRepository;
import com.chatterbox.easychat.repository.ChatroomRepository;
import com.chatterbox.easychat.repository.GroupRepository;
import com.chatterbox.easychat.repository.MessageRepository;
import com.chatterbox.easychat.repository.PresenceRepository;
import com.chatterbox.easychat.repository.PrivacySettingsRepository;
import com.chatterbox.easychat.repository.ReportRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.repository.StarredRepository;
import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.BlockedUsers;
import com.chatterbox.easychat.utils.ChatForegroundTracker;
import com.chatterbox.easychat.utils.ChatImageCompressor;
import com.chatterbox.easychat.utils.ChatImageUploader;
import com.chatterbox.easychat.utils.ChatImageUrlResolver;
import com.chatterbox.easychat.utils.ChatListMerger;
import com.chatterbox.easychat.utils.ForwardTargets;
import com.chatterbox.easychat.utils.ImageMessageFactory;
import com.chatterbox.easychat.utils.LinkPreviewFetcher;
import com.chatterbox.easychat.utils.MessageTombstone;
import com.chatterbox.easychat.utils.PollTally;
import com.chatterbox.easychat.utils.Reactions;
import com.chatterbox.easychat.utils.ReplyPreviews;
import com.chatterbox.easychat.utils.SafetyDialogs;
import com.chatterbox.easychat.utils.TimeFormatUtils;
import com.chatterbox.easychat.utils.VoicePlaybackController;
import com.chatterbox.easychat.utils.VoiceRecorder;
import com.chatterbox.easychat.utils.VoiceUploader;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

// NOTE: firebase-messaging has no client-side down-to-device send API; pushes are
// sent via Cloud Functions / Firebase Admin SDK (see COMPLETE_APP_AUDIT recommendations).

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public class ChatActivity extends BaseActivity {

    private static final int LOAD_MORE_THRESHOLD = 5;
    private static final int MAX_MESSAGE_LENGTH = 5000;
    private static final int MAX_REPLY_PAGE_FETCHES = 10;
    private static final int FORWARD_TARGET_LIMIT = 50;
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final String TAG = "ChatActivity";
    public static final String EXTRA_CHATROOM_ID = "chatroomId";
    public static final String EXTRA_GROUP_ID = "groupId";
    public static final String EXTRA_GROUP_NAME = "groupName";
    /** Quoted status text prefilled into the composer by StatusViewerActivity. */
    public static final String EXTRA_STATUS_REPLY = "statusReply";
    /** Message to scroll to when opened from in-chat search. */
    public static final String EXTRA_MESSAGE_ID = "messageId";

    UserModel otherUser;
    String chatroomId;
    String groupId;
    boolean groupMode;
    ChatroomRepository chatroomRepository;
    MessageRepository messageRepository;
    GroupRepository groupRepository;
    AuthRepository authRepository;
    ChatroomModel chatroomModel;
    ChatRecyclerAdapter adapter;
    private String myUserName;
    private String foregroundKey;
    private final Map<String, String> groupMemberNames = new HashMap<>();
    private final Map<String, PendingImageMessage> pendingImages = new HashMap<>();
    private final Map<String, ChatImageCompressor.Result> compressedImages = new HashMap<>();
    private final ChatImageUploader imageUploader = new ChatImageUploader();
    private final ExecutorService imageExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService linkExecutor = Executors.newSingleThreadExecutor();
    /** Maps snapshot→model off the main thread for the initial page load. */
    private final ExecutorService messageExecutor = Executors.newSingleThreadExecutor();
    private boolean generateLinkPreviews = true;
    private boolean readReceiptsEnabled = true;
    private final VoiceRecorder voiceRecorder = new VoiceRecorder();
    private final VoiceUploader voiceUploader = new VoiceUploader();
    private VoicePlaybackController voiceController;
    private final Handler voiceHandler = new Handler(Looper.getMainLooper());
    /** Posts parsed-message results back to the UI thread. */
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ActivityResultLauncher<String> requestRecordAudio =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startVoiceRecording(Float.NaN);
                } else {
                    AndroidUtil.showToast(this, R.string.record_audio_permission_required);
                }
            });
    private final Runnable voiceTicker = new Runnable() {
        @Override
        public void run() {
            if (!voiceRecorder.isRecording()) {
                return;
            }
            long elapsed = voiceRecorder.elapsedMs();
            recordingTime.setText(TimeFormatUtils.formatDuration(elapsed));
            if (elapsed >= VoiceRecorder.MAX_DURATION_MS) {
                finishVoiceRecording(false);
            } else {
                voiceHandler.postDelayed(this, 200);
            }
        }
    };
    private File voiceFile;
    private boolean recordingCancelled;
    private float recordStartX = Float.NaN;
    private final BlockedUsersRepository blockedUsers = new BlockedUsersRepository();
    private final ReportRepository reportRepository = new ReportRepository();

    EditText messageInput;
    LinearLayout replyBar;
    TextView replySender;
    TextView replyPreview;
    ImageButton replyCloseBtn;
    ReplyTo replyTarget;
    String pendingReplyScrollMessageId;
    boolean isLoadingReplyTarget;
    int replyTargetPagesLoaded;
    private final StarredRepository starredRepository = new StarredRepository();
    ImageButton sendMessageBtn;
    ImageButton recordVoiceBtn;
    LinearLayout recordingBar;
    TextView recordingTime;
    TextView recordingHint;
    ImageButton attachPhotoBtn;
    ImageButton pollBtn;
    ImageButton eventBtn;
    ImageButton backBtn;
    ImageButton groupInfoBtn;
    ImageButton scrollToBottomBtn;
    ImageView disappearingTimerIcon;
    LinearLayout disappearingBanner;
    TextView disappearingBannerText;
    ImageButton disappearingBannerClose;
    ActivityResultLauncher<Intent> groupInfoLauncher;
    ActivityResultLauncher<PickVisualMediaRequest> pickImageLauncher;
    TextView otherUsername;
    TextView otherLastSeenText;
    TextView typingIndicator;
    TextView pinnedBar;
    RecyclerView recyclerView;
    ProgressBar loadingProgress;
    AvatarView imageView;
    LinearLayoutManager layoutManager;
    LiveMessageAnimator liveAnimator;
    float slideUpPx;
    ListenerRegistration messagesListener;
    ListenerRegistration typingListener;
    ListenerRegistration otherTypingListener;
    ListenerRegistration groupDetailsListener;

    private final List<ChatMessageModel> messages = new ArrayList<>();
    private final Map<String, ChatMessageModel> messagesById = new HashMap<>();
    private final Map<String, DocumentSnapshot> messageSnapshots = new HashMap<>();
    private final List<String> messageOrder = new ArrayList<>();
    private DocumentSnapshot oldestCursor;
    private boolean isLoadingOlderMessages;
    private boolean hasMoreMessages = true;
    private boolean hasLoadedInitialMessages;
    private boolean isSendingMessage;
    private boolean isChatroomReady;
    private Timestamp myClearedAt;
    private String pendingScrollMessageId;

    private final List<GroupMessageModel> groupMessages = new ArrayList<>();
    private final Map<String, GroupMessageModel> groupMessagesById = new HashMap<>();
    private final Map<String, DocumentSnapshot> groupMessageSnapshots = new HashMap<>();
    private final List<String> groupMessageOrder = new ArrayList<>();
    private DocumentSnapshot groupOldestCursor;
    private boolean isLoadingOlderGroupMessages;
    private boolean hasMoreGroupMessages = true;
    private boolean hasLoadedInitialGroupMessages;
    private GroupModel currentGroup;
    private boolean amIAdmin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        voiceController = new VoicePlaybackController(this);

        groupInfoLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                        return;
                    }
                    Intent data = result.getData();
                    if (data.getBooleanExtra(GroupInfoActivity.EXTRA_LEFT_GROUP, false)) {
                        finish();
                        return;
                    }
                    String updatedName = data.getStringExtra(GroupInfoActivity.EXTRA_UPDATED_NAME);
                    if (updatedName != null && otherUsername != null) {
                        otherUsername.setText(updatedName);
                    }
                });

        pickImageLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null && !isDestroyed()) {
                        showImageCaptionDialog(uri);
                    }
                });

        authRepository = new AuthRepository();
        String currentUserId = authRepository.currentUserId();
        if (currentUserId == null) {
            AndroidUtil.showToast(this, R.string.unable_open_chat);
            finish();
            return;
        }

        String listedGroupId = getIntent().getStringExtra(EXTRA_GROUP_ID);
        groupMode = listedGroupId != null && !listedGroupId.isEmpty();
        if (groupMode) {
            groupId = listedGroupId;
        } else {
            otherUser = AndroidUtil.getUserModelFromIntent(getIntent());
            if (otherUser == null || otherUser.getUserId() == null) {
                AndroidUtil.showToast(this, R.string.unable_open_chat);
                finish();
                return;
            }
            String listedChatroomId = getIntent().getStringExtra(EXTRA_CHATROOM_ID);
            chatroomId = ChatroomIdGenerator.isValidIdForParticipants(
                    listedChatroomId, currentUserId, otherUser.getUserId())
                    ? listedChatroomId
                    : ChatroomIdGenerator.getChatroomId(currentUserId, otherUser.getUserId());
            pendingScrollMessageId = getIntent().getStringExtra(EXTRA_MESSAGE_ID);
        }

        setContentView(R.layout.activity_chat);
        bindCommonViews();
        restoreDraft();

        if (groupMode) {
            String name = getIntent().getStringExtra(EXTRA_GROUP_NAME);
            otherUsername.setText(name == null || name.isEmpty()
                    ? getString(R.string.group_default_name) : name);
            otherLastSeenText.setVisibility(View.GONE);
            imageView.setGroup(groupId, name, null);
            groupRepository = new GroupRepository();
            setupChatRecyclerView();
            initGroupChat(currentUserId);
        } else {
            otherUsername.setText(otherUser.getUsername());
            imageView.setUser(otherUser.getUserId(), otherUser.getUsername());
            chatroomRepository = new ChatroomRepository();
            messageRepository = new MessageRepository();
            fetchOtherUserStatus();
            fetchCurrentUserAndInitChatroom();
            setupChatRecyclerView();
        }
    }

    /** View setup and composer wiring shared by both chat modes. */
    private void bindCommonViews() {
        messageInput = findViewById(R.id.chat_message_input);
        replyBar = findViewById(R.id.reply_bar);
        replySender = findViewById(R.id.reply_sender);
        replyPreview = findViewById(R.id.reply_preview);
        replyCloseBtn = findViewById(R.id.reply_close_btn);
        replyCloseBtn.setOnClickListener(v -> clearReply());
        String statusReplyText = groupMode ? null : null;
        Bundle replyBundle = groupMode ? null : getIntent().getBundleExtra(EXTRA_STATUS_REPLY);
        ReplyTo statusReply = null;
        if (replyBundle != null) {
            statusReply = new ReplyTo(
                    replyBundle.getString("messageId"),
                    replyBundle.getString("senderId"),
                    replyBundle.getString("senderName"),
                    replyBundle.getString("preview"),
                    replyBundle.getString("type"),
                    replyBundle.getString("thumbUrl"));
        }
        if (statusReply != null && statusReply.getPreview() != null) {
            replyTarget = statusReply;
            messageInput.setText(statusReply.getPreview());
            messageInput.setSelection(messageInput.getText().length());
            if (replyBar != null) {
                replySender.setText(statusReply.getSenderName());
                replyPreview.setText(statusReply.getPreview());
                showReplyBar();
            }
        }
        sendMessageBtn = findViewById(R.id.message_send_btn);
        sendMessageBtn.setEnabled(false);
        sendMessageBtn.setVisibility(View.GONE);
        recordVoiceBtn = findViewById(R.id.record_voice_btn);
        recordingBar = findViewById(R.id.recording_bar);
        recordingTime = findViewById(R.id.recording_time);
        recordingHint = findViewById(R.id.recording_hint);
        recordVoiceBtn.setOnTouchListener(this::onRecordTouch);
        pollBtn = findViewById(R.id.poll_btn);
        pollBtn.setVisibility(groupMode ? View.VISIBLE : View.GONE);
        pollBtn.setOnClickListener(v -> showPollComposer());
        eventBtn = findViewById(R.id.event_btn);
        eventBtn.setVisibility(groupMode ? View.VISIBLE : View.GONE);
        eventBtn.setOnClickListener(v -> showEventComposer());
        attachPhotoBtn = findViewById(R.id.attach_photo_btn);
        attachPhotoBtn.setOnClickListener(v -> {
            if (!isChatroomReady) {
                AndroidUtil.showToast(this, R.string.chat_not_ready);
                return;
            }
            pickImageLauncher.launch(new PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                    .build());
        });
        backBtn = findViewById(R.id.back_btn);
        groupInfoBtn = findViewById(R.id.group_info_btn);
        disappearingTimerIcon = findViewById(R.id.disappearing_timer_icon);
        disappearingBanner = findViewById(R.id.disappearing_banner);
        disappearingBannerText = findViewById(R.id.disappearing_banner_text);
        disappearingBannerClose = findViewById(R.id.disappearing_banner_close);
        // One shared trailing button: group details for group chats, in-chat
        // search for one-to-one chats. Keeping one anchor keeps the header and
        // the tappable contact-name block aligned in both modes.
        groupInfoBtn.setVisibility(View.VISIBLE);
        if (groupMode) {
            groupInfoBtn.setImageResource(R.drawable.ic_info);
            groupInfoBtn.setContentDescription(getString(R.string.group_info));
            groupInfoBtn.setOnClickListener(v -> {
                Intent intent = new Intent(this, GroupInfoActivity.class);
                intent.putExtra(EXTRA_GROUP_ID, groupId);
                intent.putExtra(EXTRA_GROUP_NAME, otherUsername.getText().toString());
                groupInfoLauncher.launch(intent);
            });
        } else {
            groupInfoBtn.setImageResource(R.drawable.ic_search);
            groupInfoBtn.setContentDescription(getString(R.string.search_in_chat));
            groupInfoBtn.setOnClickListener(v -> openSearch());
        }
        otherUsername = findViewById(R.id.other_username);
        otherLastSeenText = findViewById(R.id.other_last_seen_text);
        typingIndicator = findViewById(R.id.typing_indicator);
        pinnedBar = findViewById(R.id.pinned_bar);
        pinnedBar.setOnClickListener(v -> {
            if (currentGroup != null && currentGroup.getPinnedMessageId() != null) {
                jumpToReplyTarget(currentGroup.getPinnedMessageId());
            }
        });
        recyclerView = findViewById(R.id.chat_recycler_view);
        loadingProgress = findViewById(R.id.message_loading_progress);
        imageView = findViewById(R.id.profile_pic_image_view);

        if (!groupMode) {
            View contactHeader = findViewById(R.id.contact_header);
            contactHeader.setOnClickListener(v -> openContactInfo());
            imageView.setOnClickListener(v -> openContactInfo());
        }

        backBtn.setOnClickListener(v -> onBackPressed());
        sendMessageBtn.setOnClickListener(v -> {
            String message = messageInput.getText().toString().trim();
            if (message.isEmpty()) {
                return;
            }
            sendMessageToUser(message);
        });
        sendMessageBtn.setOnTouchListener((v, event) -> {
            if (!Motion.enabled(this)) {
                return false;
            }
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate()
                            .scaleX(0.9f)
                            .scaleY(0.9f)
                            .setDuration(MotionTokens.DURATION_FAST)
                            .setInterpolator(MotionTokens.EASING_DECELERATE)
                            .start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(MotionTokens.DURATION_FAST)
                            .setInterpolator(MotionTokens.EASING_DECELERATE)
                            .start();
                    break;
            }
            return false;
        });

        messageInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateComposerButtons(s);
                scheduleMyTypingStatusUpdate();
                saveDraftIfNeeded(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
        updateComposerButtons(messageInput.getText());

        disappearingBannerClose.setOnClickListener(v -> {
            disappearingBanner.setVisibility(View.GONE);
        });
    }

    private void updateComposerButtons(CharSequence text) {
        boolean hasText = text.toString().trim().length() > 0;
        if (!Motion.enabled(this)) {
            sendMessageBtn.setVisibility(hasText ? View.VISIBLE : View.GONE);
            sendMessageBtn.setEnabled(hasText);
            recordVoiceBtn.setVisibility(hasText ? View.GONE : View.VISIBLE);
            return;
        }
        if (hasText) {
            sendMessageBtn.setEnabled(true);
            crossFadeTo(sendMessageBtn, recordVoiceBtn);
        } else {
            sendMessageBtn.setEnabled(false);
            crossFadeTo(recordVoiceBtn, sendMessageBtn);
        }
    }

    /** Cross-fades from [from] to [to] with alpha only, 120 ms. */
    private void crossFadeTo(View from, View to) {
        if (from == null || to == null) {
            return;
        }
        from.animate()
                .alpha(0f)
                .setDuration(MotionTokens.DURATION_FAST)
                .setInterpolator(MotionTokens.EASING_DECELERATE)
                .withEndAction(() -> {
                    from.setVisibility(View.GONE);
                    to.setAlpha(0f);
                    to.setVisibility(View.VISIBLE);
                    to.animate()
                            .alpha(1f)
                            .setDuration(MotionTokens.DURATION_FAST)
                            .setInterpolator(MotionTokens.EASING_DECELERATE)
                            .start();
                })
                .start();
    }

    /** Group mode needs the caller's display name before any message can be sent. */
    private void initGroupChat(String currentUserId) {
        new UserRepository().getUser(currentUserId, new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull Task<DocumentSnapshot> task) {
                if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                    logFirestoreFailure("Failed to fetch current user", task.getException());
                    setLoadingProgress(false);
                    AndroidUtil.showToast(ChatActivity.this, R.string.failed_load_profile);
                    return;
                }
                UserModel me = task.getResult().toObject(UserModel.class);
                myUserName = me == null ? null : me.getUsername();
                generateLinkPreviews = me == null || me.isGenerateLinkPreviews();
                new PrivacySettingsRepository().getMine().addOnCompleteListener(privacyTask -> {
                    PrivacySettings privacy = privacyTask.isSuccessful()
                            && privacyTask.getResult() != null
                            ? privacyTask.getResult() : PrivacySettings.defaults();
                    readReceiptsEnabled = privacy.isReadReceipts();
                    generateLinkPreviews = privacy.isLinkPreviews();
                    isChatroomReady = true;
                sendMessageBtn.setEnabled(true);
                startGroupMessageListener();
                observeGroupDetails();
                });
            }
        });
    }

    /** Keeps the group header and system-message name cache current after admin edits. */
    private void observeGroupDetails() {
        if (groupDetailsListener != null) {
            groupDetailsListener.remove();
        }
        groupDetailsListener = groupRepository.getGroupReference(groupId)
                .addSnapshotListener((snapshot, error) -> {
                    if (isDestroyed()) {
                        return;
                    }
                    if (error != null || snapshot == null || !snapshot.exists()) {
                        logFirestoreFailure("Failed to observe group details", error);
                        return;
                    }
                    GroupModel group = GroupModel.from(snapshot);
                    currentGroup = group;
                    amIAdmin = group.isAdmin(authRepository.currentUserId());
                    String myUid = authRepository.currentUserId();
                    updateMyClearedAt(group.getClearedAt(myUid));
                    if (!group.isMember(myUid)) {
                        AndroidUtil.showToast(this, R.string.group_access_denied);
                        finish();
                        return;
                    }
                    String name = group.getName();
                    otherUsername.setText(name == null || name.isEmpty()
                            ? getString(R.string.group_default_name) : name);
                    otherLastSeenText.setText(getString(
                            R.string.group_members_count, group.getMembers().size()));
                    otherLastSeenText.setVisibility(View.VISIBLE);
                    imageView.setGroup(groupId, name, group.getPhotoUrl());

                    boolean restricted = group.isAdminsOnly() && !amIAdmin;
                    messageInput.setEnabled(!restricted);
                    messageInput.setHint(restricted
                            ? R.string.group_admins_only_denied : R.string.write_message_hint);
                    sendMessageBtn.setEnabled(!restricted);
                    attachPhotoBtn.setEnabled(!restricted);
                    pollBtn.setEnabled(!restricted);
                    eventBtn.setEnabled(!restricted);
                    recordVoiceBtn.setEnabled(!restricted);
                    updatePinnedBar();
                    updateDisappearingMessagesUI();

                    UserRepository users = new UserRepository();
                    for (String memberId : group.getMembers()) {
                        users.getUser(memberId, memberTask -> {
                            if (!memberTask.isSuccessful() || memberTask.getResult() == null
                                    || !memberTask.getResult().exists()) {
                                return;
                            }
                            UserModel member = memberTask.getResult().toObject(UserModel.class);
                            if (member == null || member.getUsername() == null) {
                                return;
                            }
                            groupMemberNames.put(memberId, member.getUsername());
                            if (adapter != null) {
                                adapter.setMemberNames(groupMemberNames);
                            }
                });
            }
        });
    }

    private void openContactInfoForMember(String memberId) {
        if (groupMode) {
            // For group members, we need to fetch the user model first
            new UserRepository().getUser(memberId, task -> {
                if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                    return;
                }
                UserModel member = task.getResult().toObject(UserModel.class);
                if (member == null) {
                    return;
                }
                Intent intent = new Intent(ChatActivity.this, ContactInfoActivity.class);
                intent.putExtra(ContactInfoActivity.EXTRA_USER_ID, memberId);
                intent.putExtra(ContactInfoActivity.EXTRA_USERNAME, member.getUsername());
                intent.putExtra(ContactInfoActivity.EXTRA_CHATROOM_ID, groupId);
                startActivity(intent);
            });
        } else {
            // In 1-to-1, we can only open the other user's info
            openContactInfo();
        }
    }

    /** Opens the WhatsApp-style details screen for this one-to-one conversation. */
    private void openContactInfo() {
        if (groupMode || otherUser == null || otherUser.getUserId() == null) {
            return;
        }
        Intent intent = new Intent(this, ContactInfoActivity.class);
        intent.putExtra(ContactInfoActivity.EXTRA_USER_ID, otherUser.getUserId());
        intent.putExtra(ContactInfoActivity.EXTRA_USERNAME,
                otherUser.getUsername() != null
                        ? otherUser.getUsername()
                        : otherUsername.getText().toString());
        intent.putExtra(ContactInfoActivity.EXTRA_CHATROOM_ID, chatroomId);
        startActivity(intent);
    }

    /** Opens the bounded, one-to-one message search screen. */
    private void openSearch() {
        if (groupMode || otherUser == null || otherUser.getUserId() == null) {
            return;
        }
        Intent intent = new Intent(this, SearchInChatActivity.class);
        intent.putExtra(SearchInChatActivity.EXTRA_CHATROOM_ID, chatroomId);
        intent.putExtra(SearchInChatActivity.EXTRA_USER_ID, otherUser.getUserId());
        intent.putExtra(SearchInChatActivity.EXTRA_USERNAME,
                otherUsername.getText().toString());
        intent.putExtra(SearchInChatActivity.EXTRA_MY_USER_ID, authRepository.currentUserId());
        startActivity(intent);
    }

    /** Shows the other user's "Online" status (or last seen time) in the toolbar. */
    private void fetchOtherUserStatus() {
        String otherUserId = otherUser != null ? otherUser.getUserId() : null;
        if (otherUserId == null) {
            return;
        }
        new PresenceRepository().getLastSeen(otherUserId, task -> {
            String status = UserRepository.formatLastSeen(
                    task.isSuccessful() ? task.getResult() : null);
            if (otherLastSeenText != null && status != null) {
                otherLastSeenText.setText(status);
                otherLastSeenText.setVisibility(View.VISIBLE);
            }
        });
    }

    private void fetchCurrentUserAndInitChatroom() {
        String currentUserId = authRepository.currentUserId();
        if (currentUserId == null) {
            Log.e(TAG, "Current user ID is null");
            AndroidUtil.showToast(this, R.string.authentication_error);
            return;
        }
        UserRepository userRepository = new UserRepository();
        userRepository.getUser(currentUserId, new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull Task<DocumentSnapshot> task) {
                if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                    logFirestoreFailure("Failed to fetch current user", task.getException());
                    setLoadingProgress(false);
                    AndroidUtil.showToast(ChatActivity.this, R.string.failed_load_profile);
                    return;
                }
                UserModel currentUserModel = task.getResult().toObject(UserModel.class);
                if (currentUserModel == null) {
                    Log.e(TAG, "Current user model is null");
                    setLoadingProgress(false);
                    AndroidUtil.showToast(ChatActivity.this, R.string.failed_load_profile);
                    return;
                }
                initChatroomModel(currentUserModel);
            }
        });
    }

    void initChatroomModel(UserModel currentUserModel) {
        myUserName = currentUserModel.getUsername();
        generateLinkPreviews = currentUserModel.isGenerateLinkPreviews();
        new PrivacySettingsRepository().getMine().addOnCompleteListener(task -> {
            PrivacySettings privacy = task.isSuccessful() && task.getResult() != null
                    ? task.getResult() : PrivacySettings.defaults();
            readReceiptsEnabled = privacy.isReadReceipts();
            generateLinkPreviews = privacy.isLinkPreviews();
            initChatroomModelWithPrivacy(currentUserModel);
        });
    }

    private void initChatroomModelWithPrivacy(UserModel currentUserModel) {
        chatroomModel = new ChatroomModel();
        chatroomModel.setChatroomId(chatroomId);
        chatroomModel.setUserIds(Arrays.asList(authRepository.currentUserId(), otherUser.getUserId()));
        chatroomModel.setLastMessage("");
        chatroomModel.setLastMessageSenderId("");
        chatroomModel.setOtherUserName(otherUser.getUsername());
        chatroomModel.setOtherUserProfilePic(otherUser.getProfilePic());

        Map<String, String> names = new HashMap<>();
        Map<String, String> pics = new HashMap<>();
        names.put(authRepository.currentUserId(), otherUser.getUsername());
        names.put(otherUser.getUserId(), currentUserModel.getUsername());
        pics.put(authRepository.currentUserId(), otherUser.getProfilePic());
        pics.put(otherUser.getUserId(), currentUserModel.getProfilePic());
        chatroomModel.setOtherUserNames(names);
        chatroomModel.setOtherUserProfilePics(pics);

        chatroomRepository.createChatroomSafely(chatroomModel, new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull Task<DocumentSnapshot> task) {
                if (!task.isSuccessful()) {
                    logFirestoreFailure("Failed to init chatroom", task.getException());
                    setLoadingProgress(false);
                    AndroidUtil.showToast(ChatActivity.this, R.string.failed_open_chat);
                    return;
                }
                // The repository may have selected an older room with the same
                // participants; every listener below must use that document id.
                chatroomId = chatroomModel.getChatroomId();
                isChatroomReady = true;
                if (sendMessageBtn != null) {
                    sendMessageBtn.setEnabled(true);
                }
                startMessageListener();
                startTypingObserver();
                restoreDraft();
                updateDisappearingMessagesUI();
            }
        });
    }

    void setupChatRecyclerView() {
        layoutManager = new LinearLayoutManager(this);
        layoutManager.setReverseLayout(true);
        recyclerView.setLayoutManager(layoutManager);
        slideUpPx = getResources().getDimensionPixelSize(R.dimen.spacing_2);
        liveAnimator = new LiveMessageAnimator(slideUpPx, MotionTokens.EASING_DECELERATE);
        if (Motion.enabled(this)) {
            recyclerView.setItemAnimator(liveAnimator);
        } else {
            recyclerView.setItemAnimator(new DefaultItemAnimator());
        }
        adapter = new ChatRecyclerAdapter(this, authRepository.currentUserId(), groupMode);
        adapter.setVoicePlaybackController(voiceController);
        // Message rows size to content, so fixed-size is intentionally not set here.
        recyclerView.setItemViewCacheSize(10);
        RecyclerView.RecycledViewPool pool = new RecyclerView.RecycledViewPool();
        recyclerView.setRecycledViewPool(pool);
        adapter.setupRecycledViewPool(pool);
        voiceController.setListener((messageId, playing, positionMs, durationMs) ->
                adapter.updateVoiceState(messageId, playing, positionMs, durationMs));
        adapter.setOnImageActionListener(new ChatRecyclerAdapter.OnImageActionListener() {
            @Override
            public void onImageClick(ImageMessage message) {
                openImageViewer(message);
            }

            @Override
            public void onCancelUpload(PendingImageMessage message) {
                cancelImageUpload(message);
            }

            @Override
            public void onRetryUpload(PendingImageMessage message) {
                retryImageUpload(message);
            }
        });
        adapter.setOnMessageActionListener((message, position) -> showMessageActions(message));
        adapter.setOnReplyClickListener(this::jumpToReplyTarget);
        adapter.setOnPollActionListener(new ChatRecyclerAdapter.OnPollActionListener() {
            @Override
            public void onPollOptionClick(DisplayMessage message, int optionIndex) {
                castPollVote(message, optionIndex);
            }

            @Override
            public void onPollVotersClick(DisplayMessage message) {
                showPollVoters(message);
            }
        });
        adapter.setOnEventActionListener(new ChatRecyclerAdapter.OnEventActionListener() {
            @Override
            public void onRsvpClick(DisplayMessage message, String status) {
                castEventRsvp(message, status);
            }

            @Override
            public void onAddToCalendarClick(DisplayMessage message) {
                addEventToCalendar(message);
            }
        });
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.RIGHT) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getBindingAdapterPosition();
                DisplayMessage target = adapter.messageAt(position);
                if (target != null) {
                    recyclerView.performHapticFeedback(
                            HapticFeedbackConstants.VIRTUAL_KEY,
                            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                    startReply(target);
                }
                if (position != RecyclerView.NO_POSITION) {
                    adapter.notifyItemChanged(position);
                }
            }

            @Override
            public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView recyclerView,
                                    @NonNull RecyclerView.ViewHolder viewHolder,
                                    float dX, float dY, int actionState,
                                    boolean isCurrentlyActive) {
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState,
                        isCurrentlyActive);
                if (actionState != ItemTouchHelper.ACTION_STATE_SWIPE || dX <= 0
                        || adapter.messageAt(viewHolder.getBindingAdapterPosition()) == null) {
                    return;
                }
                Drawable icon = ContextCompat.getDrawable(ChatActivity.this, R.drawable.ic_reply);
                if (icon == null) {
                    return;
                }
                TypedValue value = new TypedValue();
                getTheme().resolveAttribute(android.R.attr.colorControlNormal, value, true);
                DrawableCompat.setTint(icon, value.data);
                int size = getResources().getDimensionPixelSize(R.dimen.spacing_6);
                int left = viewHolder.itemView.getLeft()
                        + getResources().getDimensionPixelSize(R.dimen.spacing_4);
                int top = viewHolder.itemView.getTop()
                        + (viewHolder.itemView.getHeight() - size) / 2;
                icon.setBounds(left, top, left + size, top + size);
                icon.draw(c);
            }
        }).attachToRecyclerView(recyclerView);
        if (groupMode) {
            adapter.setMemberNames(groupMemberNames);
        }
        recyclerView.setAdapter(adapter);
        setLoadingProgress(true);

        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (shouldLoadOlderMessages()) {
                    loadOlderMessages();
                }
                updateScrollToBottomButton();
            }
        });

        scrollToBottomBtn = findViewById(R.id.scroll_to_bottom_btn);
        if (scrollToBottomBtn != null) {
            scrollToBottomBtn.setOnClickListener(v -> {
                if (layoutManager != null) {
                    layoutManager.scrollToPosition(0);
                }
            });
            updateScrollToBottomButton();
        }
    }

    private void updateScrollToBottomButton() {
        if (scrollToBottomBtn == null || !Motion.enabled(this)) {
            return;
        }
        boolean atBottom = isAtBottom();
        if (atBottom) {
            scrollToBottomBtn.animate()
                    .alpha(0f)
                    .translationY(slideUpPx)
                    .setDuration(MotionTokens.DURATION_NORMAL)
                    .setInterpolator(MotionTokens.EASING_DECELERATE)
                    .withEndAction(() -> scrollToBottomBtn.setVisibility(View.GONE))
                    .start();
        } else if (scrollToBottomBtn.getVisibility() != View.VISIBLE) {
            scrollToBottomBtn.setVisibility(View.VISIBLE);
            scrollToBottomBtn.setAlpha(0f);
            scrollToBottomBtn.setTranslationY(slideUpPx);
            scrollToBottomBtn.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(MotionTokens.DURATION_NORMAL)
                    .setInterpolator(MotionTokens.EASING_DECELERATE)
                    .start();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        blockedUsers.start(blocked -> refreshVisibleMessages());
        foregroundKey = groupMode
                ? ChatForegroundTracker.groupKey(groupId)
                : ChatForegroundTracker.chatKey(chatroomId);
        ChatForegroundTracker.set(foregroundKey);
        if (groupMode) {
            markGroupReadIfNeeded();
        }
        // Start only after metadata is ready so rules cannot reject the listener.
        if (!isChatroomReady) {
            return;
        }
        if (groupMode) {
            startGroupMessageListener();
            observeGroupDetails();
        } else {
            startMessageListener();
            startTypingObserver();
        }
    }

    @Override
    protected void onStop() {
        blockedUsers.stop();
        ChatForegroundTracker.clear(foregroundKey);
        stopMessageListener();
        if (groupDetailsListener != null) {
            groupDetailsListener.remove();
            groupDetailsListener = null;
        }
        if (!groupMode) {
            stopTypingObserver();
            updateMyTypingStatus(false);
        }
        super.onStop();
    }

    // ---------------- Typing indicators ----------------

    private static final long TYPING_EXPIRY_MS = 5000;
    private final Handler typingHandler = new Handler(Looper.getMainLooper());
    private Runnable typingRunnable;

    private void startTypingObserver() {
        if (groupMode || typingListener != null || chatroomId == null) {
            return;
        }
        String otherUid = otherUser == null ? null : otherUser.getUserId();
        if (otherUid != null) {
            otherTypingListener = chatroomRepository.observeOtherTyping(chatroomId, otherUid,
                    (typing, error) -> runOnUiThread(
                            () -> showTypingIndicator(Boolean.TRUE.equals(typing))));
            chatroomRepository.getOtherLastRead(chatroomId, otherUid, task ->
                    adapter.setOtherLastRead(task.isSuccessful() ? task.getResult() : null));
        }
        typingListener = chatroomRepository.observeChatroom(chatroomId, new EventListener<DocumentSnapshot>() {
            @Override
            public void onEvent(@NonNull DocumentSnapshot snapshot, @Nullable FirebaseFirestoreException error) {
                if (isDestroyed()) {
                    return;
                }
                Object clearedAtObj = snapshot == null ? null : snapshot.get("clearedAt");
                updateMyClearedAt(clearedAtObj instanceof Timestamp
                        ? (Timestamp) clearedAtObj : null);
            }
        });
    }

    private void stopTypingObserver() {
        if (typingListener != null) {
            typingListener.remove();
            typingListener = null;
        }
        if (otherTypingListener != null) {
            otherTypingListener.remove();
            otherTypingListener = null;
        }
    }

    private void showTypingIndicator(boolean isTyping) {
        if (typingIndicator == null) {
            return;
        }
        if (groupMode || otherUser == null || otherUser.getUsername() == null
                || !readReceiptsEnabled) {
            typingIndicator.setVisibility(View.GONE);
            return;
        }
        if (isTyping) {
            typingIndicator.setText(String.format(Locale.getDefault(),
                    "%s is typing…", otherUser.getUsername()));
        }
        typingIndicator.setVisibility(isTyping ? View.VISIBLE : View.GONE);
    }

    private String lastMarkedReadMessageId;
    private String lastMarkedGroupMessageId;

    /** Clears this user's unread counter and records a read receipt (once per new message). */
    private void markChatroomReadIfNeeded() {
        if (groupMode || messages.isEmpty() || chatroomId == null) {
            return;
        }
        ChatMessageModel newest = messages.get(0);
        String newestId = newest.getDocumentId();
        if (newestId != null && newestId.equals(lastMarkedReadMessageId)) {
            return;
        }
        lastMarkedReadMessageId = newestId;
        String currentUserId = authRepository.currentUserId();
        if (currentUserId != null) {
            chatroomRepository.resetUnreadCount(chatroomId, currentUserId, null);
            if (readReceiptsEnabled) {
                chatroomRepository.markChatRead(chatroomId, currentUserId, null);
            }
        }
    }

    /** Groups use a per-member lastRead key; writing it clears the Chats-list badge. */
    private void markGroupReadIfNeeded() {
        if (!groupMode || groupId == null || isDestroyed()) {
            return;
        }
        String newestId = groupMessageOrder.isEmpty() ? "" : groupMessageOrder.get(0);
        if (newestId.equals(lastMarkedGroupMessageId)) {
            return;
        }
        lastMarkedGroupMessageId = newestId;
        String currentUserId = authRepository.currentUserId();
        if (currentUserId != null && readReceiptsEnabled) {
            groupRepository.markGroupRead(groupId, currentUserId, null);
        }
    }

    /** Writes this user's typing status to the chatroom (debounced by 1s). */
    private void updateMyTypingStatus(boolean isTyping) {
        if (groupMode || chatroomId == null || authRepository.currentUserId() == null
                || !readReceiptsEnabled) {
            return;
        }
        chatroomRepository.setTyping(chatroomId, authRepository.currentUserId(), isTyping, null);
    }

    private void scheduleMyTypingStatusUpdate() {
        if (groupMode) {
            return;
        }
        if (typingRunnable == null) {
            typingRunnable = () -> {
                typingRunnable = null;
                updateMyTypingStatus(!messageInput.getText().toString().trim().isEmpty());
            };
        }
        typingHandler.removeCallbacks(typingRunnable);
        typingHandler.postDelayed(typingRunnable, 1000);
    }

    /** Logs the real exception class, Firestore code, message, and stack trace. */
    private void logFirestoreFailure(String operation, Throwable error) {
        if (error instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException firestoreError = (FirebaseFirestoreException) error;
            Log.e(TAG, operation + ": class=" + error.getClass().getName()
                    + ", code=" + firestoreError.getCode()
                    + ", message=" + error.getMessage(), error);
            return;
        }
        Log.e(TAG, operation + ": class="
                + (error == null ? "null" : error.getClass().getName())
                + ", message=" + (error == null ? "null" : error.getMessage()), error);
    }

    void startMessageListener() {
        if (messagesListener != null || isDestroyed()) {
            return;
        }
        messagesListener = messageRepository.observeMessages(chatroomId, new EventListener<QuerySnapshot>() {
            @Override
            public void onEvent(QuerySnapshot snapshots, FirebaseFirestoreException error) {
                if (isDestroyed()) {
                    return;
                }
                if (error != null) {
                    logFirestoreFailure("Failed to observe messages", error);
                    setLoadingProgress(false);
                    AndroidUtil.showToast(ChatActivity.this, R.string.failed_load_messages);
                    return;
                }
                if (snapshots == null) {
                    return;
                }
                applyInitialMessages(snapshots.getDocuments());
            }
        });
    }

    void stopMessageListener() {
        if (messagesListener != null) {
            messagesListener.remove();
            messagesListener = null;
        }
    }

    void startGroupMessageListener() {
        if (messagesListener != null || isDestroyed()) {
            return;
        }
        messagesListener = groupRepository.observeMessages(groupId, (snapshots, error) -> {
            if (isDestroyed()) {
                return;
            }
            if (error != null) {
                logFirestoreFailure("Failed to observe group messages", error);
                setLoadingProgress(false);
                AndroidUtil.showToast(this, R.string.failed_load_messages);
                return;
            }
            if (snapshots != null) {
                applyInitialGroupMessages(snapshots.getDocuments());
            }
        });
    }

    /** Pending server timestamps are ignored until Firestore resolves them. */
    private void updateMyClearedAt(Timestamp cutoff) {
        if (cutoff == null || (myClearedAt != null && myClearedAt.equals(cutoff))) {
            return;
        }
        myClearedAt = cutoff;
        refreshVisibleMessages();
    }

    /** Blocked senders and messages hidden by this user's clear cutoff stay in Firestore. */
    private <T extends DisplayMessage> List<T> visible(List<T> source) {
        Set<String> blocked = blockedUsers.snapshot();
        List<T> result = new ArrayList<>();
        for (T item : source) {
            boolean cleared = myClearedAt != null && item.getTimestamp() != null
                    && !item.getTimestamp().toDate().after(myClearedAt.toDate());
            if (!BlockedUsers.hides(item.getSenderId(), blocked) && !cleared) {
                result.add(item);
            }
        }
        return result;
    }

    private void refreshVisibleMessages() {
        if (adapter == null) {
            return;
        }
        adapter.setMessages(groupMode ? visible(groupMessages) : visible(messages));
        updatePinnedBar();
    }

    private void updatePinnedBar() {
        String pinnedId = currentGroup == null ? null : currentGroup.getPinnedMessageId();
        if (!groupMode || pinnedId == null || pinnedId.isEmpty()) {
            pinnedBar.setVisibility(View.GONE);
            return;
        }
        GroupMessageModel pinned = groupMessagesById.get(pinnedId);
        String preview = pinned == null || pinned.getDisplayText() == null
                ? getString(R.string.pinned_message_loading) : pinned.getDisplayText();
        if (preview.length() > 80) {
            preview = preview.substring(0, 80) + "…";
        }
        pinnedBar.setText(getString(R.string.pinned_message_prefix, preview));
        pinnedBar.setVisibility(View.VISIBLE);
    }

    private void updateDisappearingMessagesUI() {
        if (groupMode) {
            if (currentGroup != null && currentGroup.hasDisappearingMessagesEnabled()) {
                long disappearAfterSec = currentGroup.getDisappearAfterSecOrDefault();
                String displayText = getString(R.string.disappearing_turned_on, DisappearDurations.toDisplayString(disappearAfterSec));
                if (disappearingTimerIcon != null) {
                    disappearingTimerIcon.setVisibility(View.VISIBLE);
                }
                if (disappearingBanner != null && disappearingBannerText != null) {
                    disappearingBanner.setVisibility(View.VISIBLE);
                    disappearingBannerText.setText(displayText);
                }
            } else {
                if (disappearingTimerIcon != null) {
                    disappearingTimerIcon.setVisibility(View.GONE);
                }
                if (disappearingBanner != null) {
                    disappearingBanner.setVisibility(View.GONE);
                }
            }
        } else {
            if (chatroomModel != null && chatroomModel.hasDisappearingMessagesEnabled()) {
                long disappearAfterSec = chatroomModel.getDisappearAfterSecOrDefault();
                String displayText = getString(R.string.disappearing_turned_on, DisappearDurations.toDisplayString(disappearAfterSec));
                if (disappearingTimerIcon != null) {
                    disappearingTimerIcon.setVisibility(View.VISIBLE);
                }
                if (disappearingBanner != null && disappearingBannerText != null) {
                    disappearingBanner.setVisibility(View.VISIBLE);
                    disappearingBannerText.setText(displayText);
                }
            } else {
                if (disappearingTimerIcon != null) {
                    disappearingTimerIcon.setVisibility(View.GONE);
                }
                if (disappearingBanner != null) {
                    disappearingBanner.setVisibility(View.GONE);
                }
            }
        }
    }

    void applyInitialGroupMessages(List<DocumentSnapshot> currentPage) {
        if (currentPage == null) {
            return;
        }

        boolean wasAtBottom = isAtBottom();
        Set<String> pageIds = new HashSet<>();
        List<String> nextOrder = new ArrayList<>();

        for (DocumentSnapshot snapshot : currentPage) {
            String id = snapshot.getId();
            pageIds.add(id);
            groupMessagesById.put(id, GroupMessageModel.from(snapshot));
            groupMessageSnapshots.put(id, snapshot);
            nextOrder.add(id);
        }
        for (String id : groupMessageOrder) {
            if (!pageIds.contains(id) && groupMessagesById.containsKey(id)) {
                nextOrder.add(id);
            }
        }

        groupMessageOrder.clear();
        groupMessageOrder.addAll(nextOrder);
        groupMessages.clear();
        for (String id : groupMessageOrder) {
            groupMessages.add(groupMessagesById.get(id));
        }

        updateGroupOldestCursor();
        // Animate new live inserts only when the list was at the bottom and this is
        // not the first load. Change animations stay off in the animator.
        if (liveAnimator != null && hasLoadedInitialGroupMessages && wasAtBottom) {
            liveAnimator.setAnimateInserts(true);
        }
        refreshVisibleMessages();
        if (liveAnimator != null) {
            liveAnimator.setAnimateInserts(false);
        }
        setLoadingProgress(false);
        markGroupReadIfNeeded();

        if (!hasLoadedInitialGroupMessages) {
            hasLoadedInitialGroupMessages = true;
            recyclerView.scrollToPosition(0);
        } else if (wasAtBottom) {
            recyclerView.smoothScrollToPosition(0);
        }
        hasMoreGroupMessages = currentPage.size() == GroupRepository.PAGE_SIZE;
    }

    void applyInitialMessages(List<DocumentSnapshot> currentPage) {
        if (currentPage == null) {
            return;
        }
        boolean wasAtBottom = isAtBottom();
        List<DocumentSnapshot> page = new ArrayList<>(currentPage);
        // Parse snapshots off the main thread; apply results on the UI thread.
        messageExecutor.execute(() -> {
            List<ChatMessageModel> models = new ArrayList<>();
            for (DocumentSnapshot snapshot : page) {
                ChatMessageModel model = ChatMessageModel.from(snapshot);
                if (model != null) {
                    models.add(model);
                }
            }
            mainHandler.post(() -> applyInitialMessagesOnMain(page, models, wasAtBottom));
        });
    }

    private void applyInitialMessagesOnMain(List<DocumentSnapshot> page,
                                            List<ChatMessageModel> models,
                                            boolean wasAtBottom) {
        Map<String, ChatMessageModel> byId = new HashMap<>();
        for (ChatMessageModel model : models) {
            String id = model.getDocumentId();
            if (id != null) {
                byId.put(id, model);
            }
        }

        Set<String> currentPageIds = new HashSet<>();
        List<String> nextOrder = new ArrayList<>();

        for (DocumentSnapshot snapshot : page) {
            String id = snapshot.getId();
            currentPageIds.add(id);
            ChatMessageModel model = byId.get(id);
            if (model != null) {
                messagesById.put(id, model);
                messageSnapshots.put(id, snapshot);
                nextOrder.add(id);
            }
        }

        for (String id : messageOrder) {
            if (!currentPageIds.contains(id) && messagesById.containsKey(id)) {
                nextOrder.add(id);
            }
        }

        messageOrder.clear();
        messageOrder.addAll(nextOrder);
        messages.clear();
        for (String id : messageOrder) {
            ChatMessageModel model = messagesById.get(id);
            if (model != null) {
                messages.add(model);
            }
        }

        updateOldestCursor();
        // Animate new live inserts only when the list was at the bottom and this is
        // not the first load. Change animations stay off in the animator.
        if (liveAnimator != null && hasLoadedInitialMessages && wasAtBottom) {
            liveAnimator.setAnimateInserts(true);
        }
        refreshVisibleMessages();
        if (liveAnimator != null) {
            liveAnimator.setAnimateInserts(false);
        }
        setLoadingProgress(false);
        markChatroomReadIfNeeded();

        if (!hasLoadedInitialMessages) {
            hasLoadedInitialMessages = true;
            recyclerView.scrollToPosition(0);
        } else if (wasAtBottom) {
            recyclerView.smoothScrollToPosition(0);
        }
        // Search results come from the same recent page, so this overrides the
        // default "jump to newest" behaviour only when a target was selected.
        scrollToPendingMessageIfLoaded();
        hasMoreMessages = page.size() == MessageRepository.PAGE_SIZE;
    }

    /** Jump to the message selected in in-chat search (searches the current page). */
    private void scrollToPendingMessageIfLoaded() {
        if (pendingScrollMessageId == null || !hasLoadedInitialMessages || recyclerView == null) {
            return;
        }
        int position = adapter.adapterPositionForDocumentId(pendingScrollMessageId);
        if (position != RecyclerView.NO_POSITION) {
            recyclerView.scrollToPosition(position);
            pendingScrollMessageId = null;
        }
    }

    /** Applies older 1-to-1 messages parsed off the main thread. */
    private void applyOlderMessages(List<DocumentSnapshot> page,
                                    List<ChatMessageModel> additions,
                                    int firstVisible, int offset) {
        Map<String, DocumentSnapshot> byId = new HashMap<>();
        for (DocumentSnapshot snapshot : page) {
            byId.put(snapshot.getId(), snapshot);
        }
        List<ChatMessageModel> filtered = new ArrayList<>();
        for (ChatMessageModel model : additions) {
            String id = model.getDocumentId();
            if (id != null && !messagesById.containsKey(id)) {
                messagesById.put(id, model);
                DocumentSnapshot snapshot = byId.get(id);
                if (snapshot != null) {
                    messageSnapshots.put(id, snapshot);
                }
                messageOrder.add(id);
                filtered.add(model);
            }
        }
        if (!filtered.isEmpty()) {
            messages.addAll(filtered);
            adapter.addMessages(visible(filtered));
            if (firstVisible != RecyclerView.NO_POSITION) {
                layoutManager.scrollToPositionWithOffset(firstVisible, offset);
            }
        }
        oldestCursor = page.get(page.size() - 1);
        hasMoreMessages = page.size() == MessageRepository.PAGE_SIZE;
        isLoadingOlderMessages = false;
        setLoadingProgress(false);
    }

    /** Applies older group messages parsed off the main thread. */
    private void applyOlderGroupMessages(List<DocumentSnapshot> page,
                                         List<GroupMessageModel> additions,
                                         int firstVisible, int offset) {
        Map<String, DocumentSnapshot> byId = new HashMap<>();
        for (DocumentSnapshot snapshot : page) {
            byId.put(snapshot.getId(), snapshot);
        }
        List<GroupMessageModel> filtered = new ArrayList<>();
        for (GroupMessageModel model : additions) {
            String id = model.getDocumentId();
            if (id != null && !groupMessagesById.containsKey(id)) {
                groupMessagesById.put(id, model);
                DocumentSnapshot snapshot = byId.get(id);
                if (snapshot != null) {
                    groupMessageSnapshots.put(id, snapshot);
                }
                groupMessageOrder.add(id);
                filtered.add(model);
            }
        }
        if (!filtered.isEmpty()) {
            groupMessages.addAll(filtered);
            adapter.addMessages(visible(filtered));
            if (firstVisible != RecyclerView.NO_POSITION) {
                layoutManager.scrollToPositionWithOffset(firstVisible, offset);
            }
        }
        groupOldestCursor = page.get(page.size() - 1);
        hasMoreGroupMessages = page.size() == GroupRepository.PAGE_SIZE;
        isLoadingOlderGroupMessages = false;
        setLoadingProgress(false);
    }

    /** Jumps to a quote target, paging older messages until it is found or capped. */
    private void jumpToReplyTarget(String messageId) {
        if (messageId == null || adapter == null) {
            return;
        }
        int position = adapter.adapterPositionForDocumentId(messageId);
        if (position != RecyclerView.NO_POSITION) {
            recyclerView.scrollToPosition(position);
            return;
        }
        pendingReplyScrollMessageId = messageId;
        replyTargetPagesLoaded = 0;
        loadOlderForReply();
    }

    private void loadOlderForReply() {
        if (pendingReplyScrollMessageId == null || isLoadingReplyTarget || adapter == null) {
            return;
        }
        boolean hasMore = groupMode ? hasMoreGroupMessages : hasMoreMessages;
        DocumentSnapshot cursor = groupMode ? groupOldestCursor : oldestCursor;
        if (replyTargetPagesLoaded >= MAX_REPLY_PAGE_FETCHES || !hasMore || cursor == null) {
            replyTargetUnavailable();
            return;
        }
        isLoadingReplyTarget = true;
        replyTargetPagesLoaded++;
        if (groupMode) {
            groupRepository.loadMessagesBefore(groupId, cursor, task -> {
                isLoadingReplyTarget = false;
                if (isDestroyed() || pendingReplyScrollMessageId == null) {
                    return;
                }
                if (!task.isSuccessful() || task.getResult() == null || task.getResult().isEmpty()) {
                    replyTargetUnavailable();
                    return;
                }
                List<DocumentSnapshot> page = task.getResult().getDocuments();
                appendReplyPage(page);
                hasMoreGroupMessages = page.size() == GroupRepository.PAGE_SIZE;
                continueReplyTargetSearch();
            });
            return;
        }
        messageRepository.getMessagesBefore(chatroomId, cursor, task -> {
            isLoadingReplyTarget = false;
            if (isDestroyed() || pendingReplyScrollMessageId == null) {
                return;
            }
            if (!task.isSuccessful() || task.getResult() == null || task.getResult().isEmpty()) {
                replyTargetUnavailable();
                return;
            }
            List<DocumentSnapshot> page = task.getResult().getDocuments();
            appendReplyPage(page);
            hasMoreMessages = page.size() == MessageRepository.PAGE_SIZE;
            continueReplyTargetSearch();
        });
    }

    private void appendReplyPage(List<DocumentSnapshot> page) {
        if (groupMode) {
            for (DocumentSnapshot snapshot : page) {
                String id = snapshot.getId();
                if (!groupMessagesById.containsKey(id)) {
                    groupMessagesById.put(id, GroupMessageModel.from(snapshot));
                    groupMessageSnapshots.put(id, snapshot);
                    groupMessageOrder.add(id);
                    groupMessages.add(groupMessagesById.get(id));
                }
            }
            groupOldestCursor = page.get(page.size() - 1);
        } else {
            for (DocumentSnapshot snapshot : page) {
                String id = snapshot.getId();
                if (!messagesById.containsKey(id)) {
                    ChatMessageModel model = ChatMessageModel.from(snapshot);
                    messagesById.put(id, model);
                    messageSnapshots.put(id, snapshot);
                    messageOrder.add(id);
                    messages.add(model);
                }
            }
            oldestCursor = page.get(page.size() - 1);
        }
        refreshVisibleMessages();
    }

    private void continueReplyTargetSearch() {
        int position = adapter.adapterPositionForDocumentId(pendingReplyScrollMessageId);
        if (position != RecyclerView.NO_POSITION) {
            recyclerView.scrollToPosition(position);
            clearPendingReplyTarget();
            return;
        }
        boolean hasMore = groupMode ? hasMoreGroupMessages : hasMoreMessages;
        if (!hasMore) {
            replyTargetUnavailable();
            return;
        }
        loadOlderForReply();
    }

    private void replyTargetUnavailable() {
        AndroidUtil.showToast(this, R.string.original_message_unavailable);
        clearPendingReplyTarget();
    }

    boolean shouldLoadOlderMessages() {
        if (groupMode) {
            return shouldLoadOlderGroupMessages();
        }
        if (!hasLoadedInitialMessages || isLoadingOlderMessages || isLoadingReplyTarget
                || !hasMoreMessages || messageOrder.isEmpty()) {
            return false;
        }
        // Date separators are adapter rows too, so compare against adapter position count.
        int firstVisible = layoutManager.findLastVisibleItemPosition();
        return firstVisible >= adapter.getItemCount() - LOAD_MORE_THRESHOLD;
    }

    private boolean shouldLoadOlderGroupMessages() {
        if (!hasLoadedInitialGroupMessages || isLoadingOlderGroupMessages || isLoadingReplyTarget
                || !hasMoreGroupMessages || groupMessageOrder.isEmpty()) {
            return false;
        }
        int firstVisible = layoutManager.findLastVisibleItemPosition();
        return firstVisible >= adapter.getItemCount() - LOAD_MORE_THRESHOLD;
    }

    void loadOlderMessages() {
        if (groupMode) {
            loadOlderGroupMessages();
            return;
        }
        if (!shouldLoadOlderMessages() || oldestCursor == null) {
            return;
        }

        final int firstVisible = layoutManager.findLastVisibleItemPosition();
        final int offset;
        if (firstVisible != RecyclerView.NO_POSITION) {
            View firstVisibleView = layoutManager.findViewByPosition(firstVisible);
            offset = firstVisibleView == null ? 0 : firstVisibleView.getTop() - recyclerView.getPaddingTop();
        } else {
            offset = 0;
        }

        isLoadingOlderMessages = true;
        setLoadingProgress(true);

        messageRepository.getMessagesBefore(chatroomId, oldestCursor, new OnCompleteListener<QuerySnapshot>() {
            @Override
            public void onComplete(@NonNull Task<QuerySnapshot> task) {
                if (isDestroyed()) {
                    isLoadingOlderMessages = false;
                    return;
                }
                if (!task.isSuccessful()) {
                    isLoadingOlderMessages = false;
                    logFirestoreFailure("Failed to load older messages", task.getException());
                    AndroidUtil.showToast(ChatActivity.this, R.string.failed_load_older_messages);
                    setLoadingProgress(false);
                    return;
                }

                QuerySnapshot result = task.getResult();
                if (result == null || result.isEmpty()) {
                    isLoadingOlderMessages = false;
                    hasMoreMessages = false;
                    setLoadingProgress(false);
                    return;
                }

                List<DocumentSnapshot> page = result.getDocuments();
                // Parse snapshots off the main thread; apply on the UI thread.
                messageExecutor.execute(() -> {
                    List<ChatMessageModel> additions = new ArrayList<>();
                    for (DocumentSnapshot snapshot : page) {
                        String id = snapshot.getId();
                        ChatMessageModel model = ChatMessageModel.from(snapshot);
                        if (model != null) {
                            additions.add(model);
                        }
                    }
                    mainHandler.post(() -> applyOlderMessages(page, additions, firstVisible, offset));
                });
            }
        });
    }

    private void loadOlderGroupMessages() {
        if (!shouldLoadOlderGroupMessages() || groupOldestCursor == null) {
            return;
        }

        final int firstVisible = layoutManager.findLastVisibleItemPosition();
        final int offset;
        if (firstVisible != RecyclerView.NO_POSITION) {
            View view = layoutManager.findViewByPosition(firstVisible);
            offset = view == null ? 0 : view.getTop() - recyclerView.getPaddingTop();
        } else {
            offset = 0;
        }

        isLoadingOlderGroupMessages = true;
        setLoadingProgress(true);
        groupRepository.loadMessagesBefore(groupId, groupOldestCursor, task -> {
            if (isDestroyed()) {
                isLoadingOlderGroupMessages = false;
                return;
            }
            if (!task.isSuccessful()) {
                isLoadingOlderGroupMessages = false;
                logFirestoreFailure("Failed to load older group messages", task.getException());
                AndroidUtil.showToast(this, R.string.failed_load_older_messages);
                setLoadingProgress(false);
                return;
            }
            QuerySnapshot result = task.getResult();
            if (result == null || result.isEmpty()) {
                isLoadingOlderGroupMessages = false;
                hasMoreGroupMessages = false;
                setLoadingProgress(false);
                return;
            }

            List<DocumentSnapshot> page = result.getDocuments();
            // Parse snapshots off the main thread; apply on the UI thread.
            messageExecutor.execute(() -> {
                List<GroupMessageModel> additions = new ArrayList<>();
                for (DocumentSnapshot snapshot : page) {
                    String id = snapshot.getId();
                    GroupMessageModel model = GroupMessageModel.from(snapshot);
                    if (model != null) {
                        additions.add(model);
                    }
                }
                mainHandler.post(() -> applyOlderGroupMessages(page, additions, firstVisible, offset));
            });
        });
    }

    void updateOldestCursor() {
        if (groupMode) {
            updateGroupOldestCursor();
            return;
        }
        oldestCursor = null;
        if (!messageOrder.isEmpty()) {
            oldestCursor = messageSnapshots.get(messageOrder.get(messageOrder.size() - 1));
        }
    }

    private void updateGroupOldestCursor() {
        groupOldestCursor = null;
        if (!groupMessageOrder.isEmpty()) {
            groupOldestCursor = groupMessageSnapshots.get(
                    groupMessageOrder.get(groupMessageOrder.size() - 1));
        }
    }

    boolean isAtBottom() {
        return layoutManager.findFirstVisibleItemPosition() == 0;
    }

    void setLoadingProgress(boolean visible) {
        if (loadingProgress != null && !isDestroyed()) {
            loadingProgress.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    // ---------------- Message actions (long press) ----------------

    private void showMessageActions(DisplayMessage model) {
        if (model == null || model.getDocumentId() == null || model.isSystem()
                || model.isDeleted()) {
            return;
        }
        boolean mine = Objects.equals(model.getSenderId(), authRepository.currentUserId());
        boolean text = model instanceof ChatMessageModel && !((ChatMessageModel) model).isImage();
        boolean pending = model instanceof PendingImageMessage;
        boolean canDelete = mine && !pending && MessageTombstone.canDelete(model.getTimestamp());
        List<String> options = new ArrayList<>();
        // reply, react, forward, copy, edit, delete, report, clear, pin, star, info; -1 means absent.
        final int[] indices = {-1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1};
        indices[0] = options.size();
        options.add(getString(R.string.reply_to_message));
        if (model.getReactions() != null) {
            indices[1] = options.size();
            options.add(getString(R.string.react_to_message));
        }
        if (!pending) {
            indices[2] = options.size();
            options.add(getString(R.string.forward));
        }
        if (text) {
            indices[3] = options.size();
            options.add(getString(R.string.copy));
        }
        if (mine && text) {
            indices[4] = options.size();
            options.add(getString(R.string.edit_message));
        }
        if (canDelete) {
            indices[5] = options.size();
            options.add(getString(R.string.delete));
        }
        if (!mine) {
            indices[6] = options.size();
            options.add(getString(R.string.report_action));
        }
        indices[7] = options.size();
        options.add(getString(R.string.clear_chat));
        boolean pinned = currentGroup != null
                && model.getDocumentId().equals(currentGroup.getPinnedMessageId());
        if (groupMode && amIAdmin) {
            indices[8] = options.size();
            options.add(getString(pinned ? R.string.unpin_message : R.string.pin_message));
        }
        indices[9] = options.size();
        options.add(starredLabel(model));
        if (mine) {
            indices[10] = options.size();
            options.add(getString(R.string.message_info));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.message_actions)
                .setItems(options.toArray(new String[0]), (dialog, which) -> {
                    if (which == indices[0]) {
                        startReply(model);
                    } else if (which == indices[1]) {
                        showReactionPicker(model);
                    } else if (which == indices[2]) {
                        showForwardPicker(model);
                    } else if (which == indices[3]) {
                        copyMessage(model);
                    } else if (which == indices[4]) {
                        showEditMessageDialog((ChatMessageModel) model);
                    } else if (which == indices[5]) {
                        confirmDeleteMessage(model);
                    } else if (which == indices[6]) {
                        showReportForMessage(model);
                    } else if (which == indices[7]) {
                        confirmClearChat();
                    } else if (which == indices[8]) {
                        togglePinnedMessage(model, !pinned);
                    } else if (which == indices[9]) {
                        toggleStar(model);
                    } else if (which == indices[10]) {
                        showMessageInfo(model);
                    }
                })
                .show();
    }

    private String starredLabel(DisplayMessage model) {
        return getString(R.string.star);
    }

    private void toggleStar(DisplayMessage model) {
        if (model.getDocumentId() == null) {
            return;
        }
        String conversationId = groupMode ? groupId : chatroomId;
        if (conversationId == null) {
            return;
        }
        String kind = groupMode ? StarredMessage.KIND_GROUP : StarredMessage.KIND_CHATROOM;
        String senderName = model.getSenderName() != null ? model.getSenderName() : "";
        String type = model instanceof ChatMessageModel
                ? ((ChatMessageModel) model).getType() : "text";
        String preview = StarredMessage.previewFor(model);
        starredRepository.isStarred(conversationId, model.getDocumentId())
                .addOnCompleteListener(task -> {
                    boolean already = task.isSuccessful() && task.getResult() != null
                            && task.getResult();
                    if (already) {
                        starredRepository.unstar(conversationId, model.getDocumentId())
                                .addOnFailureListener(e -> Log.e(TAG,
                                        "Failed to unstar message", e));
                    } else {
                        starredRepository.star(conversationId, kind, model.getDocumentId(),
                                model.getSenderId(), senderName, type, preview,
                                model.getTimestamp())
                                .addOnFailureListener(e -> Log.e(TAG,
                                        "Failed to star message", e));
                    }
                });
    }

    private void showMessageInfo(DisplayMessage model) {
        if (model == null || model.getDocumentId() == null) {
            return;
        }
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_message_info, null);
        dialog.setContentView(view);

        TextView sentAt = view.findViewById(R.id.info_sent_at);
        TextView seenAt = view.findViewById(R.id.info_seen_at);
        RecyclerView readByRecycler = view.findViewById(R.id.info_read_by_recycler);
        TextView notReadYet = view.findViewById(R.id.info_not_read_yet);
        TextView notShown = view.findViewById(R.id.info_not_shown);

        Timestamp timestamp = model.getTimestamp();
        if (timestamp != null) {
            sentAt.setText(getString(R.string.sent_at, TimeFormatUtils.formatTime(timestamp)));
        } else {
            sentAt.setText(getString(R.string.sent_at, getString(R.string.unknown)));
        }

        if (groupMode) {
            // Group: show Read by list
            seenAt.setVisibility(View.GONE);
            loadGroupReadInfo(model, readByRecycler, notReadYet);
        } else {
            // 1-to-1: show seen time
            readByRecycler.setVisibility(View.GONE);
            loadChatroomSeenTime(model, seenAt);
        }

        dialog.show();
    }

    private String otherUserId(List<String> userIds) {
        if (userIds == null || userIds.size() != 2 || authRepository.currentUserId() == null) {
            return null;
        }
        String myUid = authRepository.currentUserId();
        if (Objects.equals(userIds.get(0), myUid)) {
            return userIds.get(1);
        }
        if (Objects.equals(userIds.get(1), myUid)) {
            return userIds.get(0);
        }
        return null;
    }

    private void loadChatroomSeenTime(DisplayMessage model, TextView seenAt) {
        if (chatroomModel == null || chatroomModel.getLastRead() == null) {
            seenAt.setText(getString(R.string.seen_at, getString(R.string.unknown)));
            return;
        }
        String otherUserId = otherUserId(chatroomModel.getUserIds());
        if (otherUserId == null) {
            seenAt.setText(getString(R.string.seen_at, getString(R.string.unknown)));
            return;
        }
        Timestamp lastRead = chatroomModel.getLastRead().get(otherUserId);
        if (lastRead != null && model.getTimestamp() != null
                && lastRead.toDate().getTime() >= model.getTimestamp().toDate().getTime()) {
            seenAt.setText(getString(R.string.seen_at, TimeFormatUtils.formatTime(lastRead)));
        } else {
            seenAt.setText(getString(R.string.seen_at, getString(R.string.not_read_yet)));
        }
    }

    private void loadGroupReadInfo(DisplayMessage model, RecyclerView recyclerView,
                                   TextView notReadYet) {
        if (currentGroup == null || currentGroup.getLastRead() == null
                || currentGroup.getMembers() == null) {
            return;
        }
        Map<String, Timestamp> lastReadMap = currentGroup.getLastRead();
        List<String> members = currentGroup.getMembers();
        String currentUserId = authRepository.currentUserId();

        // Check if read receipts are enabled for current user
        new PrivacySettingsRepository().getMine().addOnCompleteListener(task -> {
            PrivacySettings privacy = task.isSuccessful() && task.getResult() != null
                    ? task.getResult() : PrivacySettings.defaults();
            boolean readReceiptsEnabled = privacy.isReadReceipts();

            List<ReadByEntry> readEntries = new ArrayList<>();
            List<String> notReadYetList = new ArrayList<>();

            for (String memberId : members) {
                if (memberId.equals(currentUserId)) {
                    continue; // Skip self
                }
                Timestamp lastRead = lastReadMap.get(memberId);
                if (lastRead != null && model.getTimestamp() != null
                        && lastRead.toDate().getTime() >= model.getTimestamp().toDate().getTime()) {
                    readEntries.add(new ReadByEntry(memberId, lastRead, true));
                } else {
                    notReadYetList.add(memberId);
                }
            }

            List<ReadByEntry> readList = new ArrayList<>();
            List<String> notReadList = new ArrayList<>();
            for (ReadByEntry entry : readEntries) {
                if (entry.isRead) {
                    readList.add(entry);
                } else {
                    notReadList.add(entry.memberId);
                }
            }

            ReadByAdapter adapter = new ReadByAdapter(readList, memberId -> openContactInfoForMember(memberId));
            LinearLayoutManager lm = new LinearLayoutManager(this);
            recyclerView.setLayoutManager(lm);
            recyclerView.setAdapter(adapter);

            if (readList.isEmpty()) {
                notReadYet.setVisibility(View.VISIBLE);
            } else {
                notReadYet.setVisibility(View.GONE);
            }
        });
    }

    /** Simple entry for read-by list. */
    private static class ReadByEntry {
        final String memberId;
        final Timestamp lastRead;
        final boolean isRead;

        ReadByEntry(String memberId, Timestamp lastRead, boolean isRead) {
            this.memberId = memberId;
            this.lastRead = lastRead;
            this.isRead = isRead;
        }
    }

    /** Adapter for read-by list. */
    private static class ReadByAdapter extends RecyclerView.Adapter<ReadByAdapter.ViewHolder> {
        private final List<ReadByEntry> items;
        private final Consumer<String> onClick;

        ReadByAdapter(List<ReadByEntry> items, Consumer<String> onClick) {
            this.items = items;
            this.onClick = onClick;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(android.R.layout.simple_list_item_2, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            ReadByEntry entry = items.get(position);
            holder.bind(entry);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            ViewHolder(@NonNull View itemView) {
                super(itemView);
                itemView.setOnClickListener(v -> {
                    int pos = getBindingAdapterPosition();
                    if (pos != RecyclerView.NO_POSITION && onClick != null) {
                        onClick.accept(items.get(pos).memberId);
                    }
                });
            }

            void bind(ReadByEntry entry) {
                ((TextView) itemView.findViewById(android.R.id.text1))
                        .setText(entry.memberId);
                ((TextView) itemView.findViewById(android.R.id.text2))
                        .setText(TimeFormatUtils.formatTime(entry.lastRead));
            }
        }
    }

    private void togglePinnedMessage(DisplayMessage model, boolean pin) {
        if (!groupMode || !amIAdmin || model.getDocumentId() == null) {
            return;
        }
        groupRepository.setPinnedMessage(groupId, pin ? model.getDocumentId() : null, task -> {
            if (!task.isSuccessful()) {
                Log.e(TAG, "Failed to update pinned message", task.getException());
                AndroidUtil.showToast(this, R.string.group_action_failed);
            }
        });
    }

    private void startReply(DisplayMessage model) {
        if (model == null || model.getDocumentId() == null || model.isSystem()
                || model.isDeleted()) {
            return;
        }
        String type = ReplyPreviews.type(model);
        if (type == null) {
            return;
        }
        String senderName = replySenderName(model);
        if (senderName != null && senderName.length() > ReplyTo.MAX_SENDER_NAME_LENGTH) {
            senderName = senderName.substring(0, ReplyTo.MAX_SENDER_NAME_LENGTH);
        }
        ReplyTo candidate = new ReplyTo(model.getDocumentId(), model.getSenderId(), senderName,
                ReplyPreviews.preview(model, getString(R.string.reply_preview_photo),
                        getString(R.string.reply_preview_voice),
                        getString(R.string.message_deleted)), type);
        ReplyTo parsed = ReplyTo.from(candidate.toMap());
        if (parsed == null || replyBar == null) {
            return;
        }
        replyTarget = parsed;
        replySender.setText(parsed.getSenderName());
        replyPreview.setText(parsed.getPreview());
        showReplyBar();
        clearPendingReplyTarget();
        messageInput.requestFocus();
    }

    private void showReactionPicker(DisplayMessage model) {
        String userId = authRepository.currentUserId();
        if (model == null || model.isSystem() || model.isDeleted()
                || model.getDocumentId() == null
                || userId == null || userId.isEmpty()
                || (groupMode && groupId == null) || (!groupMode && chatroomId == null)) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.react_to_message)
                .setItems(Reactions.EMOJIS, (dialog, which) -> {
                    String emoji = Reactions.EMOJIS[which];
                    String next = Reactions.toggle(model.getReactions(), userId, emoji).get(userId);
                    OnCompleteListener<Void> callback = task -> {
                        if (!task.isSuccessful()) {
                            logFirestoreFailure("Failed to update reaction", task.getException());
                            AndroidUtil.showToast(this, R.string.failed_reaction);
                        }
                    };
                    if (groupMode) {
                        groupRepository.updateReaction(groupId, model.getDocumentId(),
                                userId, next, callback);
                    } else {
                        messageRepository.updateReaction(chatroomId, model.getDocumentId(),
                                userId, next, callback);
                    }
                })
                .show();
    }

    private void showForwardPicker(DisplayMessage model) {
        String uid = authRepository.currentUserId();
        if (model == null || model.isDeleted()) {
            return;
        }
        if (uid == null || uid.isEmpty()) {
            AndroidUtil.showToast(this, R.string.not_signed_in);
            return;
        }
        Tasks.whenAllSuccess(
                chatroomRepository.getChatroomsByUser(uid).get(),
                groupRepository.getGroupsForUser(uid).get())
                .addOnSuccessListener(results -> {
                    List<ChatroomModel> rooms = new ArrayList<>();
                    for (DocumentSnapshot snapshot : ((QuerySnapshot) results.get(0)).getDocuments()) {
                        rooms.add(ChatroomModel.from(snapshot));
                    }
                    List<GroupModel> groups = new ArrayList<>();
                    for (DocumentSnapshot snapshot : ((QuerySnapshot) results.get(1)).getDocuments()) {
                        groups.add(GroupModel.from(snapshot));
                    }
                    List<ChatListEntry> targets = ChatListMerger.merge(rooms, groups);
                    if (targets.isEmpty()) {
                        AndroidUtil.showToast(this, R.string.failed_forward);
                        return;
                    }
                    showForwardDialog(model, targets, uid);
                })
                .addOnFailureListener(error -> {
                    logFirestoreFailure("Failed to load forward targets", error);
                    AndroidUtil.showToast(this, R.string.failed_forward);
                });
    }

    private void showForwardDialog(DisplayMessage model, List<ChatListEntry> targets, String uid) {
        int count = Math.min(FORWARD_TARGET_LIMIT, targets.size());
        String[] labels = new String[count];
        boolean[] checked = new boolean[count];
        List<String> targetIds = new ArrayList<>();
        Map<String, ChatListEntry> byId = new HashMap<>();
        ForwardTargets selected = new ForwardTargets();
        for (int i = 0; i < count; i++) {
            ChatListEntry target = targets.get(i);
            targetIds.add(target.getId());
            byId.put(target.getId(), target);
            labels[i] = forwardTargetLabel(target, uid);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.forward_to)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                    ChatListEntry target = byId.get(targetIds.get(which));
                    if (isChecked && !selected.add(target.getId())) {
                        ((AlertDialog) dialog).getListView().setItemChecked(which, false);
                        AndroidUtil.showToast(this, R.string.forward_limit);
                    } else if (!isChecked) {
                        selected.remove(target.getId());
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.forward, (dialog, which) -> {
                    if (selected.size() == 0) {
                        return;
                    }
                    List<ChatListEntry> chosen = new ArrayList<>();
                    for (String id : selected.ids()) {
                        chosen.add(byId.get(id));
                    }
                    sendForward(model, chosen, uid);
                })
                .show();
    }

    private String forwardTargetLabel(ChatListEntry target, String uid) {
        if (target.isGroup()) {
            String name = target.getGroup().getName();
            return name == null || name.trim().isEmpty() ? target.getId() : name;
        }
        String name = target.getChatroom().getOtherUserName(uid);
        if (name == null || name.trim().isEmpty()) {
            name = target.getChatroom().getOtherUserName();
        }
        return name == null || name.trim().isEmpty() ? target.getId() : name;
    }

    private void sendForward(DisplayMessage model, List<ChatListEntry> targets, String uid) {
        boolean image = model instanceof ImageMessage && ((ImageMessage) model).isImage();
        String text = model.getDisplayText();
        if (!image && (text == null || text.trim().isEmpty())) {
            return;
        }
        String senderName = myUserName == null || myUserName.trim().isEmpty()
                ? getString(R.string.group_default_name) : myUserName;
        List<Task<Void>> writes = new ArrayList<>();
        for (ChatListEntry target : targets) {
            writes.add(image
                    ? forwardImage((ImageMessage) model, target, uid, senderName)
                    : forwardText(text, target, uid, senderName));
        }
        Tasks.whenAll(writes)
                .addOnSuccessListener(ignored ->
                        AndroidUtil.showToast(this, R.string.message_forwarded))
                .addOnFailureListener(error -> {
                    logFirestoreFailure("Failed to forward message", error);
                    AndroidUtil.showToast(this, R.string.failed_forward);
                });
    }

    private Task<Void> forwardText(String text, ChatListEntry target,
                                   String uid, String senderName) {
        TaskCompletionSource<Void> result = new TaskCompletionSource<>();
        OnCompleteListener<DocumentReference> written = task -> {
            if (task.isSuccessful()) {
                result.setResult(null);
            } else {
                result.setException(task.getException());
            }
        };
        if (target.isGroup()) {
            groupRepository.sendMessage(target.getId(), uid, senderName, text, null, true, written);
        } else {
            chatroomRepository.getChatroom(target.getId(), task -> {
                if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                    chatroomRepository.updateChatroomAfterMessage(
                            ChatroomModel.from(task.getResult()), text, uid, null);
                }
                messageRepository.sendMessageWithServerTimestamp(
                        target.getId(), text, uid, null, true, written);
            });
        }
        return result.getTask();
    }

    private Task<Void> forwardImage(ImageMessage image, ChatListEntry target,
                                    String uid, String senderName) {
        TaskCompletionSource<Void> result = new TaskCompletionSource<>();
        String conversationId = target.getId();
        String messageId = UUID.randomUUID().toString().replace("-", "");
        String fullPath = ImageMessageFactory.fullPath(conversationId, messageId);
        String thumbPath = ImageMessageFactory.thumbPath(conversationId, messageId);
        StorageReference storage = FirebaseStorage.getInstance().getReference();
        Tasks.whenAllSuccess(
                storage.child(image.getStoragePath()).getBytes(MAX_IMAGE_BYTES),
                storage.child(image.getThumbPath()).getBytes(MAX_IMAGE_BYTES))
                .addOnSuccessListener(bytes -> {
                    List<?> blobs = (List<?>) bytes;
                    imageUploader.upload(fullPath, thumbPath, (byte[]) blobs.get(0),
                            (byte[]) blobs.get(1), uid, new ChatImageUploader.Callback() {
                                @Override
                                public void onProgress(int percent) {
                                }

                                @Override
                                public void onSuccess() {
                                    writeForwardedImage(image, target, conversationId, messageId,
                                            uid, senderName, result);
                                }

                                @Override
                                public void onFailure(Exception error) {
                                    result.setException(error);
                                }
                            });
                })
                .addOnFailureListener(result::setException);
        return result.getTask();
    }

    private void writeForwardedImage(ImageMessage image, ChatListEntry target,
                                     String conversationId, String messageId,
                                     String uid, String senderName,
                                     TaskCompletionSource<Void> result) {
        Map<String, Object> data = target.isGroup()
                ? ImageMessageFactory.groupMessageMap(uid, senderName, conversationId, messageId,
                        image.getImageWidth(), image.getImageHeight(), image.getCaption(),
                        FieldValue.serverTimestamp(), null, true)
                : ImageMessageFactory.chatMessageMap(uid, conversationId, messageId,
                        image.getImageWidth(), image.getImageHeight(), image.getCaption(),
                        FieldValue.serverTimestamp(), null, true);
        OnCompleteListener<Void> written = task -> {
            if (!task.isSuccessful()) {
                result.setException(task.getException());
                return;
            }
            if (target.isGroup()) {
                result.setResult(null);
                return;
            }
            chatroomRepository.getChatroom(conversationId, read -> {
                if (read.isSuccessful() && read.getResult() != null && read.getResult().exists()) {
                    chatroomRepository.updateChatroomAfterMessage(
                            ChatroomModel.from(read.getResult()),
                            getString(R.string.photo), uid, null);
                }
                result.setResult(null);
            });
        };
        if (target.isGroup()) {
            groupRepository.sendImageMessage(conversationId, messageId, uid, senderName,
                    getString(R.string.photo), data, written);
        } else {
            messageRepository.sendImageMessage(conversationId, messageId, data, written);
        }
    }

    private String replySenderName(DisplayMessage model) {
        if (Objects.equals(model.getSenderId(), authRepository.currentUserId())) {
            return myUserName == null || myUserName.trim().isEmpty()
                    ? getString(R.string.group_default_name) : myUserName;
        }
        if (groupMode && model.getSenderName() != null && !model.getSenderName().trim().isEmpty()) {
            return model.getSenderName();
        }
        if (!groupMode && otherUser != null && otherUser.getUsername() != null
                && !otherUser.getUsername().trim().isEmpty()) {
            return otherUser.getUsername();
        }
        return model.getSenderId();
    }

    private void clearReply() {
        replyTarget = null;
        hideReplyBar();
    }

    private String draftConversationId() {
        return groupMode ? groupId : chatroomId;
    }

    private void restoreDraft() {
        String id = draftConversationId();
        if (id == null || messageInput == null) {
            return;
        }
        String draft = DraftPrefs.getDraft(this, id);
        if (draft != null && !draft.isEmpty()) {
            messageInput.setText(draft);
            messageInput.setSelection(draft.length());
        }
    }

    private void saveDraftIfNeeded(String text) {
        String id = draftConversationId();
        if (id == null) {
            return;
        }
        if (text == null || text.isEmpty()) {
            DraftPrefs.clearDraft(this, id);
            return;
        }
        DraftPrefs.saveDraft(this, id, text);
    }

    private void clearDraft() {
        String id = draftConversationId();
        if (id == null) {
            return;
        }
        DraftPrefs.clearDraft(this, id);
    }

    private void showReplyBar() {
        if (replyBar == null) {
            return;
        }
        if (!Motion.enabled(this)) {
            replyBar.setVisibility(View.VISIBLE);
            return;
        }
        replyBar.setVisibility(View.VISIBLE);
        replyBar.setAlpha(0f);
        replyBar.setTranslationY(slideUpPx);
        replyBar.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(MotionTokens.DURATION_NORMAL)
                .setInterpolator(MotionTokens.EASING_DECELERATE)
                .start();
    }

    private void hideReplyBar() {
        if (replyBar == null) {
            return;
        }
        if (!Motion.enabled(this)) {
            replyBar.setVisibility(View.GONE);
            return;
        }
        replyBar.animate()
                .alpha(0f)
                .translationY(slideUpPx)
                .setDuration(MotionTokens.DURATION_NORMAL)
                .setInterpolator(MotionTokens.EASING_DECELERATE)
                .withEndAction(() -> replyBar.setVisibility(View.GONE))
                .start();
    }

    private void clearPendingReplyTarget() {
        pendingReplyScrollMessageId = null;
        isLoadingReplyTarget = false;
        replyTargetPagesLoaded = 0;
    }

    private void showReportForMessage(DisplayMessage model) {
        String reported = groupMode
                ? model.getSenderId()
                : (otherUser == null ? null : otherUser.getUserId());
        if (reported == null) {
            return;
        }
        String name = groupMode
                ? groupMemberNames.getOrDefault(reported, reported)
                : (otherUser.getUsername() == null ? reported : otherUser.getUsername());
        String text = model.getDisplayText();
        if (text != null && text.isEmpty()) {
            text = null;
        }
        SafetyDialogs.showReportDialog(this, reportRepository, blockedUsers, reported,
                name, chatroomId, groupId, model.getDocumentId(), text);
    }

    private void copyMessage(DisplayMessage model) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("message", model.getDisplayText()));
            AndroidUtil.showToast(this, R.string.message_copied);
        }
    }

    private void showEditMessageDialog(ChatMessageModel model) {
        EditText input = new EditText(this);
        input.setText(model.getMessage());
        input.setSelection(input.getText().length());
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, padding / 2);

        new AlertDialog.Builder(this)
                .setTitle(R.string.edit_message)
                .setView(input)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    String updated = input.getText().toString().trim();
                    if (updated.isEmpty()) {
                        AndroidUtil.showToast(this, R.string.empty_message);
                        return;
                    }
                    if (updated.length() > MAX_MESSAGE_LENGTH) {
                        AndroidUtil.showToast(this, R.string.message_too_long);
                        return;
                    }
                    if (updated.equals(model.getMessage())) {
                        return;
                    }
                    messageRepository.editMessage(chatroomId, model.getDocumentId(), updated, task -> {
                        if (!task.isSuccessful()) {
                            Log.e(TAG, "Failed to edit message", task.getException());
                            AndroidUtil.showToast(this, R.string.failed_edit_message);
                            return;
                        }
                        if (isNewestMessage(model)) {
                            chatroomRepository.updateLastMessageText(chatroomId, updated, null);
                        }
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmDeleteMessage(DisplayMessage model) {
        String senderId = authRepository.currentUserId();
        if (model == null || model.getDocumentId() == null || senderId == null
                || !senderId.equals(model.getSenderId())
                || !MessageTombstone.canDelete(model.getTimestamp())) {
            return;
        }
        OnCompleteListener<Void> callback = task -> {
            if (!task.isSuccessful()) {
                Log.e(TAG, "Failed to delete message", task.getException());
                AndroidUtil.showToast(this, R.string.failed_delete_message);
                return;
            }
            String deletedText = getString(R.string.message_deleted);
            if (groupMode) {
                if (isNewestGroupMessage(model)) {
                    groupRepository.updateLastMessageText(groupId, senderId,
                            model.getSenderName(), deletedText, null);
                }
            } else if (isNewestMessage(model)) {
                chatroomRepository.updateLastMessageText(chatroomId, deletedText, null);
            }
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_message_title)
                .setMessage(R.string.delete_message_message)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    if (groupMode) {
                        groupRepository.tombstoneMessage(groupId, model.getDocumentId(),
                                senderId, callback);
                    } else {
                        messageRepository.tombstoneMessage(chatroomId, model.getDocumentId(),
                                senderId, callback);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmClearChat() {
        String userId = authRepository.currentUserId();
        if (userId == null || (groupMode ? groupId == null : chatroomId == null)) {
            AndroidUtil.showToast(this, R.string.not_signed_in);
            return;
        }
        OnCompleteListener<Void> callback = task -> {
            if (!task.isSuccessful()) {
                Log.e(TAG, "Failed to clear chat", task.getException());
                AndroidUtil.showToast(this, R.string.failed_clear_chat);
                return;
            }
            AndroidUtil.showToast(this, R.string.chat_cleared);
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.clear_chat)
                .setMessage(R.string.clear_chat_message)
                .setPositiveButton(R.string.clear, (dialog, which) -> {
                    if (groupMode) {
                        groupRepository.clearForUser(groupId, userId, callback);
                    } else {
                        chatroomRepository.clearForUser(chatroomId, userId, callback);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private boolean isNewestMessage(DisplayMessage model) {
        return !messages.isEmpty()
                && Objects.equals(messages.get(0).getDocumentId(), model.getDocumentId());
    }

    private boolean isNewestGroupMessage(DisplayMessage model) {
        return !groupMessages.isEmpty()
                && Objects.equals(groupMessages.get(0).getDocumentId(), model.getDocumentId());
    }

    /**
     * Sender-only previewing: fetch off the UI thread and hand the bounded map to
     * the caller. A disabled flag, an absent URL or any fetch failure sends plain text.
     */
    private void withLinkPreview(String text, Consumer<Map<String, Object>> send) {
        if (!generateLinkPreviews || LinkPreviewFetcher.extractFirstUrl(text) == null) {
            send.accept(null);
            return;
        }
        linkExecutor.execute(() -> {
            LinkPreviewFetcher.LinkPreview preview = LinkPreviewFetcher.fetch(text);
            Map<String, Object> map = preview == null ? null : preview.toMap();
            runOnUiThread(() -> send.accept(map));
        });
    }

    private boolean onRecordTouch(View view, MotionEvent event) {
        if (voiceRecorder.isRecording()) {
            if (event.getAction() == MotionEvent.ACTION_MOVE) {
                if (Float.isNaN(recordStartX)) {
                    recordStartX = event.getX();
                }
                float dx = event.getX() - recordStartX;
                recordingCancelled = dx < -dpToPx(80);
                recordingBar.setTranslationX(recordingCancelled ? Math.min(dx, 0) : 0);
                recordingHint.setText(recordingCancelled
                        ? R.string.release_to_cancel : R.string.slide_to_cancel);
            } else if (event.getAction() == MotionEvent.ACTION_UP
                    || event.getAction() == MotionEvent.ACTION_CANCEL) {
                finishVoiceRecording(recordingCancelled
                        || event.getAction() == MotionEvent.ACTION_CANCEL);
            }
            return true;
        }
        if (event.getAction() != MotionEvent.ACTION_DOWN) {
            return true;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startVoiceRecording(event.getX());
        } else if (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            new AlertDialog.Builder(this)
                    .setMessage(R.string.record_audio_permission_required)
                    .setPositiveButton(android.R.string.ok,
                            (dialog, which) -> requestRecordAudio.launch(Manifest.permission.RECORD_AUDIO))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else {
            requestRecordAudio.launch(Manifest.permission.RECORD_AUDIO);
        }
        return true;
    }

    private float dpToPx(float dp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                getResources().getDisplayMetrics());
    }

    private void startVoiceRecording(float startX) {
        voiceFile = new File(getCacheDir(), "voice_" + UUID.randomUUID() + ".m4a");
        try {
            voiceRecorder.start(voiceFile);
            recordStartX = startX;
            recordingCancelled = false;
            recordingBar.setTranslationX(0);
            recordingBar.setVisibility(View.VISIBLE);
            recordingTime.setText(R.string.voice_zero_duration);
            recordingHint.setText(R.string.slide_to_cancel);
            voiceHandler.post(voiceTicker);
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Voice recording failed to start", error);
            voiceFile = null;
            AndroidUtil.showToast(this, R.string.voice_upload_failed);
        }
    }

    private void finishVoiceRecording(boolean cancelled) {
        voiceHandler.removeCallbacks(voiceTicker);
        long duration = cancelled ? 0 : voiceRecorder.finish();
        if (cancelled) {
            voiceRecorder.abandon();
        }
        recordingBar.setVisibility(View.GONE);
        recordingBar.setTranslationX(0);
        File file = voiceFile;
        voiceFile = null;
        if (file == null) {
            return;
        }
        if (cancelled) {
            file.delete();
            return;
        }
        if (duration < VoiceRecorder.MIN_DURATION_MS) {
            file.delete();
            AndroidUtil.showToast(this, R.string.voice_too_short);
            return;
        }
        sendVoiceMessage(file, duration);
    }

    /** Read and upload off the UI thread, then store only the deterministic path. */
    private void sendVoiceMessage(File file, long durationMs) {
        String senderId = authRepository.currentUserId();
        String conversationId = groupMode ? groupId : chatroomId;
        if (senderId == null || conversationId == null) {
            file.delete();
            AndroidUtil.showToast(this, R.string.chat_not_ready);
            return;
        }
        String messageId = UUID.randomUUID().toString();
        String storagePath = "chatMedia/" + conversationId + "/" + messageId + ".m4a";
        imageExecutor.execute(() -> {
            byte[] audio;
            try {
                if (file.length() >= 3L * 1024 * 1024) {
                    throw new IOException("Voice clip exceeds upload limit");
                }
                audio = Files.readAllBytes(file.toPath());
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Voice clip could not be read", error);
                file.delete();
                runOnUiThread(() -> AndroidUtil.showToast(this, R.string.voice_upload_failed));
                return;
            }
            file.delete();
            voiceUploader.upload(storagePath, senderId, audio, new VoiceUploader.Callback() {
                @Override
                public void onProgress(int percent) {
                }

                @Override
                public void onSuccess() {
                    runOnUiThread(() -> writeVoiceMessage(messageId, senderId, storagePath,
                            durationMs));
                }

                @Override
                public void onFailure(Exception error) {
                    Log.w(TAG, "Voice upload failed", error);
                    runOnUiThread(() -> AndroidUtil.showToast(ChatActivity.this,
                            R.string.voice_upload_failed));
                }
            });
        });
    }

    private void writeVoiceMessage(String messageId, String senderId, String storagePath,
                                   long durationMs) {
        if (groupMode) {
            String senderName = myUserName == null || myUserName.trim().isEmpty()
                    ? getString(R.string.group_default_name) : myUserName;
            groupRepository.sendVoiceMessage(groupId, messageId, senderId, senderName,
                    storagePath, durationMs, task -> {
                        if (!task.isSuccessful()) {
                            AndroidUtil.showToast(this, R.string.voice_upload_failed);
                        }
                    });
        } else {
            chatroomRepository.updateChatroomAfterMessage(chatroomModel,
                    getString(R.string.voice_message), senderId, "voice", durationMs,
                    task -> {
                        if (!task.isSuccessful()) {
                            Log.e(TAG, "Failed to update chatroom metadata", task.getException());
                        }
                    });
            messageRepository.sendVoiceMessage(chatroomId, messageId, senderId, storagePath,
                    durationMs, null, task -> {
                        if (!task.isSuccessful()) {
                            AndroidUtil.showToast(this, R.string.voice_upload_failed);
                        }
                    });
        }
    }

    void sendMessageToUser(String message) {
        if (groupMode) {
            sendGroupMessage(message);
            return;
        }
        if (isSendingMessage) {
            return;
        }
        String trimmed = message != null ? message.trim() : "";
        if (trimmed.isEmpty()) {
            AndroidUtil.showToast(this, R.string.empty_message);
            return;
        }
        if (trimmed.length() > MAX_MESSAGE_LENGTH) {
            AndroidUtil.showToast(this, R.string.message_too_long);
            return;
        }
        if (authRepository.currentUserId() == null) {
            AndroidUtil.showToast(this, R.string.not_signed_in);
            return;
        }
        if (!isChatroomReady) {
            AndroidUtil.showToast(this, R.string.chat_not_ready);
            return;
        }
        if (chatroomId == null) {
            AndroidUtil.showToast(this, R.string.chat_not_ready);
            return;
        }

        isSendingMessage = true;
        String currentUserId = authRepository.currentUserId();
        Map<String, Object> reply = replyTarget == null ? null : replyTarget.toMap();

        withLinkPreview(trimmed, preview -> {
            chatroomRepository.updateChatroomAfterMessage(chatroomModel, trimmed, currentUserId,
                    new OnCompleteListener<Void>() {
                        @Override
                        public void onComplete(@NonNull Task<Void> task) {
                            if (!task.isSuccessful()) {
                                Log.e(TAG, "Failed to update chatroom metadata", task.getException());
                                AndroidUtil.showToast(ChatActivity.this, R.string.failed_update_chat);
                            }
                        }
                    });

            messageRepository.sendMessageWithServerTimestamp(chatroomId, trimmed, currentUserId,
                    reply, false, preview, chatroomModel != null ? chatroomModel.getDisappearAfterSecOrDefault() : 0L, new OnCompleteListener<DocumentReference>() {
                        @Override
                        public void onComplete(@NonNull Task<DocumentReference> task) {
                            isSendingMessage = false;
                            if (task.isSuccessful()) {
                                messageInput.setText("");
                                clearReply();
                                clearDraft();
                                updateMyTypingStatus(false);
                            } else {
                                AndroidUtil.showToast(ChatActivity.this, R.string.failed_send_message);
                            }
                        }
                    });
        });
    }

    /** Sends a group text message and refreshes the group preview in one batch. */
    void sendGroupMessage(String message) {
        if (isSendingMessage) {
            return;
        }
        String trimmed = message == null ? "" : message.trim();
        if (trimmed.isEmpty()) {
            AndroidUtil.showToast(this, R.string.empty_message);
            return;
        }
        if (trimmed.length() > MAX_MESSAGE_LENGTH) {
            AndroidUtil.showToast(this, R.string.message_too_long);
            return;
        }
        String myUid = authRepository.currentUserId();
        if (myUid == null) {
            AndroidUtil.showToast(this, R.string.not_signed_in);
            return;
        }
        if (!isChatroomReady || groupId == null) {
            AndroidUtil.showToast(this, R.string.chat_not_ready);
            return;
        }

        isSendingMessage = true;
        String senderName = myUserName == null || myUserName.trim().isEmpty()
                ? getString(R.string.group_default_name) : myUserName;
        Map<String, Object> reply = replyTarget == null ? null : replyTarget.toMap();
        withLinkPreview(trimmed, preview ->
                groupRepository.sendMessage(groupId, myUid, senderName, trimmed,
                        reply, false, preview, task -> {
                            isSendingMessage = false;
                            if (task.isSuccessful()) {
                                messageInput.setText("");
                                clearReply();
                            } else {
                                Log.e(TAG, "Failed to send group message", task.getException());
                                AndroidUtil.showToast(this, R.string.failed_send_message);
                            }
                        }));
    }

    // ---------------- Group polls ----------------

    private void addPollOptionInput(LinearLayout container, List<EditText> inputs, Button addButton) {
        EditText input = new EditText(this);
        input.setHint(getString(R.string.poll_option_hint, inputs.size() + 1));
        input.setSingleLine(true);
        input.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(GroupModel.MAX_POLL_OPTION_LENGTH)
        });
        inputs.add(input);
        container.addView(input);
        addButton.setEnabled(inputs.size() < GroupModel.MAX_POLL_OPTIONS);
    }

    private void showPollComposer() {
        if (!groupMode || groupId == null) {
            return;
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_poll_composer, null);
        EditText question = view.findViewById(R.id.poll_question_input);
        question.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(GroupModel.MAX_POLL_QUESTION_LENGTH)
        });
        LinearLayout optionInputsBox = view.findViewById(R.id.poll_option_inputs);
        List<EditText> optionInputs = new ArrayList<>();
        Button addOption = view.findViewById(R.id.poll_add_option_btn);
        addPollOptionInput(optionInputsBox, optionInputs, addOption);
        addPollOptionInput(optionInputsBox, optionInputs, addOption);
        addOption.setOnClickListener(v -> addPollOptionInput(optionInputsBox, optionInputs, addOption));
        CheckBox multiChoice = view.findViewById(R.id.poll_multi_choice);
        CheckBox anonymous = view.findViewById(R.id.poll_anonymous);
        Spinner deadline = view.findViewById(R.id.poll_deadline_spinner);

        new AlertDialog.Builder(this)
                .setTitle(R.string.create_poll)
                .setView(view)
                .setPositiveButton(R.string.send_message, (dialog, which) -> {
                    String text = question.getText().toString().trim();
                    List<String> options = new ArrayList<>();
                    for (EditText input : optionInputs) {
                        options.add(input.getText().toString().trim());
                    }
                    long hours = deadline.getSelectedItemPosition() == 1 ? 1
                            : deadline.getSelectedItemPosition() == 2 ? 24
                            : deadline.getSelectedItemPosition() == 3 ? 24 * 7 : 0;
                    Long closesAtMillis = hours > 0
                            ? System.currentTimeMillis() + hours * 60 * 60 * 1000 : null;
                    try {
                        GroupModel.validatePoll(text, options);
                    } catch (IllegalArgumentException e) {
                        AndroidUtil.showToast(this, R.string.poll_invalid);
                        return;
                    }
                    String uid = authRepository.currentUserId();
                    if (uid == null) {
                        AndroidUtil.showToast(this, R.string.not_signed_in);
                        return;
                    }
                    String senderName = myUserName == null || myUserName.trim().isEmpty()
                            ? getString(R.string.group_default_name) : myUserName;
                    groupRepository.sendPoll(groupId, UUID.randomUUID().toString(), uid,
                            senderName, text, options, multiChoice.isChecked(),
                            anonymous.isChecked(), closesAtMillis, task -> {
                                if (!task.isSuccessful()) {
                                    Log.e(TAG, "Failed to send poll", task.getException());
                                    AndroidUtil.showToast(this, R.string.failed_send_message);
                                }
                            });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void castPollVote(DisplayMessage message, int optionIndex) {
        if (!(message instanceof GroupMessageModel)) {
            return;
        }
        GroupMessageModel poll = (GroupMessageModel) message;
        String uid = authRepository.currentUserId();
        if (uid == null) {
            return;
        }
        Timestamp closesAt = poll.getPollClosesAt();
        if (closesAt != null
                && closesAt.toDate().getTime() <= System.currentTimeMillis()) {
            AndroidUtil.showToast(this, R.string.poll_closed_notice);
            return;
        }
        List<Integer> mine = poll.getPollVotes().get(uid);
        List<Integer> next = poll.isPollMultiChoice()
                ? PollTally.toggleMulti(mine, optionIndex, poll.getPollOptions().size())
                : PollTally.toggleSingle(mine, optionIndex);
        groupRepository.votePoll(groupId, poll.getDocumentId(), uid, next)
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to save poll vote", e);
                    AndroidUtil.showToast(this, R.string.poll_vote_failed);
                });
    }

    private void showPollVoters(DisplayMessage message) {
        if (message == null || message.isPollAnonymous()) {
            return;
        }
        String myUid = authRepository.currentUserId();
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, List<Integer>> entry : message.getPollVotes().entrySet()) {
            if (entry.getValue() == null || entry.getValue().isEmpty()) {
                continue;
            }
            String uid = entry.getKey();
            names.add(uid.equals(myUid) ? getString(R.string.group_you)
                    : groupMemberNames.getOrDefault(uid, uid));
        }
        if (names.isEmpty()) {
            names.add(getString(R.string.poll_no_voters));
        }
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names));
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        sheet.getWindow().setWindowAnimations(R.style.DialogAnimation_EasyChat);
        sheet.setContentView(list);
        sheet.show();
    }

    // ---------------- Group events ----------------

    private void showEventComposer() {
        if (!groupMode || groupId == null) {
            return;
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_event_composer, null);
        EditText titleInput = view.findViewById(R.id.event_title_input);
        titleInput.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(GroupModel.MAX_EVENT_TITLE_LENGTH)
        });
        EditText locationInput = view.findViewById(R.id.event_location_input);
        locationInput.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(GroupModel.MAX_EVENT_LOCATION_LENGTH)
        });
        EditText noteInput = view.findViewById(R.id.event_note_input);
        noteInput.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(GroupModel.MAX_EVENT_NOTE_LENGTH)
        });
        CheckBox addEnd = view.findViewById(R.id.event_add_end);
        LinearLayout endBox = view.findViewById(R.id.event_end_box);
        addEnd.setOnCheckedChangeListener((button, checked) ->
                endBox.setVisibility(checked ? View.VISIBLE : View.GONE));
        Button startDate = view.findViewById(R.id.event_start_date_btn);
        Button startTime = view.findViewById(R.id.event_start_time_btn);
        Button endDate = view.findViewById(R.id.event_end_date_btn);
        Button endTime = view.findViewById(R.id.event_end_time_btn);

        Calendar start = Calendar.getInstance();
        start.add(Calendar.HOUR_OF_DAY, 1);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        Calendar end = (Calendar) start.clone();
        end.add(Calendar.HOUR_OF_DAY, 1);
        SimpleDateFormat dayFormat = new SimpleDateFormat("EEE, d MMM", Locale.getDefault());
        SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
        Runnable refresh = () -> {
            startDate.setText(getString(R.string.event_start_date, dayFormat.format(start.getTime())));
            startTime.setText(getString(R.string.event_start_time, clockFormat.format(start.getTime())));
            endDate.setText(getString(R.string.event_end_date, dayFormat.format(end.getTime())));
            endTime.setText(getString(R.string.event_end_time, clockFormat.format(end.getTime())));
        };
        refresh.run();

        startDate.setOnClickListener(v -> new DatePickerDialog(this, (picker, year, month, day) -> {
            start.set(year, month, day);
            refresh.run();
        }, start.get(Calendar.YEAR), start.get(Calendar.MONTH),
                start.get(Calendar.DAY_OF_MONTH)).show());
        startTime.setOnClickListener(v -> new TimePickerDialog(this, (picker, hour, minute) -> {
            start.set(Calendar.HOUR_OF_DAY, hour);
            start.set(Calendar.MINUTE, minute);
            refresh.run();
        }, start.get(Calendar.HOUR_OF_DAY), start.get(Calendar.MINUTE), true).show());
        endDate.setOnClickListener(v -> new DatePickerDialog(this, (picker, year, month, day) -> {
            end.set(year, month, day);
            refresh.run();
        }, end.get(Calendar.YEAR), end.get(Calendar.MONTH),
                end.get(Calendar.DAY_OF_MONTH)).show());
        endTime.setOnClickListener(v -> new TimePickerDialog(this, (picker, hour, minute) -> {
            end.set(Calendar.HOUR_OF_DAY, hour);
            end.set(Calendar.MINUTE, minute);
            refresh.run();
        }, end.get(Calendar.HOUR_OF_DAY), end.get(Calendar.MINUTE), true).show());

        new AlertDialog.Builder(this)
                .setTitle(R.string.create_event)
                .setView(view)
                .setPositiveButton(R.string.send_message, (dialog, which) -> {
                    String title = titleInput.getText().toString().trim();
                    String location = locationInput.getText().toString().trim();
                    String note = noteInput.getText().toString().trim();
                    Long startMillis = start.getTimeInMillis();
                    Long endMillis = addEnd.isChecked() ? end.getTimeInMillis() : null;
                    try {
                        GroupModel.validateEvent(title, startMillis, endMillis, location, note);
                    } catch (IllegalArgumentException e) {
                        AndroidUtil.showToast(this, R.string.event_invalid);
                        return;
                    }
                    String uid = authRepository.currentUserId();
                    if (uid == null) {
                        AndroidUtil.showToast(this, R.string.not_signed_in);
                        return;
                    }
                    String senderName = myUserName == null || myUserName.trim().isEmpty()
                            ? getString(R.string.group_default_name) : myUserName;
                    groupRepository.sendEvent(groupId, UUID.randomUUID().toString(), uid,
                            senderName, title, startMillis, endMillis, location, note, task -> {
                                if (!task.isSuccessful()) {
                                    Log.e(TAG, "Failed to send event", task.getException());
                                    AndroidUtil.showToast(this, R.string.failed_send_message);
                                }
                            });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void castEventRsvp(DisplayMessage message, String status) {
        if (!(message instanceof GroupMessageModel)) {
            return;
        }
        String uid = authRepository.currentUserId();
        if (uid == null) {
            return;
        }
        Map<String, String> rsvp = message.getEventRsvp();
        String next = status.equals(rsvp == null ? null : rsvp.get(uid)) ? null : status;
        groupRepository.updateRsvp(groupId, message.getDocumentId(), uid, next)
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to save RSVP", e);
                    AndroidUtil.showToast(this, R.string.event_rsvp_failed);
                });
    }

    private void addEventToCalendar(DisplayMessage message) {
        if (message.getEventStartAt() == null) {
            return;
        }
        long startMillis = message.getEventStartAt().toDate().getTime();
        long endMillis = message.getEventEndAt() == null
                ? startMillis + 60 * 60 * 1000 : message.getEventEndAt().toDate().getTime();
        Intent intent = new Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                .putExtra(CalendarContract.Events.TITLE, message.getEventTitle())
                .putExtra(CalendarContract.Events.EVENT_LOCATION, message.getEventLocation())
                .putExtra(CalendarContract.Events.DESCRIPTION, message.getEventNote());
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            AndroidUtil.showToast(this, R.string.event_calendar_unavailable);
        }
    }

    // ---------------- Image messages ----------------

    private void showImageCaptionDialog(Uri uri) {
        EditText captionInput = new EditText(this);
        captionInput.setHint(R.string.caption_optional);
        captionInput.setMaxLines(3);
        captionInput.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(ImageMessageFactory.MAX_CAPTION_LENGTH)
        });
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        captionInput.setPadding(padding, padding / 2, padding, padding / 2);

        new AlertDialog.Builder(this)
                .setTitle(R.string.attach_photo)
                .setView(captionInput)
                .setPositiveButton(R.string.send_message, (dialog, which) ->
                        startImageUpload(uri, captionInput.getText().toString()))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void startImageUpload(Uri uri, String caption) {
        String myUid = authRepository.currentUserId();
        if (myUid == null) {
            AndroidUtil.showToast(this, R.string.not_signed_in);
            return;
        }
        String conversationId = groupMode ? groupId : chatroomId;
        if (conversationId == null || !isChatroomReady) {
            AndroidUtil.showToast(this, R.string.chat_not_ready);
            return;
        }

        String messageId = UUID.randomUUID().toString().replace("-", "");
        String senderName = groupMode && myUserName != null && !myUserName.trim().isEmpty()
                ? myUserName : getString(R.string.group_default_name);
        String trimmedCaption = caption == null ? null : caption.trim();
        PendingImageMessage pending = new PendingImageMessage(messageId, conversationId,
                myUid, senderName, uri.toString(), 4, 3,
                trimmedCaption == null || trimmedCaption.isEmpty() ? null : trimmedCaption,
                Timestamp.now());
        pending.setReplyTo(replyTarget);
        clearReply();
        pendingImages.put(messageId, pending);
        adapter.addOrUpdatePendingImage(pending);
        prepareImage(pending);
    }

    private void prepareImage(PendingImageMessage pending) {
        String messageId = pending.getDocumentId();
        imageExecutor.execute(() -> {
            try {
                ChatImageCompressor.Result result = ChatImageCompressor.compress(
                        getApplicationContext(), Uri.parse(pending.getLocalImageUri()));
                compressedImages.put(messageId, result);
                runOnUiThread(() -> {
                    if (isDestroyed() || !pendingImages.containsKey(messageId)) {
                        return;
                    }
                    pending.setDimensions(result.width, result.height);
                    adapter.addOrUpdatePendingImage(pending);
                    uploadImage(pending);
                });
            } catch (Exception error) {
                Log.e(TAG, "Failed to compress chat image", error);
                runOnUiThread(() -> {
                    if (!isDestroyed()) {
                        int message = error instanceof ChatImageCompressor.TooLargeException
                                ? R.string.image_too_large : R.string.image_upload_failed;
                        AndroidUtil.showToast(this, message);
                    }
                    removePendingImage(messageId);
                });
            }
        });
    }

    private void uploadImage(PendingImageMessage pending) {
        ChatImageCompressor.Result result = compressedImages.get(pending.getDocumentId());
        if (result == null || isDestroyed()) {
            return;
        }
        pending.setUploading(true);
        pending.setFailed(false);
        pending.setProgress(0);
        adapter.addOrUpdatePendingImage(pending);

        imageUploader.upload(pending.getStoragePath(), pending.getThumbPath(),
                result.full, result.thumbnail, pending.getSenderId(),
                new ChatImageUploader.Callback() {
                    @Override
                    public void onProgress(int percent) {
                        if (!isDestroyed()) {
                            adapter.updatePendingProgress(pending.getDocumentId(), percent);
                        }
                    }

                    @Override
                    public void onSuccess() {
                        if (!isDestroyed()) {
                            writeImageMessage(pending);
                        }
                    }

                    @Override
                    public void onFailure(Exception error) {
                        Log.e(TAG, "Chat image upload failed", error);
                        if (!isDestroyed()) {
                            pending.setUploading(false);
                            pending.setFailed(true);
                            adapter.addOrUpdatePendingImage(pending);
                            AndroidUtil.showToast(ChatActivity.this, R.string.image_upload_failed);
                        }
                    }
                });
    }

    private void writeImageMessage(PendingImageMessage pending) {
        String messageId = pending.getDocumentId();
        Map<String, Object> replyTo = pending.getReplyTo() == null
                ? null : pending.getReplyTo().toMap();
        Map<String, Object> data = groupMode
                ? ImageMessageFactory.groupMessageMap(pending.getSenderId(), pending.getSenderName(),
                        groupId, messageId, pending.getImageWidth(), pending.getImageHeight(),
                        pending.getCaption(), FieldValue.serverTimestamp(), replyTo)
                : ImageMessageFactory.chatMessageMap(pending.getSenderId(), chatroomId, messageId,
                        pending.getImageWidth(), pending.getImageHeight(), pending.getCaption(),
                        FieldValue.serverTimestamp(), replyTo);

        if (groupMode) {
            groupRepository.sendImageMessage(groupId, messageId, pending.getSenderId(),
                    pending.getSenderName(), getString(R.string.photo), data, task -> {
                        if (task.isSuccessful()) {
                            finishImage(messageId);
                        } else {
                            Log.e(TAG, "Failed to send group image", task.getException());
                            markImageFailed(pending);
                        }
                    });
            return;
        }

        messageRepository.sendImageMessage(chatroomId, messageId, data, task -> {
            if (!task.isSuccessful()) {
                Log.e(TAG, "Failed to send image message", task.getException());
                markImageFailed(pending);
                return;
            }
            chatroomRepository.updateChatroomAfterMessage(chatroomModel,
                    getString(R.string.photo), pending.getSenderId(), null);
            finishImage(messageId);
        });
    }

    private void markImageFailed(PendingImageMessage pending) {
        if (isDestroyed() || !pendingImages.containsKey(pending.getDocumentId())) {
            return;
        }
        pending.setUploading(false);
        pending.setFailed(true);
        adapter.addOrUpdatePendingImage(pending);
        AndroidUtil.showToast(this, R.string.failed_send_message);
    }

    private void finishImage(String messageId) {
        ChatImageUrlResolver.invalidate(
                ImageMessageFactory.fullPath(groupMode ? groupId : chatroomId, messageId));
        ChatImageUrlResolver.invalidate(
                ImageMessageFactory.thumbPath(groupMode ? groupId : chatroomId, messageId));
        removePendingImage(messageId);
    }

    private void removePendingImage(String messageId) {
        pendingImages.remove(messageId);
        compressedImages.remove(messageId);
        if (adapter != null && !isDestroyed()) {
            adapter.removePendingImage(messageId);
        }
    }

    private void cancelImageUpload(PendingImageMessage pending) {
        imageUploader.cancel(pending.getStoragePath());
        removePendingImage(pending.getDocumentId());
    }

    private void retryImageUpload(PendingImageMessage pending) {
        if (!compressedImages.containsKey(pending.getDocumentId())) {
            prepareImage(pending);
        } else {
            uploadImage(pending);
        }
    }

    private void openImageViewer(ImageMessage message) {
        if (message.isUploading()) {
            return;
        }
        Intent intent = new Intent(this, ImageViewerActivity.class);
        intent.putExtra(ImageViewerActivity.EXTRA_STORAGE_PATH, message.getStoragePath());
        if (message instanceof PendingImageMessage && message.getLocalImageUri() != null) {
            intent.putExtra(ImageViewerActivity.EXTRA_LOCAL_URI, message.getLocalImageUri());
        }
        startActivity(intent);
    }

    @Override
    protected void onPause() {
        super.onPause();
        voiceController.stop();
    }

    @Override
    protected void onDestroy() {
        imageUploader.cancelAll();
        imageExecutor.shutdownNow();
        linkExecutor.shutdownNow();
        voiceHandler.removeCallbacks(voiceTicker);
        voiceRecorder.abandon();
        voiceUploader.cancelAll();
        voiceController.release();
        stopMessageListener();
        if (groupDetailsListener != null) {
            groupDetailsListener.remove();
            groupDetailsListener = null;
        }
        super.onDestroy();
    }
}
