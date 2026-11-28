package com.chatterbox.easychat;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.ChatRecyclerAdapter;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupMessageModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.ChatroomRepository;
import com.chatterbox.easychat.repository.GroupRepository;
import com.chatterbox.easychat.repository.MessageRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.ChatForegroundTracker;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

// NOTE: firebase-messaging has no client-side down-to-device send API; pushes are
// sent via Cloud Functions / Firebase Admin SDK (see COMPLETE_APP_AUDIT recommendations).

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class ChatActivity extends BaseActivity {

    private static final int LOAD_MORE_THRESHOLD = 5;
    private static final int MAX_MESSAGE_LENGTH = 5000;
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

    EditText messageInput;
    ImageButton sendMessageBtn;
    ImageButton backBtn;
    ImageButton groupInfoBtn;
    ActivityResultLauncher<Intent> groupInfoLauncher;
    TextView otherUsername;
    TextView otherLastSeenText;
    TextView typingIndicator;
    RecyclerView recyclerView;
    ProgressBar loadingProgress;
    ImageView imageView;
    LinearLayoutManager layoutManager;
    ListenerRegistration messagesListener;
    ListenerRegistration typingListener;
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
    private String pendingScrollMessageId;

    private final List<GroupMessageModel> groupMessages = new ArrayList<>();
    private final Map<String, GroupMessageModel> groupMessagesById = new HashMap<>();
    private final Map<String, DocumentSnapshot> groupMessageSnapshots = new HashMap<>();
    private final List<String> groupMessageOrder = new ArrayList<>();
    private DocumentSnapshot groupOldestCursor;
    private boolean isLoadingOlderGroupMessages;
    private boolean hasMoreGroupMessages = true;
    private boolean hasLoadedInitialGroupMessages;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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

        if (groupMode) {
            String name = getIntent().getStringExtra(EXTRA_GROUP_NAME);
            otherUsername.setText(name == null || name.isEmpty()
                    ? getString(R.string.group_default_name) : name);
            otherLastSeenText.setVisibility(View.GONE);
            imageView.setImageResource(R.drawable.ic_group);
            imageView.setScaleType(ImageView.ScaleType.CENTER);
            groupRepository = new GroupRepository();
            setupChatRecyclerView();
            initGroupChat(currentUserId);
        } else {
            otherUsername.setText(otherUser.getUsername());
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
        String statusReply = groupMode ? null : getIntent().getStringExtra(EXTRA_STATUS_REPLY);
        if (statusReply != null && !statusReply.isEmpty()) {
            // Set before the TextWatcher is attached so the quoted reply does not
            // emit a typing update on open.
            messageInput.setText(statusReply);
            messageInput.setSelection(messageInput.getText().length());
        }
        sendMessageBtn = findViewById(R.id.message_send_btn);
        sendMessageBtn.setEnabled(false);
        backBtn = findViewById(R.id.back_btn);
        groupInfoBtn = findViewById(R.id.group_info_btn);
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

        messageInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                scheduleMyTypingStatusUpdate();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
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
                isChatroomReady = true;
                sendMessageBtn.setEnabled(true);
                startGroupMessageListener();
                observeGroupDetails();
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
                    String myUid = authRepository.currentUserId();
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
        new UserRepository().getUser(otherUserId, new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull Task<DocumentSnapshot> task) {
                if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                    return;
                }
                UserModel other = task.getResult().toObject(UserModel.class);
                if (other != null) {
                    String status = UserRepository.formatLastSeen(other);
                    if (otherLastSeenText != null && status != null) {
                        otherLastSeenText.setText(status);
                        otherLastSeenText.setVisibility(View.VISIBLE);
                    }
                }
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
            }
        });
    }

    void setupChatRecyclerView() {
        layoutManager = new LinearLayoutManager(this);
        layoutManager.setReverseLayout(true);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setItemAnimator(new DefaultItemAnimator());
        adapter = new ChatRecyclerAdapter(this, authRepository.currentUserId(), groupMode);
        if (!groupMode) {
            adapter.setOnMessageActionListener((message, position) -> showMessageActions(message));
        } else {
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
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        foregroundKey = groupMode
                ? ChatForegroundTracker.groupKey(groupId)
                : ChatForegroundTracker.chatKey(chatroomId);
        ChatForegroundTracker.set(foregroundKey);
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
        typingListener = chatroomRepository.observeChatroom(chatroomId, new EventListener<DocumentSnapshot>() {
            @Override
            public void onEvent(@NonNull DocumentSnapshot snapshot, @Nullable FirebaseFirestoreException error) {
                if (isDestroyed()) {
                    return;
                }
                updateTypingIndicator(snapshot);
                updateOtherReadReceipt(snapshot);
            }
        });
    }

    private void stopTypingObserver() {
        if (typingListener != null) {
            typingListener.remove();
            typingListener = null;
        }
    }

    private void updateTypingIndicator(DocumentSnapshot snapshot) {
        if (groupMode || typingIndicator == null || otherUser == null || otherUser.getUsername() == null) {
            return;
        }
        boolean isTyping = false;
        if (snapshot != null && snapshot.exists()) {
            Object typingObj = snapshot.get("typing");
            if (typingObj instanceof Map) {
                Object ts = ((Map<?, ?>) typingObj).get(otherUser.getUserId());
                if (ts instanceof Timestamp && System.currentTimeMillis() - ((Timestamp) ts).toDate().getTime() < TYPING_EXPIRY_MS) {
                    isTyping = true;
                }
            }
        }
        if (isTyping) {
            typingIndicator.setText(String.format(Locale.getDefault(), "%s is typing…", otherUser.getUsername()));
        }
        typingIndicator.setVisibility(isTyping ? View.VISIBLE : View.GONE);
    }

    /** Passes the other participant's read timestamp to the adapter ("Seen" label). */
    private void updateOtherReadReceipt(DocumentSnapshot snapshot) {
        if (groupMode || adapter == null || otherUser == null) {
            return;
        }
        Timestamp otherLastRead = null;
        if (snapshot != null && snapshot.exists()) {
            Object lastReadObj = snapshot.get("lastRead");
            if (lastReadObj instanceof Map) {
                Object value = ((Map<?, ?>) lastReadObj).get(otherUser.getUserId());
                if (value instanceof Timestamp) {
                    otherLastRead = (Timestamp) value;
                }
            }
        }
        adapter.setOtherLastRead(otherLastRead);
    }

    private String lastMarkedReadMessageId;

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
            chatroomRepository.markChatroomRead(chatroomId, currentUserId, null);
        }
    }

    /** Writes this user's typing status to the chatroom (debounced by 1s). */
    private void updateMyTypingStatus(boolean isTyping) {
        if (groupMode || chatroomId == null || authRepository.currentUserId() == null) {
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
        adapter.setMessages(groupMessages);
        setLoadingProgress(false);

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
        Set<String> currentPageIds = new HashSet<>();
        List<String> nextOrder = new ArrayList<>();

        for (DocumentSnapshot snapshot : currentPage) {
            String id = snapshot.getId();
            currentPageIds.add(id);
            ChatMessageModel model = ChatMessageModel.from(snapshot);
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
        adapter.setMessages(messages);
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
        hasMoreMessages = currentPage.size() == MessageRepository.PAGE_SIZE;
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

    boolean shouldLoadOlderMessages() {
        if (groupMode) {
            return shouldLoadOlderGroupMessages();
        }
        if (!hasLoadedInitialMessages || isLoadingOlderMessages || !hasMoreMessages || messageOrder.isEmpty()) {
            return false;
        }
        // Date separators are adapter rows too, so compare against adapter position count.
        int firstVisible = layoutManager.findLastVisibleItemPosition();
        return firstVisible >= adapter.getItemCount() - LOAD_MORE_THRESHOLD;
    }

    private boolean shouldLoadOlderGroupMessages() {
        if (!hasLoadedInitialGroupMessages || isLoadingOlderGroupMessages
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
                List<ChatMessageModel> additions = new ArrayList<>();
                for (DocumentSnapshot snapshot : page) {
                    String id = snapshot.getId();
                    ChatMessageModel model = ChatMessageModel.from(snapshot);
                    if (model != null && !messagesById.containsKey(id)) {
                        messagesById.put(id, model);
                        messageSnapshots.put(id, snapshot);
                        messageOrder.add(id);
                        additions.add(model);
                    }
                }

                oldestCursor = page.get(page.size() - 1);
                if (!additions.isEmpty()) {
                    messages.addAll(additions);
                    adapter.addMessages(additions);
                    if (firstVisible != RecyclerView.NO_POSITION) {
                        layoutManager.scrollToPositionWithOffset(firstVisible, offset);
                    }
                }
                hasMoreMessages = page.size() == MessageRepository.PAGE_SIZE;
                isLoadingOlderMessages = false;
                setLoadingProgress(false);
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
            List<GroupMessageModel> additions = new ArrayList<>();
            for (DocumentSnapshot snapshot : page) {
                String id = snapshot.getId();
                if (!groupMessagesById.containsKey(id)) {
                    GroupMessageModel model = GroupMessageModel.from(snapshot);
                    groupMessagesById.put(id, model);
                    groupMessageSnapshots.put(id, snapshot);
                    groupMessageOrder.add(id);
                    additions.add(model);
                }
            }

            groupOldestCursor = page.get(page.size() - 1);
            if (!additions.isEmpty()) {
                groupMessages.addAll(additions);
                adapter.addMessages(additions);
                if (firstVisible != RecyclerView.NO_POSITION) {
                    layoutManager.scrollToPositionWithOffset(firstVisible, offset);
                }
            }
            hasMoreGroupMessages = page.size() == GroupRepository.PAGE_SIZE;
            isLoadingOlderGroupMessages = false;
            setLoadingProgress(false);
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

    private void showMessageActions(ChatMessageModel model) {
        if (model == null || model.getDocumentId() == null) {
            return;
        }
        boolean mine = Objects.equals(model.getSenderId(), authRepository.currentUserId());
        List<String> options = new ArrayList<>();
        options.add(getString(R.string.copy));
        if (mine) {
            options.add(getString(R.string.edit_message));
            options.add(getString(R.string.delete));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.message_actions)
                .setItems(options.toArray(new String[0]), (dialog, which) -> {
                    if (which == 0) {
                        copyMessage(model);
                    } else if (mine && which == 1) {
                        showEditMessageDialog(model);
                    } else if (mine && which == 2) {
                        confirmDeleteMessage(model);
                    }
                })
                .show();
    }

    private void copyMessage(ChatMessageModel model) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("message", model.getMessage()));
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

    private void confirmDeleteMessage(ChatMessageModel model) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_message_title)
                .setMessage(R.string.delete_message_message)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        messageRepository.deleteMessage(chatroomId, model.getDocumentId(), task -> {
                            if (!task.isSuccessful()) {
                                Log.e(TAG, "Failed to delete message", task.getException());
                                AndroidUtil.showToast(this, R.string.failed_delete_message);
                                return;
                            }
                            if (isNewestMessage(model)) {
                                chatroomRepository.updateLastMessageText(
                                        chatroomId, getString(R.string.message_deleted), null);
                            }
                        }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private boolean isNewestMessage(ChatMessageModel model) {
        return !messages.isEmpty()
                && Objects.equals(messages.get(0).getDocumentId(), model.getDocumentId());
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
                new OnCompleteListener<DocumentReference>() {
                    @Override
                    public void onComplete(@NonNull Task<DocumentReference> task) {
                        isSendingMessage = false;
                        if (task.isSuccessful()) {
                            messageInput.setText("");
                            updateMyTypingStatus(false);
                        } else {
                            AndroidUtil.showToast(ChatActivity.this, R.string.failed_send_message);
                        }
                    }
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
        groupRepository.sendMessage(groupId, myUid, senderName, trimmed, task -> {
            isSendingMessage = false;
            if (task.isSuccessful()) {
                messageInput.setText("");
            } else {
                Log.e(TAG, "Failed to send group message", task.getException());
                AndroidUtil.showToast(this, R.string.failed_send_message);
            }
        });
    }

    @Override
    protected void onDestroy() {
        stopMessageListener();
        if (groupDetailsListener != null) {
            groupDetailsListener.remove();
            groupDetailsListener = null;
        }
        super.onDestroy();
    }
}
