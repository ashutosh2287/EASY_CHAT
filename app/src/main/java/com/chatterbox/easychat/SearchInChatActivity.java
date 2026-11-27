package com.chatterbox.easychat;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.ChatSearchAdapter;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.MessageRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Searches the most recent messages of one 1-to-1 conversation. */
public class SearchInChatActivity extends BaseActivity {

    public static final String EXTRA_CHATROOM_ID = "chatroomId";
    public static final String EXTRA_USER_ID = "userId";
    public static final String EXTRA_USERNAME = "username";
    public static final String EXTRA_MY_USER_ID = "myUserId";

    private static final long SEARCH_DELAY_MS = 250L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MessageRepository messageRepository = new MessageRepository();
    private final Runnable searchRunnable = this::runSearch;

    private EditText searchInput;
    private TextView hintText;
    private TextView emptyText;
    private ProgressBar progressBar;
    private ChatSearchAdapter adapter;
    private String chatroomId;
    private String otherUserId;
    private String otherUsername;
    private String myUserId;
    private int generation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search_in_chat);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());

        chatroomId = getIntent().getStringExtra(EXTRA_CHATROOM_ID);
        otherUserId = getIntent().getStringExtra(EXTRA_USER_ID);
        otherUsername = getIntent().getStringExtra(EXTRA_USERNAME);
        myUserId = getIntent().getStringExtra(EXTRA_MY_USER_ID);
        if (chatroomId == null || chatroomId.isEmpty()) {
            AndroidUtil.showToast(this, R.string.unable_open_chat);
            finish();
            return;
        }

        searchInput = findViewById(R.id.search_input);
        hintText = findViewById(R.id.search_hint_text);
        emptyText = findViewById(R.id.search_empty_text);
        progressBar = findViewById(R.id.search_progress);
        hintText.setText(getString(R.string.search_recent_limit, MessageRepository.PAGE_SIZE));

        RecyclerView recyclerView = findViewById(R.id.search_results_recycler);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ChatSearchAdapter(result -> {
            UserModel otherUser = new UserModel();
            otherUser.setUserId(otherUserId);
            otherUser.setUsername(otherUsername);
            Intent intent = new Intent(this, ChatActivity.class);
            AndroidUtil.passUserModelAsIntent(intent, otherUser);
            intent.putExtra(ChatActivity.EXTRA_CHATROOM_ID, chatroomId);
            intent.putExtra(ChatActivity.EXTRA_MESSAGE_ID, result.messageId);
            startActivity(intent);
        });
        recyclerView.setAdapter(adapter);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                handler.removeCallbacks(searchRunnable);
                handler.postDelayed(searchRunnable, SEARCH_DELAY_MS);
            }
        });
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(searchRunnable);
        super.onDestroy();
    }

    private void runSearch() {
        String query = searchInput.getText() == null
                ? "" : searchInput.getText().toString().trim();
        generation++;
        if (query.isEmpty()) {
            adapter.setResults(null);
            emptyText.setVisibility(android.view.View.GONE);
            progressBar.setVisibility(android.view.View.GONE);
            return;
        }

        final int thisGeneration = generation;
        progressBar.setVisibility(android.view.View.VISIBLE);
        messageRepository.searchMessages(chatroomId)
                .addOnCompleteListener(new OnCompleteListener<QuerySnapshot>() {
                    @Override
                    public void onComplete(@NonNull Task<QuerySnapshot> task) {
                        if (isDestroyed() || thisGeneration != generation) {
                            return;
                        }
                        progressBar.setVisibility(android.view.View.GONE);
                        if (!task.isSuccessful() || task.getResult() == null) {
                            AndroidUtil.showToast(SearchInChatActivity.this,
                                    R.string.failed_load_messages);
                            adapter.setResults(null);
                            emptyText.setVisibility(android.view.View.GONE);
                            return;
                        }

                        String needle = query.toLowerCase(Locale.ROOT);
                        List<ChatSearchAdapter.Result> results = new ArrayList<>();
                        for (com.google.firebase.firestore.DocumentSnapshot snapshot
                                : task.getResult().getDocuments()) {
                            ChatMessageModel model = ChatMessageModel.from(snapshot);
                            if (model == null || model.getMessage() == null) {
                                continue;
                            }
                            if (!model.getMessage().toLowerCase(Locale.ROOT).contains(needle)) {
                                continue;
                            }
                            String sender = myUserId != null && myUserId.equals(model.getSenderId())
                                    ? getString(R.string.group_you)
                                    : (otherUsername == null
                                        ? getString(R.string.group_unknown_member) : otherUsername);
                            results.add(new ChatSearchAdapter.Result(
                                    snapshot.getId(), sender, model.getMessage()));
                        }
                        adapter.setResults(results);
                        emptyText.setVisibility(results.isEmpty()
                                ? android.view.View.VISIBLE : android.view.View.GONE);
                    }
                });
    }
}
