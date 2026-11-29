package com.chatterbox.easychat;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;

import com.chatterbox.easychat.adapter.RecentChatsAdapter;
import com.chatterbox.easychat.adapter.StatusAdapter;
import com.chatterbox.easychat.model.ChatListEntry;
import com.chatterbox.easychat.model.ChatPrefs;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.StatusItem;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.BlockedUsersRepository;
import com.chatterbox.easychat.repository.ChatPrefsRepository;
import com.chatterbox.easychat.repository.ChatroomRepository;
import com.chatterbox.easychat.repository.GroupRepository;
import com.chatterbox.easychat.repository.StatusRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.BlockedUsers;
import com.chatterbox.easychat.utils.ChatListMerger;
import com.chatterbox.easychat.utils.ChatNotificationPrefs;
import com.chatterbox.easychat.utils.GroupUnreadFallback;
import com.chatterbox.easychat.utils.MuteDurations;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ChatFragment extends Fragment {

    private static final String TAG = "ChatFragment";

    RecyclerView recyclerView;
    RecyclerView statusRecyclerView;
    RecentChatsAdapter adapter;
    StatusAdapter statusAdapter;
    ChatViewModel viewModel;
    View emptyState;
    TextView emptyStateText;
    TextView archivedRow;
    ChipGroup filterChips;
    TextInputEditText chatSearchInput;
    FloatingActionButton searchFab;
    ProgressBar loadingProgress;
    View loadingPlaceholder;
    AlphaAnimation loadingPulse;
    ItemTouchHelper swipeHelper;
    ChatroomRepository chatroomRepository;
    GroupRepository groupRepository;
    ChatPrefsRepository chatPrefsRepository;
    AuthRepository authRepository;
    StatusRepository statusRepository;
    UserRepository userRepository;
    BlockedUsersRepository blockedUsers;
    String myProfilePic;
    private boolean hasResumedOnce;

    private ListenerRegistration chatroomsListener;
    private ListenerRegistration groupsListener;
    private final Map<String, ChatroomModel> chatroomsById = new HashMap<>();
    private final Map<String, GroupModel> groupsById = new HashMap<>();
    private final Map<String, Long> groupUnreadCounts = new HashMap<>();
    private final Map<String, String> groupUnreadFingerprints = new HashMap<>();
    private String myUserId;
    private boolean chatroomsLoaded;
    private boolean groupsLoaded;
    private boolean archivedView;
    private String searchQuery = "";
    private ChatListMerger.Filter activeFilter = ChatListMerger.Filter.ALL;
    private final Set<String> unarchiving = new HashSet<>();

    public ChatFragment() {
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_chat, container, false);
        recyclerView = view.findViewById(R.id.recycler_view);
        emptyState = view.findViewById(R.id.empty_state);
        emptyStateText = view.findViewById(R.id.empty_state_text);
        archivedRow = view.findViewById(R.id.archived_row);
        filterChips = view.findViewById(R.id.filter_chips);
        chatSearchInput = view.findViewById(R.id.chat_search_input);
        loadingProgress = view.findViewById(R.id.loading_progress);
        loadingPlaceholder = view.findViewById(R.id.loading_placeholder);
        loadingPulse = new AlphaAnimation(0.45f, 1f);
        loadingPulse.setDuration(650L);
        loadingPulse.setRepeatCount(Animation.INFINITE);
        loadingPulse.setRepeatMode(Animation.REVERSE);
        searchFab = view.findViewById(R.id.search_fab);
        searchFab.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SearchUserActivity.class)));
        chatroomRepository = new ChatroomRepository();
        groupRepository = new GroupRepository();
        authRepository = new AuthRepository();
        statusRepository = new StatusRepository();
        userRepository = new UserRepository();
        blockedUsers = new BlockedUsersRepository();
        chatPrefsRepository = new ChatPrefsRepository();

        filterChips.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.chip_unread) {
                activeFilter = ChatListMerger.Filter.UNREAD;
            } else if (checkedId == R.id.chip_groups) {
                activeFilter = ChatListMerger.Filter.GROUPS;
            } else if (checkedId == R.id.chip_all) {
                activeFilter = ChatListMerger.Filter.ALL;
            } else {
                return;
            }
            publishChatList();
        });
        chatSearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.getDefault());
                publishChatList();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        archivedRow.setOnClickListener(v -> {
            archivedView = !archivedView;
            updateArchivedRow();
            publishChatList();
        });
        updateArchivedRow();

        statusRecyclerView = view.findViewById(R.id.status_recycler_view);
        statusAdapter = new StatusAdapter();
        statusRecyclerView.setLayoutManager(new LinearLayoutManager(
                getContext(), LinearLayoutManager.HORIZONTAL, false));
        statusRecyclerView.setAdapter(statusAdapter);
        statusAdapter.setOnStatusEntryClickListener(this::openStatusEntry);

        setupViewModel();
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        loadStatuses();
    }

    void setupViewModel() {
        viewModel = new ViewModelProvider(this).get(ChatViewModel.class);
        viewModel.getState().observe(getViewLifecycleOwner(), state -> {
            switch (state) {
                case LOADING:
                    showLoading();
                    break;
                case SUCCESS:
                    hideLoading();
                    hideEmptyState();
                    break;
                case EMPTY:
                    hideLoading();
                    showEmptyState();
                    break;
                case ERROR:
                    hideLoading();
                    Toast.makeText(getContext(), R.string.failed_load_chats, Toast.LENGTH_SHORT).show();
                    break;
            }
        });
        loadChats();
    }

    /** Chats = existing 1-to-1 rooms + groups whose members contain me, sorted client-side. */
    void loadChats() {
        String currentUserId = authRepository.currentUserId();
        if (currentUserId == null) {
            viewModel.setState(ChatViewModel.ChatViewModelState.ERROR);
            return;
        }

        myUserId = currentUserId;
        adapter = new RecentChatsAdapter(requireContext(), currentUserId);
        adapter.setOnChatroomClickListener(this::openChatroom);
        adapter.setOnChatLongClickListener(this::showChatActions);
        adapter.setOnGroupClickListener(this::openGroup);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerView.setAdapter(adapter);
        if (swipeHelper == null) {
            swipeHelper = new ItemTouchHelper(new ChatSwipeCallback());
            swipeHelper.attachToRecyclerView(recyclerView);
        }

        stopChatListeners();
        chatroomsById.clear();
        groupsById.clear();
        groupUnreadCounts.clear();
        groupUnreadFingerprints.clear();
        chatroomsLoaded = false;
        groupsLoaded = false;
        unarchiving.clear();
        ChatNotificationPrefs.startObserving(currentUserId, this::publishChatList);
        startChatListeners(currentUserId);
    }

    private void startChatListeners(String currentUserId) {
        if (chatroomsListener == null) {
            chatroomsListener = chatroomRepository.getChatroomsByUser(currentUserId)
                    .addSnapshotListener((snapshots, error) -> {
                        if (!isAdded() || getContext() == null) {
                            return;
                        }
                        if (error != null) {
                            Log.e(TAG, "Failed to observe 1-to-1 chats: " + error.getMessage());
                        } else if (snapshots != null) {
                            chatroomsById.clear();
                            for (DocumentSnapshot snapshot : snapshots.getDocuments()) {
                                ChatroomModel model = ChatroomModel.from(snapshot);
                                // Use the real document id: legacy rooms may not match the field.
                                model.setChatroomId(snapshot.getId());
                                chatroomsById.put(snapshot.getId(), model);
                            }
                        }
                        chatroomsLoaded = true;
                        publishChatList();
                    });
        }

        if (groupsListener == null) {
            groupsListener = groupRepository.observeGroupsForUser(currentUserId, (snapshots, error) -> {
                if (!isAdded() || getContext() == null) {
                    return;
                }
                if (error != null) {
                    Log.e(TAG, "Failed to observe groups: " + error.getMessage());
                } else if (snapshots != null) {
                    groupsById.clear();
                    for (DocumentSnapshot snapshot : snapshots.getDocuments()) {
                        GroupModel model = GroupModel.from(snapshot);
                        groupsById.put(snapshot.getId(), model);
                    }
                }
                groupsLoaded = true;
                publishChatList();
            });
        }
    }

    private void stopChatListeners() {
        if (chatroomsListener != null) {
            chatroomsListener.remove();
            chatroomsListener = null;
        }
        if (groupsListener != null) {
            groupsListener.remove();
            groupsListener = null;
        }
    }

    private void publishChatList() {
        if (!isAdded() || adapter == null || myUserId == null) {
            return;
        }
        Map<String, ChatPrefs> prefs = new HashMap<>(ChatNotificationPrefs.snapshot());
        long now = System.currentTimeMillis();

        // Check archived rows before they are hidden, so a new message can restore them.
        for (ChatListEntry candidate : ChatListMerger.merge(
                chatroomsById.values(), groupsById.values(), null, false)) {
            ChatPrefs pref = prefs.get(candidate.getId());
            candidate.setPrefs(pref);
            if (pref != null && !unarchiving.contains(candidate.getId())
                    && ChatListMerger.shouldUnarchive(candidate, myUserId, now)) {
                unarchiving.add(candidate.getId());
                chatPrefsRepository.setArchived(myUserId, candidate.getId(), false);
                prefs.put(candidate.getId(), pref.withArchived(false));
            }
        }

        List<ChatListEntry> entries = ChatListMerger.merge(
                chatroomsById.values(), groupsById.values(), prefs, archivedView);
        Set<String> blocked = blockedUsers.snapshot();
        entries.removeIf(entry -> !entry.isGroup() && BlockedUsers.hides(
                otherUserId(entry.getChatroom().getUserIds(), myUserId), blocked));
        for (ChatListEntry entry : entries) {
            if (entry.isGroup()) {
                applyGroupUnread(entry);
            } else {
                entry.setUnreadCount(entry.getChatroom().getUnreadCount(myUserId));
            }
        }
        entries = ChatListMerger.filter(entries, activeFilter);
        if (!searchQuery.isEmpty()) {
            entries.removeIf(entry -> !matchesSearch(entry));
        }
        adapter.setEntries(entries);

        // Do not declare the list empty until both sources have answered once.
        if (chatroomsLoaded && groupsLoaded) {
            if (emptyStateText != null) {
                emptyStateText.setText(emptyMessage());
            }
            viewModel.setState(entries.isEmpty()
                    ? ChatViewModel.ChatViewModelState.EMPTY
                    : ChatViewModel.ChatViewModelState.SUCCESS);
        }
    }

    private boolean matchesSearch(ChatListEntry entry) {
        String title = entry.isGroup()
                ? entry.getGroup().getName()
                : entry.getChatroom().getOtherUserName(myUserId);
        String preview = entry.isGroup()
                ? entry.getGroup().getLastMessage()
                : entry.getChatroom().getLastMessage();
        return contains(title) || contains(preview);
    }

    private boolean contains(String value) {
        return value != null && value.toLowerCase(Locale.getDefault()).contains(searchQuery);
    }

    private String emptyMessage() {
        if (!searchQuery.isEmpty()) {
            return getString(R.string.no_chat_search_results);
        }
        if (archivedView) {
            return getString(R.string.no_archived_chats);
        }
        switch (activeFilter) {
            case UNREAD:
                return getString(R.string.no_unread_chats);
            case GROUPS:
                return getString(R.string.no_group_chats);
            case ALL:
            default:
                return getString(R.string.no_chats_yet);
        }
    }

    private void updateArchivedRow() {
        if (archivedRow == null) {
            return;
        }
        archivedRow.setText(archivedView ? R.string.back_to_chats : R.string.archived);
        requireActivity().setTitle(archivedView ? R.string.archived : R.string.chats);
    }

    /** Groups have no stored counter: one capped count query per changed row. */
    private void applyGroupUnread(ChatListEntry entry) {
        GroupModel group = entry.getGroup();
        String groupId = group.getGroupId();
        if (groupId == null) {
            return;
        }
        String fingerprint = groupUnreadFingerprint(group);
        if (fingerprint.equals(groupUnreadFingerprints.get(groupId))) {
            entry.setUnreadCount(groupUnreadCounts.getOrDefault(groupId, 0L));
            return;
        }
        entry.setUnreadCount(0L);
        groupRepository.getOtherGroupRead(groupId, myUserId, readTask -> {
            Timestamp read = readTask.isSuccessful() ? readTask.getResult() : null;
            groupRepository.countUnreadMessages(groupId, myUserId, read, task -> {
                if (!isAdded() || getContext() == null) {
                    return;
                }
                GroupModel current = groupsById.get(groupId);
                if (current == null || !fingerprint.equals(groupUnreadFingerprint(current))) {
                    return;
                }
                long count = GroupUnreadFallback.count(
                        task.isSuccessful(),
                        task.getResult() == null ? null : task.getResult().getCount(),
                        task.getException(),
                        TAG);
                groupUnreadCounts.put(groupId, count);
                // Cache even a failed count so a missing index cannot cause repeated queries.
                groupUnreadFingerprints.put(groupId, fingerprint);
                publishChatList();
            });
        });
    }

    /** Recount when the group preview changes; the read marker is fetched separately. */
    private String groupUnreadFingerprint(GroupModel group) {
        return millisKey(group.getLastMessageTimestamp());
    }

    private String millisKey(Timestamp timestamp) {
        return timestamp == null ? "none" : String.valueOf(timestamp.toDate().getTime());
    }

    private static boolean isPermissionDenied(Exception error) {
        return error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode()
                   == FirebaseFirestoreException.Code.PERMISSION_DENIED;
    }

    private void openChatroom(ChatroomModel model, String documentId) {
        String myUid = authRepository.currentUserId();
        String otherUserId = otherUserId(model.getUserIds(), myUid);
        String name = model.getOtherUserName(myUid);
        String pic = model.getOtherUserProfilePic(myUid);
        if (name != null || pic != null) {
            launchChatroom(otherUserId, name, pic, documentId);
            return;
        }
        if (otherUserId == null) {
            AndroidUtil.showToast(requireContext(), R.string.unable_open_chat);
            return;
        }
        userRepository.getUser(otherUserId, task -> {
            if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                UserModel other = task.getResult().toObject(UserModel.class);
                if (other != null) {
                    launchChatroom(otherUserId, other.getUsername(), other.getProfilePic(), documentId);
                    return;
                }
            }
            AndroidUtil.showToast(requireContext(), R.string.unable_open_chat);
        });
    }

    private void openGroup(GroupModel group) {
        Intent intent = new Intent(requireContext(), ChatActivity.class);
        intent.putExtra(ChatActivity.EXTRA_GROUP_ID, group.getGroupId());
        intent.putExtra(ChatActivity.EXTRA_GROUP_NAME, group.getName());
        startActivity(intent);
    }

    private void launchChatroom(String otherUserId, String name, String pic, String documentId) {
        if (otherUserId == null) {
            AndroidUtil.showToast(requireContext(), R.string.unable_open_chat);
            return;
        }
        UserModel other = new UserModel();
        other.setUserId(otherUserId);
        other.setUsername(name);
        other.setProfilePic(pic);
        Intent intent = new Intent(requireContext(), ChatActivity.class);
        AndroidUtil.passUserModelAsIntent(intent, other);
        intent.putExtra(ChatActivity.EXTRA_CHATROOM_ID, documentId);
        startActivity(intent);
    }

    private String otherUserId(List<String> userIds, String myUid) {
        if (userIds == null || userIds.size() != 2 || myUid == null) {
            return null;
        }
        if (myUid.equals(userIds.get(0))) {
            return userIds.get(1);
        }
        if (myUid.equals(userIds.get(1))) {
            return userIds.get(0);
        }
        return null;
    }

    private void showChatActions(ChatListEntry entry) {
        ChatPrefs pref = ChatNotificationPrefs.snapshot().get(entry.getId());
        boolean pinned = pref != null && pref.isPinned();
        boolean archived = pref != null && pref.isArchived();
        boolean muted = entry.isMuted();
        boolean unread = entry.getUnreadCount() > 0L;

        List<CharSequence> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add(getString(pinned ? R.string.unpin_chat : R.string.pin_chat));
        actions.add(() -> togglePin(entry, !pinned));
        labels.add(getString(archived ? R.string.unarchive_chat : R.string.archive_chat));
        actions.add(() -> chatPrefsRepository.setArchived(myUserId, entry.getId(), !archived));
        labels.add(getString(muted ? R.string.unmute_chat : R.string.mute_chat));
        actions.add(() -> showMuteDialogForChat(entry, muted));
        labels.add(getString(unread ? R.string.mark_read : R.string.mark_unread));
        actions.add(() -> setChatRead(entry, !unread));
        if (!entry.isGroup()) {
            labels.add(getString(R.string.delete));
            actions.add(() -> confirmDeleteChatroom(entry.getChatroom()));
        }

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.chat_options)
                .setItems(labels.toArray(new CharSequence[0]),
                        (dialog, which) -> actions.get(which).run())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private boolean togglePin(ChatListEntry entry, boolean pinned) {
        if (!pinned) {
            chatPrefsRepository.setPinned(myUserId, entry.getId(), false);
            return true;
        }
        int pinnedCount = 0;
        for (ChatPrefs pref : ChatNotificationPrefs.snapshot().values()) {
            if (pref.isPinned()) {
                pinnedCount++;
            }
        }
        if (pinnedCount >= ChatListMerger.MAX_PINNED) {
            AndroidUtil.showToast(requireContext(), R.string.max_pinned_chats);
            return false;
        }
        chatPrefsRepository.setPinned(myUserId, entry.getId(), true);
        return true;
    }

    private void setArchivedWithUndo(ChatListEntry entry, boolean archived) {
        chatPrefsRepository.setArchived(myUserId, entry.getId(), archived);
        if (!archived) {
            return;
        }
        View root = requireActivity().findViewById(R.id.main_root);
        if (root == null) {
            root = getView();
        }
        if (root == null) {
            return;
        }
        Snackbar snackbar = Snackbar.make(root, R.string.chat_archived, Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, v ->
                        chatPrefsRepository.setArchived(myUserId, entry.getId(), false));
        View bottomNav = requireActivity().findViewById(R.id.bottom_navigation);
        if (bottomNav != null) {
            snackbar.setAnchorView(bottomNav);
        }
        snackbar.show();
    }

    private void showMuteDialogForChat(ChatListEntry entry, boolean muted) {
        CharSequence[] options = {
                getString(R.string.mute_off),
                getString(R.string.mute_eight_hours),
                getString(R.string.mute_seven_days),
                getString(R.string.mute_always)
        };
        String legacyKey = entry.isGroup() ? entry.getId()
                : otherUserId(entry.getChatroom().getUserIds(), myUserId);
        new AlertDialog.Builder(requireContext())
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
                    if (expiry == 0L) {
                        ChatNotificationPrefs.unmute(requireContext(), entry.getId(), legacyKey);
                    } else {
                        ChatNotificationPrefs.mute(requireContext(), entry.getId(), legacyKey, expiry);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void setChatRead(ChatListEntry entry, boolean read) {
        if (entry.isGroup()) {
            if (read) {
                groupRepository.markGroupRead(entry.getId(), myUserId, task -> { });
            } else {
                groupRepository.markGroupUnread(entry.getId(), myUserId, task -> { });
            }
        } else if (read) {
            chatroomRepository.markChatroomRead(entry.getId(), myUserId, task -> { });
        } else {
            chatroomRepository.markChatroomUnread(entry.getId(), myUserId, task -> { });
        }
    }

    // ------------------------------------------------------------------
    // Status tray
    // ------------------------------------------------------------------

    void loadStatuses() {
        String me = authRepository.currentUserId();
        if (me == null || statusRepository == null) {
            return;
        }
        statusRepository.chatContacts().addOnSuccessListener(contacts -> {
            cachedContacts = contacts;
            List<String> owners = new ArrayList<>();
            owners.add(me);
            for (StatusRepository.Contact contact : contacts) {
                if (!owners.contains(contact.userId)) {
                    owners.add(contact.userId);
                }
            }

            long now = System.currentTimeMillis();
            List<Task<?>> phaseOne = new ArrayList<>();
            for (String owner : owners) {
                phaseOne.add(statusRepository.activeStatuses(owner, now).continueWith(task -> {
                    if (task.isSuccessful()) {
                        return task.getResult();
                    }
                    // A blocked person's statuses are denied by rules: treat as no status.
                    if (!isPermissionDenied(task.getException())) {
                        Log.e(TAG, "Failed to load statuses for " + owner + ": " + task.getException());
                    }
                    return null;
                }));
            }
            phaseOne.add(userRepository.getUserReference(me).get()
                    .continueWith(task -> task.isSuccessful() ? task.getResult() : null));

            Tasks.whenAllSuccess(phaseOne)
                    .addOnSuccessListener(results -> {
                        Map<String, List<StatusItem>> byOwner = new HashMap<>();
                        for (int i = 0; i < owners.size(); i++) {
                            List<StatusItem> items = new ArrayList<>();
                            Object result = results.get(i);
                            if (result instanceof QuerySnapshot) {
                                for (DocumentSnapshot snapshot : ((QuerySnapshot) result).getDocuments()) {
                                    StatusItem item = StatusItem.from(snapshot);
                                    if (!item.isExpired(now)) {
                                        items.add(item);
                                    }
                                }
                            }
                            StatusItem.sortNewestFirst(items);
                            byOwner.put(owners.get(i), items);
                        }
                        Object meResult = results.get(results.size() - 1);
                        if (meResult instanceof DocumentSnapshot) {
                            DocumentSnapshot snapshot = (DocumentSnapshot) meResult;
                            UserModel current = snapshot.exists() ? snapshot.toObject(UserModel.class) : null;
                            myProfilePic = current != null ? current.getProfilePic() : null;
                        }
                        loadSeenFlags(me, owners, byOwner);
                    })
                    .addOnFailureListener(e ->
                            Log.e(TAG, "Failed to load statuses: " + e.getMessage()));
        }).addOnFailureListener(e ->
                Log.e(TAG, "Failed to load chat contacts: " + e.getMessage()));
    }

    /** Second phase: one read per peer's latest status to color the tray ring. */
    private void loadSeenFlags(String me, List<String> owners,
                               Map<String, List<StatusItem>> byOwner) {
        List<String> seenOwners = new ArrayList<>();
        List<String> seenStatusIds = new ArrayList<>();
        for (String owner : owners) {
            if (me.equals(owner)) {
                continue;
            }
            List<StatusItem> items = byOwner.get(owner);
            if (items != null && !items.isEmpty()) {
                seenOwners.add(owner);
                seenStatusIds.add(items.get(0).getStatusId());
            }
        }

        if (seenOwners.isEmpty()) {
            publishStatusEntries(me, byOwner, new HashMap<>());
            return;
        }

        List<Task<?>> viewTasks = new ArrayList<>();
        for (int i = 0; i < seenOwners.size(); i++) {
            String owner = seenOwners.get(i);
            String statusId = seenStatusIds.get(i);
            viewTasks.add(statusRepository.getView(owner, statusId, me).continueWith(task ->
                    task.isSuccessful() ? task.getResult() : null));
        }
        Tasks.whenAllSuccess(viewTasks)
                .addOnSuccessListener(results -> {
                    Map<String, Boolean> seen = new HashMap<>();
                    for (int i = 0; i < seenOwners.size(); i++) {
                        Object result = results.get(i);
                        seen.put(seenOwners.get(i),
                                result instanceof DocumentSnapshot && ((DocumentSnapshot) result).exists());
                    }
                    publishStatusEntries(me, byOwner, seen);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to load status views: " + e.getMessage());
                    publishStatusEntries(me, byOwner, new HashMap<>());
                });
    }

    private void publishStatusEntries(String me, Map<String, List<StatusItem>> byOwner,
                                      Map<String, Boolean> seen) {
        if (!isAdded() || getContext() == null || statusAdapter == null) {
            return;
        }
        List<StatusAdapter.Entry> entries = new ArrayList<>();
        List<StatusItem> mine = byOwner.get(me);
        StatusItem myLatest = mine == null || mine.isEmpty() ? null : mine.get(0);
        entries.add(new StatusAdapter.Entry(me, getString(R.string.my_status), myProfilePic,
                null, myLatest, myLatest != null, true));

        for (StatusRepository.Contact contact : cachedContacts) {
            List<StatusItem> items = byOwner.get(contact.userId);
            if (items == null || items.isEmpty()) {
                continue;
            }
            boolean hasSeen = Boolean.TRUE.equals(seen.get(contact.userId));
            entries.add(new StatusAdapter.Entry(contact.userId, contact.name, contact.profilePic,
                    contact.chatroomId, items.get(0), hasSeen, false));
        }
        statusAdapter.setEntries(entries);
        statusRecyclerView.setVisibility(View.VISIBLE);
    }

    private List<StatusRepository.Contact> cachedContacts = new ArrayList<>();

    private void openStatusEntry(StatusAdapter.Entry entry) {
        if (entry.mine && entry.latest == null) {
            openComposer();
            return;
        }
        Intent intent = new Intent(requireContext(), StatusViewerActivity.class);
        intent.putExtra(StatusViewerActivity.EXTRA_OWNER_ID, entry.ownerId);
        intent.putExtra(StatusViewerActivity.EXTRA_OWNER_NAME, entry.name);
        intent.putExtra(StatusViewerActivity.EXTRA_OWNER_PIC, entry.profilePic);
        intent.putExtra(StatusViewerActivity.EXTRA_CHATROOM_ID, entry.chatroomId);
        intent.putExtra(StatusViewerActivity.EXTRA_IS_MINE, entry.mine);
        intent.putExtra(StatusViewerActivity.EXTRA_START_INDEX, 0);
        // Reuse the existing UserModel intent contract for reply-in-chat.
        intent.putExtra("username", entry.name);
        intent.putExtra("userId", entry.ownerId);
        startActivity(intent);
    }

    private void openComposer() {
        StatusComposerDialog dialog = new StatusComposerDialog();
        dialog.setOnStatusPostedListener(this::loadStatuses);
        dialog.show(getParentFragmentManager(), "StatusComposerDialog");
    }

    private void confirmDeleteChatroom(ChatroomModel model) {
        String otherName = model.getOtherUserName(authRepository.currentUserId());
        String target = otherName != null
                ? getString(R.string.delete_conversation_with, otherName) : "";
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.delete_chat_title)
                .setMessage(getString(R.string.delete_chat_message, target))
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        chatroomRepository.deleteChatroom(model.getChatroomId(), task -> {
                            if (getContext() == null) {
                                return;
                            }
                            Toast.makeText(getContext(),
                                    task.isSuccessful()
                                            ? R.string.chat_deleted : R.string.failed_delete_chat,
                                    Toast.LENGTH_SHORT).show();
                        }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private class ChatSwipeCallback extends ItemTouchHelper.SimpleCallback {

        private boolean hapticFired;

        ChatSwipeCallback() {
            super(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT);
        }

        @Override
        public boolean onMove(@NonNull RecyclerView recyclerView,
                              @NonNull RecyclerView.ViewHolder viewHolder,
                              @NonNull RecyclerView.ViewHolder target) {
            return false;
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            hapticFired = false;
            int position = viewHolder.getBindingAdapterPosition();
            ChatListEntry entry = adapter == null ? null : adapter.entryAt(position);
            if (entry == null || myUserId == null) {
                return;
            }
            if (direction == ItemTouchHelper.RIGHT) {
                ChatPrefs pref = ChatNotificationPrefs.snapshot().get(entry.getId());
                boolean pinned = pref != null && pref.isPinned();
                if (!togglePin(entry, !pinned) && position != RecyclerView.NO_POSITION) {
                    adapter.notifyItemChanged(position);
                }
            } else if (direction == ItemTouchHelper.LEFT) {
                setArchivedWithUndo(entry, true);
            }
        }

        @Override
        public void clearView(@NonNull RecyclerView recyclerView,
                              @NonNull RecyclerView.ViewHolder viewHolder) {
            super.clearView(recyclerView, viewHolder);
            hapticFired = false;
        }

        @Override
        public float getSwipeThreshold(@NonNull RecyclerView.ViewHolder viewHolder) {
            return 0.75f;
        }

        @Override
        public float getSwipeEscapeVelocity(float defaultValue) {
            // shortcut: distance-only commit prevents accidental diagonal scroll swipes,
            // upgrade if fast flick gestures are wanted later.
            return Float.MAX_VALUE;
        }

        @Override
        public void onChildDraw(@NonNull Canvas canvas, @NonNull RecyclerView recyclerView,
                                @NonNull RecyclerView.ViewHolder viewHolder,
                                float dX, float dY, int actionState,
                                boolean isCurrentlyActive) {
            super.onChildDraw(canvas, recyclerView, viewHolder, dX, dY, actionState,
                    isCurrentlyActive);
            Context context = getContext();
            if (context == null || actionState != ItemTouchHelper.ACTION_STATE_SWIPE || dX == 0f) {
                return;
            }
            View itemView = viewHolder.itemView;
            boolean pin = dX > 0f;
            int background = themeColor(context, pin
                    ? com.google.android.material.R.attr.colorPrimaryContainer
                    : com.google.android.material.R.attr.colorSecondaryContainer);
            int foreground = themeColor(context, pin
                    ? com.google.android.material.R.attr.colorOnPrimaryContainer
                    : com.google.android.material.R.attr.colorOnSecondaryContainer);
            float left = pin ? itemView.getLeft() : itemView.getRight() + dX;
            float right = pin ? itemView.getLeft() + dX : itemView.getRight();
            canvas.save();
            canvas.clipRect(left, itemView.getTop(), right, itemView.getBottom());
            canvas.drawColor(background);
            canvas.restore();

            int size = context.getResources().getDimensionPixelSize(R.dimen.icon_size_medium);
            int padding = context.getResources().getDimensionPixelSize(R.dimen.spacing_4);
            if (Math.abs(dX) >= size) {
                Drawable icon = ContextCompat.getDrawable(context,
                        pin ? R.drawable.ic_pin : R.drawable.ic_archive);
                if (icon != null) {
                    icon = DrawableCompat.wrap(icon).mutate();
                    DrawableCompat.setTint(icon, foreground);
                    int iconLeft = pin ? itemView.getLeft() + padding
                            : itemView.getRight() - padding - size;
                    int top = itemView.getTop() + (itemView.getHeight() - size) / 2;
                    icon.setBounds(iconLeft, top, iconLeft + size, top + size);
                    icon.draw(canvas);
                }
            }
            if (isCurrentlyActive && !hapticFired
                    && Math.abs(dX) >= itemView.getWidth() * getSwipeThreshold(viewHolder)) {
                itemView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY,
                        HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                hapticFired = true;
            }
        }

        private int themeColor(Context context, int attribute) {
            TypedValue value = new TypedValue();
            context.getTheme().resolveAttribute(attribute, value, true);
            return value.data;
        }
    }

    void showLoading() {
        if (loadingProgress != null) loadingProgress.setVisibility(View.VISIBLE);
        if (loadingPlaceholder != null && loadingPlaceholder.getVisibility() != View.VISIBLE) {
            loadingPlaceholder.setVisibility(View.VISIBLE);
            loadingPlaceholder.startAnimation(loadingPulse);
        }
        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
        if (emptyState != null) emptyState.setVisibility(View.GONE);
    }

    void hideLoading() {
        if (loadingProgress != null) loadingProgress.setVisibility(View.GONE);
        if (loadingPlaceholder != null) {
            loadingPlaceholder.setVisibility(View.GONE);
            loadingPlaceholder.clearAnimation();
        }
    }

    void showEmptyState() {
        if (emptyState != null) emptyState.setVisibility(View.VISIBLE);
        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
    }

    void hideEmptyState() {
        if (emptyState != null) emptyState.setVisibility(View.GONE);
        if (recyclerView != null) recyclerView.setVisibility(View.VISIBLE);
    }

    @Override
    public void onStart() {
        super.onStart();
        blockedUsers.start(blocked -> publishChatList());
        String me = authRepository != null ? authRepository.currentUserId() : null;
        if (me != null && chatroomsListener == null) {
            ChatNotificationPrefs.startObserving(me, this::publishChatList);
            startChatListeners(me);
        }
    }

    @Override
    public void onStop() {
        blockedUsers.stop();
        stopChatListeners();
        ChatNotificationPrefs.stopObserving();
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        stopChatListeners();
        ChatNotificationPrefs.stopObserving();
        if (loadingPlaceholder != null) loadingPlaceholder.clearAnimation();
        if (isAdded()) {
            requireActivity().setTitle(R.string.chats);
        }
        adapter = null;
        super.onDestroyView();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter != null) adapter.notifyDataSetChanged();
        // onViewCreated already performed the first load; later resumes refresh
        // the seen rings after a status is opened.
        if (hasResumedOnce && statusRepository != null) {
            loadStatuses();
        }
        hasResumedOnce = true;
    }
}
