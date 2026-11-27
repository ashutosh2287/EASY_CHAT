package com.chatterbox.easychat;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.RecentChatsAdapter;
import com.chatterbox.easychat.adapter.StatusAdapter;
import com.chatterbox.easychat.model.ChatListEntry;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.StatusItem;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.ChatroomRepository;
import com.chatterbox.easychat.repository.GroupRepository;
import com.chatterbox.easychat.repository.StatusRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.ChatListMerger;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChatFragment extends Fragment {

    private static final String TAG = "ChatFragment";

    RecyclerView recyclerView;
    RecyclerView statusRecyclerView;
    RecentChatsAdapter adapter;
    StatusAdapter statusAdapter;
    ChatViewModel viewModel;
    View emptyState;
    FloatingActionButton searchFab;
    ProgressBar loadingProgress;
    ChatroomRepository chatroomRepository;
    GroupRepository groupRepository;
    AuthRepository authRepository;
    StatusRepository statusRepository;
    UserRepository userRepository;
    String myProfilePic;
    private boolean hasResumedOnce;

    private ListenerRegistration chatroomsListener;
    private ListenerRegistration groupsListener;
    private final Map<String, ChatroomModel> chatroomsById = new HashMap<>();
    private final Map<String, GroupModel> groupsById = new HashMap<>();
    private boolean chatroomsLoaded;
    private boolean groupsLoaded;

    public ChatFragment() {
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_chat, container, false);
        recyclerView = view.findViewById(R.id.recycler_view);
        emptyState = view.findViewById(R.id.empty_state);
        loadingProgress = view.findViewById(R.id.loading_progress);
        searchFab = view.findViewById(R.id.search_fab);
        searchFab.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SearchUserActivity.class)));
        chatroomRepository = new ChatroomRepository();
        groupRepository = new GroupRepository();
        authRepository = new AuthRepository();
        statusRepository = new StatusRepository();
        userRepository = new UserRepository();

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

        adapter = new RecentChatsAdapter(requireContext(), currentUserId);
        adapter.setOnChatroomClickListener(this::openChatroom);
        adapter.setOnChatroomLongClickListener(this::confirmDeleteChatroom);
        adapter.setOnGroupClickListener(this::openGroup);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerView.setAdapter(adapter);

        stopChatListeners();
        chatroomsById.clear();
        groupsById.clear();
        chatroomsLoaded = false;
        groupsLoaded = false;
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
        if (!isAdded() || adapter == null) {
            return;
        }
        List<ChatListEntry> entries = ChatListMerger.merge(chatroomsById.values(), groupsById.values());
        adapter.setEntries(entries);
        // Do not declare the list empty until both sources have answered once.
        if (chatroomsLoaded && groupsLoaded) {
            viewModel.setState(entries.isEmpty()
                    ? ChatViewModel.ChatViewModelState.EMPTY
                    : ChatViewModel.ChatViewModelState.SUCCESS);
        }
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
                phaseOne.add(statusRepository.activeStatuses(owner, now));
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
            viewTasks.add(statusRepository.getView(seenOwners.get(i), seenStatusIds.get(i), me));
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

    void showLoading() {
        if (loadingProgress != null) loadingProgress.setVisibility(View.VISIBLE);
        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
        if (emptyState != null) emptyState.setVisibility(View.GONE);
    }

    void hideLoading() {
        if (loadingProgress != null) loadingProgress.setVisibility(View.GONE);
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
        String me = authRepository != null ? authRepository.currentUserId() : null;
        if (me != null && chatroomsListener == null) {
            startChatListeners(me);
        }
    }

    @Override
    public void onStop() {
        stopChatListeners();
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        stopChatListeners();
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
