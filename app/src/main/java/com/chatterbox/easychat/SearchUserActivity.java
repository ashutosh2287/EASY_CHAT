package com.chatterbox.easychat;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.SearchUserRecyclerAdapter;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.InviteRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.util.ArrayList;
import java.util.List;

/** Username search with debounced results, explicit states, and actionable errors. */
public class SearchUserActivity extends BaseActivity {

    private static final String TAG = "UserSearch";
    private static final long DEBOUNCE_MS = 300L;

    TextInputLayout searchInputLayout;
    TextInputEditText searchInput;
    RecyclerView recyclerView;

    SearchUserRecyclerAdapter adapter;
    UserRepository userRepository;
    private final InviteRepository inviteRepository = new InviteRepository();

    private View loadingView;
    private View errorView;
    private View emptyView;
    private TextView errorText;
    private TextView emptyTitle;
    private final Handler handler = new Handler();
    private Runnable debounceRunnable;
    private int searchGeneration;
    private long lastActionSearchAt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search_user);

        searchInput = findViewById(R.id.search_username_input);
        searchInputLayout = findViewById(R.id.search_input_layout);
        recyclerView = findViewById(R.id.search_user_recycler_view);
        loadingView = findViewById(R.id.loading_state);
        errorView = findViewById(R.id.error_state);
        emptyView = findViewById(R.id.empty_state);
        errorText = findViewById(R.id.error_text);
        emptyTitle = findViewById(R.id.empty_title);
        userRepository = new UserRepository();

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());

        adapter = new SearchUserRecyclerAdapter(new ArrayList<>(), this);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        searchInputLayout.setEndIconOnClickListener(v -> performSearch(true));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                performSearch(true);
                return true;
            }
            return false;
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                Log.d(TAG, "textChanged length=" + s.length());
                searchInputLayout.setError(null);
                searchGeneration++;
                if (debounceRunnable != null) {
                    handler.removeCallbacks(debounceRunnable);
                }
                if (s.length() < UserRepository.SEARCH_MIN_LENGTH) {
                    clearResults();
                    return;
                }
                debounceRunnable = () -> performSearch(false);
                handler.postDelayed(debounceRunnable, DEBOUNCE_MS);
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });

        findViewById(R.id.retry_button).setOnClickListener(v -> performSearch(true));
        findViewById(R.id.invite_link_btn).setOnClickListener(v -> showInviteDialog());
        showIdle();
        searchInput.requestFocus();
    }

    private void performSearch(boolean fromAction) {
        if (fromAction) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastActionSearchAt < 500L) {
                return;
            }
            lastActionSearchAt = now;
        }
        if (debounceRunnable != null) {
            handler.removeCallbacks(debounceRunnable);
        }
        String raw = searchInput.getText() == null ? "" : searchInput.getText().toString();
        Log.d(TAG, (fromAction ? "searchAction" : "debouncedSearch") + " length=" + raw.trim().length());
        if (!UserRepository.isValidSearchTerm(raw)) {
            searchInputLayout.setError(getString(R.string.invalid_username));
            clearResults();
            return;
        }
        searchInputLayout.setError(null);

        final int generation = ++searchGeneration;
        showLoading();
        userRepository.searchUsers(raw, new UserRepository.SearchCallback() {
            @Override
            public void onSuccess(List<UserModel> users) {
                if (generation != searchGeneration) {
                    return;
                }
                adapter.submitList(users);
                if (users.isEmpty()) {
                    showEmpty();
                } else {
                    showResults();
                }
            }

            @Override
            public void onFailure(Exception error) {
                if (generation != searchGeneration) {
                    return;
                }
                errorText.setText(getString(R.string.search_failed,
                        UserRepository.describeFailure(error)));
                showError();
            }
        });
    }

    private void showInviteDialog() {
        EditText input = new EditText(this);
        input.setHint(R.string.invite_link_hint);
        input.setSingleLine(true);
        int padding = getResources().getDimensionPixelSize(R.dimen.spacing_4);
        input.setPadding(padding, padding, padding, padding);

        new AlertDialog.Builder(this)
                .setTitle(R.string.invite_link_title)
                .setView(input)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.invite_use, (dialog, which) -> {
                    String value = input.getText() == null ? "" : input.getText().toString();
                    inviteRepository.resolve(value).addOnCompleteListener(task -> {
                        if (!task.isSuccessful() || task.getResult() == null) {
                            AndroidUtil.showToast(this, R.string.invite_invalid);
                            return;
                        }
                        Intent intent = new Intent(this, ChatActivity.class);
                        AndroidUtil.passUserModelAsIntent(intent, task.getResult());
                        startActivity(intent);
                    });
                })
                .show();
    }

    private void clearResults() {
        adapter.submitList(new ArrayList<>());
        showIdle();
    }

    private void showLoading() {
        recyclerView.setVisibility(View.GONE);
        errorView.setVisibility(View.GONE);
        emptyView.setVisibility(View.GONE);
        loadingView.setVisibility(View.VISIBLE);
    }

    private void showResults() {
        loadingView.setVisibility(View.GONE);
        errorView.setVisibility(View.GONE);
        emptyView.setVisibility(View.GONE);
        recyclerView.setVisibility(View.VISIBLE);
    }

    private void showEmpty() {
        loadingView.setVisibility(View.GONE);
        errorView.setVisibility(View.GONE);
        recyclerView.setVisibility(View.GONE);
        emptyTitle.setText(R.string.no_users_found);
        emptyView.setVisibility(View.VISIBLE);
    }

    private void showIdle() {
        loadingView.setVisibility(View.GONE);
        errorView.setVisibility(View.GONE);
        recyclerView.setVisibility(View.GONE);
        emptyTitle.setText(R.string.search_users);
        emptyView.setVisibility(View.VISIBLE);
    }

    private void showError() {
        loadingView.setVisibility(View.GONE);
        recyclerView.setVisibility(View.GONE);
        emptyView.setVisibility(View.GONE);
        errorView.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
