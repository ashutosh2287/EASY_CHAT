package com.chatterbox.easychat;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.ChatRecyclerAdapter;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.ChatroomRepository;
import com.chatterbox.easychat.repository.MessageRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class ChatActivity extends AppCompatActivity {

    private static final int LOAD_MORE_THRESHOLD = 5;
    private static final String TAG = "ChatActivity";

    UserModel otherUser;
    String chatroomId;
    ChatroomRepository chatroomRepository;
    MessageRepository messageRepository;
    AuthRepository authRepository;
    ChatroomModel chatroomModel;
    ChatRecyclerAdapter adapter;

    EditText messageInput;
    ImageButton sendMessageBtn;
    ImageButton backBtn;
    TextView otherUsername;
    RecyclerView recyclerView;
    ProgressBar loadingProgress;
    ImageView imageView;
    LinearLayoutManager layoutManager;
    ListenerRegistration messagesListener;

    private final List<ChatMessageModel> messages = new ArrayList<>();
    private final Map<String, ChatMessageModel> messagesById = new HashMap<>();
    private final Map<String, DocumentSnapshot> messageSnapshots = new HashMap<>();
    private final List<String> messageOrder = new ArrayList<>();
    private DocumentSnapshot oldestCursor;
    private boolean isLoadingOlderMessages;
    private boolean hasMoreMessages = true;
    private boolean hasLoadedInitialMessages;
    private boolean isSendingMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        otherUser = AndroidUtil.getUserModelFromIntent(getIntent());
        authRepository = new AuthRepository();
        chatroomId = ChatroomIdGenerator.getChatroomId(Objects.requireNonNull(authRepository.currentUserId()), otherUser.getUserId());

        messageInput = findViewById(R.id.chat_message_input);
        sendMessageBtn = findViewById(R.id.message_send_btn);
        backBtn = findViewById(R.id.back_btn);
        otherUsername = findViewById(R.id.other_username);
        recyclerView = findViewById(R.id.chat_recycler_view);
        loadingProgress = findViewById(R.id.message_loading_progress);
        imageView = findViewById(R.id.profile_pic_image_view);

        backBtn.setOnClickListener((v -> onBackPressed()));
        otherUsername.setText(otherUser.getUsername());

        sendMessageBtn.setOnClickListener((v -> {
            String message = messageInput.getText().toString().trim();
            if (message.isEmpty())
                return;
            sendMessageToUser(message);
        }));

        chatroomRepository = new ChatroomRepository();
        messageRepository = new MessageRepository();
        initChatroomModel();
        setupChatRecyclerView();
    }

    void initChatroomModel() {
        chatroomModel = new ChatroomModel();
        chatroomModel.setChatroomId(chatroomId);
        chatroomModel.setUserIds(Arrays.asList(authRepository.currentUserId(), otherUser.getUserId()));
        chatroomModel.setLastMessage("");
        chatroomModel.setLastMessageSenderId("");
        chatroomModel.setOtherUserName(otherUser.getUsername());
        chatroomModel.setOtherUserProfilePic(otherUser.getProfilePic());

        chatroomRepository.createChatroomSafely(chatroomModel, new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull Task<DocumentSnapshot> task) {
                if (!task.isSuccessful()) {
                    Log.e(TAG, "Failed to init chatroom", task.getException());
                }
            }
        });
    }

    void setupChatRecyclerView() {
        layoutManager = new LinearLayoutManager(this);
        layoutManager.setReverseLayout(true);
        recyclerView.setLayoutManager(layoutManager);
        adapter = new ChatRecyclerAdapter(getApplicationContext(), authRepository.currentUserId());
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
        startMessageListener();
    }

    @Override
    protected void onStop() {
        stopMessageListener();
        super.onStop();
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
                    Log.e(TAG, "Failed to observe messages", error);
                    setLoadingProgress(false);
                    AndroidUtil.showToast(ChatActivity.this, "Failed to load messages");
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
            ChatMessageModel model = snapshot.toObject(ChatMessageModel.class);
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

        if (!hasLoadedInitialMessages) {
            hasLoadedInitialMessages = true;
            recyclerView.scrollToPosition(0);
        } else if (wasAtBottom) {
            recyclerView.smoothScrollToPosition(0);
        }
        hasMoreMessages = currentPage.size() == MessageRepository.PAGE_SIZE;
    }

    boolean shouldLoadOlderMessages() {
        if (!hasLoadedInitialMessages || isLoadingOlderMessages || !hasMoreMessages || messageOrder.isEmpty()) {
            return false;
        }
        int firstVisible = layoutManager.findLastVisibleItemPosition();
        return firstVisible >= messageOrder.size() - LOAD_MORE_THRESHOLD;
    }

    void loadOlderMessages() {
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
                    Log.e(TAG, "Failed to load older messages", task.getException());
                    AndroidUtil.showToast(ChatActivity.this, "Failed to load older messages");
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
                    ChatMessageModel model = snapshot.toObject(ChatMessageModel.class);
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

    void updateOldestCursor() {
        oldestCursor = null;
        if (!messageOrder.isEmpty()) {
            oldestCursor = messageSnapshots.get(messageOrder.get(messageOrder.size() - 1));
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

    void sendMessageToUser(String message) {
        if (isSendingMessage) {
            return;
        }
        String trimmed = message != null ? message.trim() : "";
        if (trimmed.isEmpty()) {
            AndroidUtil.showToast(this, "Message cannot be empty");
            return;
        }
        if (trimmed.length() > 10000) {
            AndroidUtil.showToast(this, "Message too long");
            return;
        }
        if (authRepository.currentUserId() == null) {
            AndroidUtil.showToast(this, "Not signed in");
            return;
        }
        if (chatroomId == null) {
            AndroidUtil.showToast(this, "Chat not ready");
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
                            AndroidUtil.showToast(ChatActivity.this, "Failed to update chat");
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
                        } else {
                            AndroidUtil.showToast(ChatActivity.this, "Failed to send message");
                        }
                    }
                });
    }

    @Override
    protected void onDestroy() {
        stopMessageListener();
        super.onDestroy();
    }
}
