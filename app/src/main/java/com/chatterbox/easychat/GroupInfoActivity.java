package com.chatterbox.easychat;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.util.Log;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.GroupMembersAdapter;
import com.chatterbox.easychat.adapter.SearchUserRecyclerAdapter;
import com.chatterbox.easychat.model.DisappearDurations;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.BlockedUsersRepository;
import com.chatterbox.easychat.repository.GroupRepository;
import com.chatterbox.easychat.repository.ReportRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.ChatImageCompressor;
import com.chatterbox.easychat.utils.ChatNotificationPrefs;
import com.chatterbox.easychat.utils.GroupPhotoPaths;
import com.chatterbox.easychat.utils.GroupPhotoUploader;
import com.chatterbox.easychat.utils.MuteDurations;
import com.chatterbox.easychat.utils.SafetyDialogs;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Group membership, admin controls, and leaving. Uses Firestore groups only. */
public class GroupInfoActivity extends BaseActivity {

    private static final String TAG = "GroupSearch";
    private static final long DEBOUNCE_MS = 300L;

    /** ChatActivity closes itself when this comes back: caller is no longer a member. */
    public static final String EXTRA_LEFT_GROUP = "leftGroup";
    public static final String EXTRA_UPDATED_NAME = "updatedGroupName";

    private GroupRepository groupRepository;
    private UserRepository userRepository;
    private final BlockedUsersRepository blockedUsers = new BlockedUsersRepository();
    private final ReportRepository reportRepository = new ReportRepository();
    private String groupId;
    private String myUserId;
    private String myUserName;
    private GroupModel group;

    private TextView nameText;
    private TextView memberCountText;
    private TextView descriptionText;
    private AvatarView groupIcon;
    private MaterialButton changePhotoButton;
    private MaterialButton removePhotoButton;
    private MaterialButton editDescriptionButton;
    private Switch adminsOnlySwitch;
    private MaterialButton changeNameButton;
    private MaterialButton addMemberButton;
    private MaterialButton muteButton;
    private MaterialButton leaveButton;
    private GroupMembersAdapter membersAdapter;
    private ListenerRegistration groupListener;
    private SearchUserRecyclerAdapter searchAdapter;
    private AlertDialog addMemberDialog;
    private ActivityResultLauncher<PickVisualMediaRequest> photoPickerLauncher;
    private final ExecutorService imageExecutor = Executors.newSingleThreadExecutor();
    private final Handler memberSearchHandler = new Handler();
    private Runnable memberSearchRunnable;
    private int memberSearchGeneration;
    private long lastActionSearchAt;

    // Disappearing messages
    private LinearLayout disappearingRow;
    private TextView disappearingStatusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_group_info);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());

        nameText = findViewById(R.id.group_name_text);
        memberCountText = findViewById(R.id.group_member_count_text);
        descriptionText = findViewById(R.id.group_description_text);
        groupIcon = findViewById(R.id.group_icon);
        groupIcon.setGroup(null, null, null);
        changePhotoButton = findViewById(R.id.change_photo_button);
        removePhotoButton = findViewById(R.id.remove_photo_button);
        editDescriptionButton = findViewById(R.id.edit_description_button);
        adminsOnlySwitch = findViewById(R.id.admins_only_switch);
        changeNameButton = findViewById(R.id.change_name_button);
        addMemberButton = findViewById(R.id.add_member_button);
        muteButton = findViewById(R.id.mute_group_button);
        leaveButton = findViewById(R.id.leave_group_button);
        disappearingRow = findViewById(R.id.disappearing_row);
        disappearingStatusText = findViewById(R.id.disappearing_status_text);

        groupRepository = new GroupRepository();
        userRepository = new UserRepository();
        myUserId = new AuthRepository().currentUserId();
        groupId = getIntent().getStringExtra(ChatActivity.EXTRA_GROUP_ID);
        if (myUserId == null || groupId == null || groupId.isEmpty()) {
            AndroidUtil.showToast(this, R.string.unable_open_chat);
            finish();
            return;
        }

        photoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null && !isDestroyed()) {
                        uploadPhoto(uri);
                    }
                });

        membersAdapter = new GroupMembersAdapter(this, myUserId);
        membersAdapter.setOnRemoveMemberListener(this::confirmRemoveMember);
        membersAdapter.setOnSafetyActionListener(this::showMemberSafety);
        membersAdapter.setOnRoleToggleListener(this::toggleMemberRole);
        RecyclerView membersView = findViewById(R.id.members_recycler_view);
        membersView.setLayoutManager(new LinearLayoutManager(this));
        membersView.setAdapter(membersAdapter);

        groupIcon.setOnClickListener(v -> pickPhoto());
        changePhotoButton.setOnClickListener(v -> pickPhoto());
        removePhotoButton.setOnClickListener(v -> removePhoto());
        changeNameButton.setOnClickListener(v -> showChangeNameDialog());
        editDescriptionButton.setOnClickListener(v -> showDescriptionDialog());
        adminsOnlySwitch.setOnCheckedChangeListener((button, checked) -> {
            if (group == null || group.isAdminsOnly() == checked) {
                return;
            }
            groupRepository.setAdminsOnly(groupId, checked, task -> {
                if (!task.isSuccessful()) {
                    button.setChecked(!checked);
                    AndroidUtil.showToast(this, R.string.group_action_failed);
                }
            });
        });
        addMemberButton.setOnClickListener(v -> showAddMemberDialog());
        muteButton.setOnClickListener(v -> showMuteDialog());
        leaveButton.setOnClickListener(v -> confirmLeave());
        disappearingRow.setOnClickListener(v -> showDisappearingMessagesDialog());
        refreshMuteState();

        loadMyName();
        observeGroup();
    }

    private void loadMyName() {
        userRepository.getUser(myUserId, new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull Task<DocumentSnapshot> task) {
                if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                    UserModel me = task.getResult().toObject(UserModel.class);
                    if (me != null) {
                        myUserName = me.getUsername();
                    }
                }
            }
        });
    }

    private void observeGroup() {
        groupListener = groupRepository.getGroupReference(groupId)
                .addSnapshotListener((snapshot, error) -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (error != null || snapshot == null || !snapshot.exists()) {
                        AndroidUtil.showToast(this, R.string.group_access_denied);
                        finish();
                        return;
                    }
                    GroupModel next = GroupModel.from(snapshot);
                    if (!next.isMember(myUserId)) {
                        AndroidUtil.showToast(this, R.string.group_access_denied);
                        Intent removed = new Intent();
                        removed.putExtra(EXTRA_LEFT_GROUP, true);
                        setResult(Activity.RESULT_OK, removed);
                        finish();
                        return;
                    }
                    group = next;
                    String groupName = group.getName() == null
                            ? getString(R.string.group_default_name) : group.getName();
                    nameText.setText(groupName);
                    memberCountText.setText(getString(
                            R.string.group_members_count, group.getMembers().size()));
                    groupIcon.setGroup(groupId, groupName, group.getPhotoUrl());

                    String description = group.getDescription();
                    descriptionText.setText(description == null || description.trim().isEmpty()
                            ? getString(R.string.group_description_empty) : description);
                    adminsOnlySwitch.setChecked(group.isAdminsOnly());

                    boolean admin = group.isAdmin(myUserId);
                    boolean hasPhoto = group.getPhotoUrl() != null
                            && !group.getPhotoUrl().trim().isEmpty();
                    changePhotoButton.setVisibility(admin ? View.VISIBLE : View.GONE);
                    removePhotoButton.setVisibility(admin && hasPhoto ? View.VISIBLE : View.GONE);
                    editDescriptionButton.setVisibility(admin ? View.VISIBLE : View.GONE);
                    adminsOnlySwitch.setEnabled(admin);
                    changeNameButton.setVisibility(admin ? View.VISIBLE : View.GONE);
                    addMemberButton.setVisibility(admin ? View.VISIBLE : View.GONE);
                    membersAdapter.setGroup(group, group.getMembers());
                    refreshDisappearingState();
                });
    }

    private void pickPhoto() {
        if (group == null || !group.isAdmin(myUserId)) {
            return;
        }
        photoPickerLauncher.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private void uploadPhoto(Uri uri) {
        if (group == null || !group.isAdmin(myUserId)) {
            return;
        }
        changePhotoButton.setEnabled(false);
        imageExecutor.execute(() -> {
            try {
                byte[] bytes = ChatImageCompressor.compress(this, uri).full;
                GroupPhotoUploader.upload(groupId, bytes, myUserId,
                        new GroupPhotoUploader.Callback() {
                            @Override
                            public void onSuccess() {
                                runOnUiThread(() -> groupRepository.updateGroupPhoto(
                                        groupId, GroupPhotoPaths.path(groupId), task -> {
                                            changePhotoButton.setEnabled(true);
                                            AndroidUtil.showToast(GroupInfoActivity.this,
                                                    task.isSuccessful()
                                                            ? R.string.group_photo_updated
                                                            : R.string.group_photo_failed);
                                        }));
                            }

                            @Override
                            public void onFailure(Exception error) {
                                Log.e(TAG, "Failed to upload group photo", error);
                                runOnUiThread(() -> {
                                    changePhotoButton.setEnabled(true);
                                    AndroidUtil.showToast(GroupInfoActivity.this,
                                            R.string.group_photo_failed);
                                });
                            }
                        });
            } catch (IOException error) {
                Log.e(TAG, "Failed to compress group photo", error);
                runOnUiThread(() -> {
                    changePhotoButton.setEnabled(true);
                    AndroidUtil.showToast(this, R.string.image_too_large);
                });
            }
        });
    }

    private void removePhoto() {
        if (group == null || !group.isAdmin(myUserId)) {
            return;
        }
        removePhotoButton.setEnabled(false);
        groupRepository.updateGroupPhoto(groupId, null, task -> {
            if (!task.isSuccessful()) {
                removePhotoButton.setEnabled(true);
                AndroidUtil.showToast(this, R.string.group_photo_failed);
                return;
            }
            GroupPhotoUploader.delete(groupId, new GroupPhotoUploader.Callback() {
                @Override
                public void onSuccess() {
                    runOnUiThread(() -> AndroidUtil.showToast(GroupInfoActivity.this,
                            R.string.group_photo_removed));
                }

                @Override
                public void onFailure(Exception error) {
                    Log.e(TAG, "Failed to delete group photo", error);
                    runOnUiThread(() -> AndroidUtil.showToast(GroupInfoActivity.this,
                            R.string.group_photo_removed));
                }
            });
        });
    }

    private void showChangeNameDialog() {
        if (group == null) {
            return;
        }
        EditText input = new EditText(this);
        input.setText(group.getName());
        input.setSelection(input.getText().length());
        input.setMaxLines(1);
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, padding / 2);

        new AlertDialog.Builder(this)
                .setTitle(R.string.group_change_name)
                .setView(input)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    String name = input.getText() == null ? "" : input.getText().toString().trim();
                    try {
                        GroupModel.validateName(name);
                    } catch (IllegalArgumentException e) {
                        AndroidUtil.showToast(this, R.string.group_name_invalid);
                        return;
                    }
                    groupRepository.updateGroupName(groupId, name, failedTask -> {
                        if (failedTask.isSuccessful()) {
                            AndroidUtil.showToast(this, R.string.group_name_updated);
                            Intent result = new Intent();
                            result.putExtra(EXTRA_UPDATED_NAME, name);
                            setResult(Activity.RESULT_OK, result);
                        } else {
                            AndroidUtil.showToast(this, R.string.group_action_failed);
                        }
                    });
                })
                .show();
    }

    private void toggleMemberRole(String userId, String userName, boolean makeAdmin) {
        if (group == null || !group.isAdmin(myUserId)) {
            return;
        }
        groupRepository.setMemberRole(groupId, myUserId, userId, makeAdmin, task -> {
            if (task.isSuccessful()) {
                AndroidUtil.showToast(this, R.string.group_role_updated);
            } else {
                AndroidUtil.showToast(this, R.string.group_action_failed);
            }
        });
    }

    private void showDescriptionDialog() {
        if (group == null) {
            return;
        }
        EditText input = new EditText(this);
        input.setHint(R.string.group_description_hint);
        input.setText(group.getDescription());
        input.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(GroupModel.MAX_DESCRIPTION_LENGTH)
        });
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, padding / 2);

        new AlertDialog.Builder(this)
                .setTitle(R.string.group_edit_description)
                .setView(input)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    String description = input.getText() == null
                            ? "" : input.getText().toString().trim();
                    try {
                        GroupModel.validateDescription(description);
                    } catch (IllegalArgumentException e) {
                        AndroidUtil.showToast(this, R.string.group_description_invalid);
                        return;
                    }
                    groupRepository.updateGroupDescription(groupId, description, task -> {
                        if (task.isSuccessful()) {
                            AndroidUtil.showToast(this, R.string.group_description_updated);
                        } else {
                            AndroidUtil.showToast(this, R.string.group_action_failed);
                        }
                    });
                })
                .show();
    }

    private void showAddMemberDialog() {
        if (group == null) {
            return;
        }
        if (myUserName == null || myUserName.trim().isEmpty()) {
            AndroidUtil.showToast(this, R.string.failed_load_profile);
            loadMyName();
            return;
        }

        View view = LayoutInflater.from(this).inflate(R.layout.dialog_group_add_member, null);
        TextInputLayout searchLayout = view.findViewById(R.id.group_add_search_layout);
        TextInputEditText searchInput = view.findViewById(R.id.group_add_search_input);
        RecyclerView resultsView = view.findViewById(R.id.group_add_recycler_view);
        MaterialButton confirmButton = view.findViewById(R.id.group_add_confirm_button);
        View loadingView = view.findViewById(R.id.group_add_loading_state);
        View emptyView = view.findViewById(R.id.group_add_empty_state);
        View errorView = view.findViewById(R.id.group_add_error_state);
        TextView errorText = view.findViewById(R.id.group_add_error_text);
        MaterialButton retryButton = view.findViewById(R.id.group_add_retry_button);
        resultsView.setLayoutManager(new LinearLayoutManager(this));

        final UserModel[] selected = new UserModel[1];
        searchAdapter = new SearchUserRecyclerAdapter(new ArrayList<>(), this, (user, isSelected) -> {
            selected[0] = isSelected ? user : null;
            confirmButton.setEnabled(selected[0] != null);
        });
        searchAdapter.setDisabledIds(group == null ? null : group.getMembers());
        resultsView.setAdapter(searchAdapter);

        addMemberDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.group_add_member)
                .setView(view)
                .setNegativeButton(R.string.cancel, null)
                .create();
        addMemberDialog.setOnDismissListener(dialog -> {
            memberSearchHandler.removeCallbacksAndMessages(null);
            searchAdapter = null;
            addMemberDialog = null;
        });

        searchLayout.setEndIconOnClickListener(v ->
                doMemberSearch(searchLayout, searchInput, resultsView, confirmButton,
                        loadingView, emptyView, errorView, errorText, selected, true));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                doMemberSearch(searchLayout, searchInput, resultsView, confirmButton,
                        loadingView, emptyView, errorView, errorText, selected, true);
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
                memberSearchGeneration++;
                memberSearchHandler.removeCallbacksAndMessages(null);
                selected[0] = null;
                confirmButton.setEnabled(false);
                searchAdapter.submitList(new ArrayList<>());
                showMemberState(View.GONE, View.GONE, View.GONE, View.GONE, resultsView,
                        loadingView, emptyView, errorView);
                if (s.length() < UserRepository.SEARCH_MIN_LENGTH) {
                    return;
                }
                memberSearchHandler.postDelayed(() -> doMemberSearch(searchLayout, searchInput,
                        resultsView, confirmButton, loadingView, emptyView, errorView,
                        errorText, selected, false), DEBOUNCE_MS);
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });
        retryButton.setOnClickListener(v -> doMemberSearch(searchLayout, searchInput, resultsView,
                confirmButton, loadingView, emptyView, errorView, errorText, selected, true));
        confirmButton.setOnClickListener(v -> {
            if (selected[0] == null || selected[0].getUserId() == null) {
                return;
            }
            confirmButton.setEnabled(false);
            groupRepository.addMember(groupId, myUserId, myUserName, selected[0].getUserId(),
                    task -> {
                        if (task.isSuccessful()) {
                            AndroidUtil.showToast(this, R.string.group_member_added);
                            if (addMemberDialog != null) {
                                addMemberDialog.dismiss();
                            }
                        } else {
                            AndroidUtil.showToast(this, R.string.group_action_failed);
                            confirmButton.setEnabled(true);
                        }
                    });
        });
        addMemberDialog.show();
    }

    private void doMemberSearch(TextInputLayout searchLayout, TextInputEditText searchInput,
                                 RecyclerView resultsView, MaterialButton confirmButton,
                                 View loadingView, View emptyView, View errorView,
                                 TextView errorText, UserModel[] selected, boolean fromAction) {
        if (fromAction) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastActionSearchAt < 500L) {
                return;
            }
            lastActionSearchAt = now;
        }
        memberSearchHandler.removeCallbacksAndMessages(null);
        String raw = searchInput.getText() == null ? "" : searchInput.getText().toString();
        Log.d(TAG, (fromAction ? "searchAction" : "debouncedSearch") + " length="
                + raw.trim().length());
        if (!UserRepository.isValidSearchTerm(raw)) {
            searchLayout.setError(getString(R.string.group_search_invalid));
            return;
        }
        searchLayout.setError(null);

        final int generation = ++memberSearchGeneration;
        showMemberState(View.GONE, View.GONE, View.VISIBLE, View.GONE, resultsView,
                loadingView, emptyView, errorView);
        userRepository.searchUsers(raw, new UserRepository.SearchCallback() {
            @Override
            public void onSuccess(List<UserModel> users) {
                if (generation != memberSearchGeneration || addMemberDialog == null
                        || searchAdapter == null) {
                    return;
                }
                selected[0] = null;
                confirmButton.setEnabled(false);
                searchAdapter.submitList(users);
                searchAdapter.setDisabledIds(group == null ? null : group.getMembers());
                boolean empty = searchAdapter.getItemCount() == 0;
                showMemberState(empty ? View.GONE : View.VISIBLE, View.GONE,
                        View.GONE, empty ? View.VISIBLE : View.GONE,
                        resultsView, loadingView, emptyView, errorView);
            }

            @Override
            public void onFailure(Exception error) {
                if (generation != memberSearchGeneration || addMemberDialog == null) {
                    return;
                }
                errorText.setText(getString(R.string.search_failed,
                        UserRepository.describeFailure(error)));
                showMemberState(View.GONE, View.GONE, View.GONE, View.VISIBLE, resultsView,
                        loadingView, emptyView, errorView);
            }
        });
    }

    private void showMemberState(int results, int loading, int empty, int error,
                                 View resultsView, View loadingView, View emptyView,
                                 View errorView) {
        resultsView.setVisibility(results);
        loadingView.setVisibility(loading);
        emptyView.setVisibility(empty);
        errorView.setVisibility(error);
    }

    private void confirmRemoveMember(String userId, String userName) {
        if (myUserName == null || myUserName.trim().isEmpty()) {
            AndroidUtil.showToast(this, R.string.failed_load_profile);
            loadMyName();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.group_remove_member)
                .setMessage(getString(R.string.group_remove_confirm, userName))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.remove, (dialog, which) ->
                        groupRepository.removeMember(groupId, myUserId, myUserName, userId,
                                task -> AndroidUtil.showToast(this, task.isSuccessful()
                                        ? R.string.group_member_removed
                                        : R.string.group_action_failed)))
                .show();
    }

    private void confirmLeave() {
        if (myUserName == null || myUserName.trim().isEmpty()) {
            AndroidUtil.showToast(this, R.string.failed_load_profile);
            loadMyName();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.group_leave)
                .setMessage(R.string.group_leave_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.group_leave, (dialog, which) -> {
                    leaveButton.setEnabled(false);
                    groupRepository.leaveGroup(groupId, myUserId, myUserName, task -> {
                        if (!task.isSuccessful()) {
                            leaveButton.setEnabled(true);
                            AndroidUtil.showToast(this, R.string.group_action_failed);
                            return;
                        }
                        AndroidUtil.showToast(this, R.string.group_left);
                        Intent result = new Intent();
                        result.putExtra(EXTRA_LEFT_GROUP, true);
                        setResult(Activity.RESULT_OK, result);
                        finish();
                    });
                })
                .show();
    }

    private void showMemberSafety(String userId, String name) {
        boolean blocked = blockedUsers.isBlocked(userId);
        CharSequence[] options = {
                getString(blocked ? R.string.unblock : R.string.block),
                getString(R.string.report_action)
        };
        new AlertDialog.Builder(this)
                .setTitle(name)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        SafetyDialogs.showBlockDialog(this, blockedUsers, userId, name, null);
                    } else {
                        SafetyDialogs.showReportDialog(this, reportRepository, blockedUsers,
                                userId, name, null, groupId, null, null);
                    }
                })
                .show();
    }

    @Override
    protected void onStart() {
        super.onStart();
        blockedUsers.start(blocked -> { });
    }

    @Override
    protected void onStop() {
        blockedUsers.stop();
        memberSearchHandler.removeCallbacksAndMessages(null);
        super.onStop();
    }

    private void showMuteDialog() {
        CharSequence[] options = {
                getString(R.string.mute_off),
                getString(R.string.mute_eight_hours),
                getString(R.string.mute_seven_days),
                getString(R.string.mute_always)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.mute_group_dialog_title)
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
                    if (expiry == 0L) {
                        ChatNotificationPrefs.unmute(this, groupId, groupId);
                        AndroidUtil.showToast(this, R.string.notifications_unmuted);
                    } else {
                        ChatNotificationPrefs.mute(this, groupId, groupId, expiry);
                        AndroidUtil.showToast(this, R.string.notifications_muted);
                    }
                    refreshMuteState();
                })
                .show();
    }

    private void refreshMuteState() {
        boolean muted = ChatNotificationPrefs.isMutedCached(this, groupId, groupId);
        muteButton.setText(muted ? R.string.muted_state_on : R.string.group_mute_notifications);
    }

    private void refreshDisappearingState() {
        if (group == null || disappearingStatusText == null) {
            return;
        }
        long disappearAfterSec = group.getDisappearAfterSecOrDefault();
        if (disappearingStatusText != null) {
            disappearingStatusText.setText(DisappearDurations.toDisplayString(disappearAfterSec));
        }
        if (disappearingRow != null) {
            disappearingRow.setVisibility(View.VISIBLE);
        }
    }

    private void showDisappearingMessagesDialog() {
        if (group == null) {
            return;
        }
        String[] options = new String[]{
                getString(R.string.disappearing_off),
                getString(R.string.disappearing_24h),
                getString(R.string.disappearing_7d),
                getString(R.string.disappearing_90d)
        };
        long currentValue = group.getDisappearAfterSecOrDefault();
        int checkedIndex = 0;
        if (currentValue == DisappearDurations.DAY_1) checkedIndex = 1;
        else if (currentValue == DisappearDurations.DAY_7) checkedIndex = 2;
        else if (currentValue == DisappearDurations.DAY_90) checkedIndex = 3;

        new AlertDialog.Builder(this)
                .setTitle(R.string.disappearing_messages)
                .setSingleChoiceItems(options, checkedIndex, (dialog, which) -> {
                    long newValue = DisappearDurations.ALLOWED[which];
                    if (newValue == group.getDisappearAfterSecOrDefault()) {
                        dialog.dismiss();
                        return;
                    }
                    // Update the group
                    new GroupRepository().updateDisappearAfterSec(groupId, newValue, new OnCompleteListener<Void>() {
                        @Override
                        public void onComplete(@NonNull Task<Void> task) {
                            if (task.isSuccessful()) {
                                group.setDisappearAfterSec(newValue);
                                refreshDisappearingState();
                                // Post system message
                                postDisappearSettingSystemMessage(newValue);
                                AndroidUtil.showToast(GroupInfoActivity.this, newValue == 0
                                        ? getString(R.string.disappearing_turned_off)
                                        : getString(R.string.disappearing_turned_on, DisappearDurations.toDisplayString(newValue)));
                            } else {
                                AndroidUtil.showToast(GroupInfoActivity.this, getString(R.string.failed_update_disappearing));
                                Log.e(TAG, "Failed to update disappearing messages", task.getException());
                            }
                        }
                    });
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void postDisappearSettingSystemMessage(long disappearAfterSec) {
        if (groupId == null || group == null) return;
        String text = disappearAfterSec == 0
                ? getString(R.string.disappearing_turned_off)
                : getString(R.string.disappearing_turned_on, DisappearDurations.toDisplayString(disappearAfterSec));
        String currentUserId = new AuthRepository().currentUserId();
        String senderName = myUserName != null ? myUserName : "You";
        Map<String, Object> messageData = GroupModel.toSystemMessageMap(
                "system", "System", com.google.firebase.firestore.FieldValue.serverTimestamp(), "disappearSettingChanged", currentUserId);
        messageData.put("disappearSetting", Map.of(
                "disappearAfterSec", disappearAfterSec,
                "changedBy", Map.of("id", currentUserId, "name", senderName)
        ));
        new com.chatterbox.easychat.repository.MessageRepository().sendMessageWithServerTimestamp(groupId, "", "system",
                null, true, null, new com.google.android.gms.tasks.OnCompleteListener<com.google.firebase.firestore.DocumentReference>() {
            @Override
            public void onComplete(@NonNull Task<com.google.firebase.firestore.DocumentReference> task) {
                if (!task.isSuccessful()) {
                    Log.w(TAG, "Failed to post disappearing setting system message", task.getException());
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (groupListener != null) {
            groupListener.remove();
            groupListener = null;
        }
        memberSearchHandler.removeCallbacksAndMessages(null);
        imageExecutor.shutdown();
        super.onDestroy();
    }
}