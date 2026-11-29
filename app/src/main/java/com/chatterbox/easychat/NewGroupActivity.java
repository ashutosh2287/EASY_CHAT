package com.chatterbox.easychat;

import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.SearchUserRecyclerAdapter;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.GroupRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.ChatImageCompressor;
import com.chatterbox.easychat.utils.GroupPhotoPaths;
import com.chatterbox.easychat.utils.GroupPhotoUploader;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Creates a Firestore group; the 1-to-1 search rows are reused for selection. */
public class NewGroupActivity extends BaseActivity {

    private static final String TAG = "GroupSearch";
    private static final long DEBOUNCE_MS = 300L;

    private TextInputLayout nameLayout;
    private TextInputEditText nameInput;
    private AvatarView photoPreview;
    private android.widget.TextView selectionHint;
    private ChipGroup selectedChipGroup;
    private TextInputLayout searchLayout;
    private TextInputEditText searchInput;
    private RecyclerView recyclerView;
    private MaterialButton createButton;
    private ActivityResultLauncher<PickVisualMediaRequest> photoPickerLauncher;
    private final ExecutorService imageExecutor = Executors.newSingleThreadExecutor();
    private Uri pendingPhotoUri;

    private View loadingView;
    private View emptyView;
    private View errorView;
    private TextView errorText;

    private AuthRepository authRepository;
    private UserRepository userRepository;
    private GroupRepository groupRepository;
    private SearchUserRecyclerAdapter adapter;
    private final Handler handler = new Handler();
    private Runnable debounceRunnable;
    private int searchGeneration;
    private long lastActionSearchAt;

    private String currentUserId;
    private String currentUserName;
    private final java.util.Map<String, UserModel> selectedUsers = new java.util.LinkedHashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_new_group);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());

        nameLayout = findViewById(R.id.group_name_layout);
        nameInput = findViewById(R.id.group_name_input);
        photoPreview = findViewById(R.id.group_photo_preview);
        photoPreview.setGroup(null, null, null);
        selectionHint = findViewById(R.id.group_no_members_hint);
        selectedChipGroup = findViewById(R.id.selected_members);
        searchLayout = findViewById(R.id.group_search_layout);
        searchInput = findViewById(R.id.group_search_input);
        recyclerView = findViewById(R.id.group_member_recycler_view);
        createButton = findViewById(R.id.create_group_button);
        loadingView = findViewById(R.id.group_loading_state);
        emptyView = findViewById(R.id.group_empty_state);
        errorView = findViewById(R.id.group_error_state);
        errorText = findViewById(R.id.group_error_text);

        authRepository = new AuthRepository();
        userRepository = new UserRepository();
        groupRepository = new GroupRepository();

        currentUserId = authRepository.currentUserId();
        if (currentUserId == null) {
            AndroidUtil.showToast(this, R.string.not_signed_in);
            finish();
            return;
        }
        fetchCurrentUser();

        photoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null && !isDestroyed()) {
                        pendingPhotoUri = uri;
                        photoPreview.setLocalImage(uri);
                    }
                });
        photoPreview.setOnClickListener(v -> photoPickerLauncher.launch(
                new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));

        adapter = new SearchUserRecyclerAdapter(new ArrayList<>(), this, this::onSelectionChanged);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        searchLayout.setEndIconOnClickListener(v -> performSearch(true));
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
                searchLayout.setError(null);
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

        findViewById(R.id.group_retry_button).setOnClickListener(v -> performSearch(true));
        createButton.setOnClickListener(v -> createGroup());
    }

    private void fetchCurrentUser() {
        userRepository.getUser(currentUserId, new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull com.google.android.gms.tasks.Task<DocumentSnapshot> task) {
                if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                    currentUserName = task.getResult().getString("username");
                } else {
                    AndroidUtil.showToast(NewGroupActivity.this, R.string.failed_load_profile);
                }
            }
        });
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
            searchLayout.setError(getString(R.string.group_search_invalid));
            clearResults();
            return;
        }
        searchLayout.setError(null);

        final int generation = ++searchGeneration;
        showLoading();
        userRepository.searchUsers(raw, new UserRepository.SearchCallback() {
            @Override
            public void onSuccess(List<UserModel> users) {
                if (generation != searchGeneration) {
                    return;
                }
                adapter.submitList(users);
                adapter.setSelectedIds(selectedUsers.keySet());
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
        emptyView.setVisibility(View.VISIBLE);
    }

    private void showIdle() {
        loadingView.setVisibility(View.GONE);
        errorView.setVisibility(View.GONE);
        recyclerView.setVisibility(View.GONE);
        emptyView.setVisibility(View.GONE);
    }

    private void showError() {
        loadingView.setVisibility(View.GONE);
        recyclerView.setVisibility(View.GONE);
        emptyView.setVisibility(View.GONE);
        errorView.setVisibility(View.VISIBLE);
    }

    private void onSelectionChanged(UserModel user, boolean selected) {
        if (user == null || user.getUserId() == null) {
            return;
        }
        if (selected) {
            selectedUsers.put(user.getUserId(), user);
        } else {
            selectedUsers.remove(user.getUserId());
        }
        renderSelectedMembers();
    }

    private void renderSelectedMembers() {
        selectedChipGroup.removeAllViews();
        for (UserModel user : selectedUsers.values()) {
            Chip chip = new Chip(this);
            chip.setText(user.getUsername());
            AvatarView.bindChip(chip, user.getUserId(), user.getUsername());
            chip.setCloseIconVisible(true);
            chip.setOnCloseIconClickListener(v -> {
                selectedUsers.remove(user.getUserId());
                renderSelectedMembers();
                adapter.setSelectedIds(selectedUsers.keySet());
            });
            selectedChipGroup.addView(chip);
        }
        selectionHint.setVisibility(selectedUsers.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void createGroup() {
        String name = nameInput.getText() == null ? "" : nameInput.getText().toString().trim();
        try {
            GroupModel.validateName(name);
            nameLayout.setError(null);
        } catch (IllegalArgumentException e) {
            nameLayout.setError(getString(R.string.group_name_invalid));
            return;
        }
        if (selectedUsers.isEmpty()) {
            AndroidUtil.showToast(this, R.string.group_select_member);
            return;
        }
        if (selectedUsers.size() + 1 > GroupModel.MAX_MEMBERS) {
            AndroidUtil.showToast(this, R.string.group_too_many_members);
            return;
        }
        if (currentUserName == null || currentUserName.trim().isEmpty()) {
            AndroidUtil.showToast(this, R.string.failed_load_profile);
            fetchCurrentUser();
            return;
        }

        List<String> memberIds = new ArrayList<>(selectedUsers.keySet());

        createButton.setEnabled(false);
        // Rules require creator-only creation: each invite is a separate write so
        // the target's "who can add me" permission can be checked.
        groupRepository.createGroup(name, null, currentUserId, currentUserName,
                new OnCompleteListener<DocumentReference>() {
                    @Override
                    public void onComplete(@NonNull com.google.android.gms.tasks.Task<DocumentReference> task) {
                        if (!task.isSuccessful()) {
                            createButton.setEnabled(true);
                            reportCreateFailure(task.getException());
                            return;
                        }
                        addMembers(task.getResult().getId(), memberIds, 0);
                    }
                });
    }

    private void uploadPhotoThenFinish(String groupId) {
        Uri uri = pendingPhotoUri;
        imageExecutor.execute(() -> {
            try {
                byte[] bytes = ChatImageCompressor.compress(this, uri).full;
                GroupPhotoUploader.upload(groupId, bytes, currentUserId,
                        new GroupPhotoUploader.Callback() {
                            @Override
                            public void onSuccess() {
                                runOnUiThread(() -> groupRepository.updateGroupPhoto(
                                        groupId, GroupPhotoPaths.path(groupId), task -> {
                                            if (!task.isSuccessful()) {
                                                Log.e(TAG, "Failed to save group photo path",
                                                        task.getException());
                                            }
                                            finishGroupCreation();
                                        }));
                            }

                            @Override
                            public void onFailure(Exception error) {
                                Log.e(TAG, "Failed to upload group photo", error);
                                runOnUiThread(() -> {
                                    AndroidUtil.showToast(NewGroupActivity.this,
                                            R.string.group_photo_failed);
                                    finishGroupCreation();
                                });
                            }
                        });
            } catch (IOException error) {
                Log.e(TAG, "Failed to compress group photo", error);
                runOnUiThread(() -> {
                    AndroidUtil.showToast(this, R.string.image_too_large);
                    finishGroupCreation();
                });
            }
        });
    }

    private void addMembers(String groupId, List<String> memberIds, int index) {
        if (index >= memberIds.size()) {
            if (pendingPhotoUri != null) {
                uploadPhotoThenFinish(groupId);
            } else {
                finishGroupCreation();
            }
            return;
        }
        String target = memberIds.get(index);
        groupRepository.addMember(groupId, currentUserId, currentUserName, target, task -> {
            if (task.isSuccessful()) {
                addMembers(groupId, memberIds, index + 1);
                return;
            }
            createButton.setEnabled(true);
            Throwable error = task.getException();
            Log.e(TAG, "Failed to add group member: "
                    + GroupRepository.describeFailure(error), error);
            AndroidUtil.showToast(this, GroupRepository.isPermissionFailure(error)
                    ? R.string.group_add_no_permission : R.string.group_create_failed);
        });
    }

    private void finishGroupCreation() {
        createButton.setEnabled(true);
        AndroidUtil.showToast(this, R.string.group_created);
        finish();
    }

    private void reportCreateFailure(Throwable error) {
        Log.e(TAG, "Failed to create group: " + GroupRepository.describeFailure(error), error);
        int messageRes;
        if (GroupRepository.isPermissionFailure(error)) {
            messageRes = R.string.group_create_no_permission;
        } else if (GroupRepository.isNetworkFailure(error)) {
            messageRes = R.string.group_create_no_internet;
        } else {
            messageRes = R.string.group_create_failed;
        }
        AndroidUtil.showToast(this, messageRes);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        imageExecutor.shutdown();
        super.onDestroy();
    }
}
