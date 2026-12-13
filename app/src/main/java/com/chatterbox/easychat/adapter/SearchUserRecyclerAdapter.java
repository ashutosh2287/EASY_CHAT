package com.chatterbox.easychat.adapter;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.ChatActivity;
import com.chatterbox.easychat.ChatroomIdGenerator;
import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.ChatroomRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Shared result rows for user search, chat start, and group member selection. */
public class SearchUserRecyclerAdapter
        extends ListAdapter<UserModel, SearchUserRecyclerAdapter.UserModelViewHolder> {

    public interface SelectionListener {
        void onSelectionChanged(UserModel user, boolean selected);
    }

    private final Context context;
    private final AuthRepository authRepository;
    private final UserRepository userRepository;
    private final SelectionListener selectionListener;
    private final Set<String> selectedIds = new HashSet<>();
    /** Users already in a group: visible in search but not selectable. */
    private final Set<String> disabledIds = new HashSet<>();
    private UserModel currentUserModel;

    public SearchUserRecyclerAdapter(@NonNull List<UserModel> users, Context context) {
        this(users, context, null);
    }

    public SearchUserRecyclerAdapter(@NonNull List<UserModel> users, Context context,
                                     SelectionListener listener) {
        super(new UserDiffCallback());
        this.context = context;
        this.selectionListener = listener;
        this.authRepository = new AuthRepository();
        this.userRepository = new UserRepository();
        setHasStableIds(true);
        submitList(users);
        fetchCurrentUser();
    }

    /** Replaces the current result list with a diffed submission. */
    public void submitUsers(List<UserModel> next) {
        submitList(next == null ? new ArrayList<>() : next);
    }

    /** Keeps the row checkmarks in sync when a chip is removed from the selection. */
    public void setSelectedIds(java.util.Collection<String> ids) {
        selectedIds.clear();
        if (ids != null) {
            selectedIds.addAll(ids);
        }
        rebindSelected();
    }

    /** Blocks re-adding current members when the rows are used in group info. */
    public void setDisabledIds(java.util.Collection<String> ids) {
        disabledIds.clear();
        if (ids != null) {
            disabledIds.addAll(ids);
        }
        rebindSelected();
    }

    private void rebindSelected() {
        List<UserModel> current = getCurrentList();
        if (current == null) {
            return;
        }
        for (int i = 0; i < current.size(); i++) {
            String id = current.get(i).getUserId();
            if (id != null && (selectedIds.contains(id) || disabledIds.contains(id))) {
                notifyItemChanged(i);
            }
        }
    }

    private void fetchCurrentUser() {
        String currentUserId = authRepository.currentUserId();
        if (currentUserId != null) {
            userRepository.getUser(currentUserId, new OnCompleteListener<DocumentSnapshot>() {
                @Override
                public void onComplete(@NonNull com.google.android.gms.tasks.Task<DocumentSnapshot> task) {
                    if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                        currentUserModel = task.getResult().toObject(UserModel.class);
                    }
                }
            });
        }
    }

    @Override
    public void onBindViewHolder(@NonNull UserModelViewHolder holder, int position) {
        onBindViewHolder(holder, position, List.of());
    }

    @Override
    public void onBindViewHolder(@NonNull UserModelViewHolder holder, int position,
                                 @NonNull List<Object> payloads) {
        UserModel model = getItem(position);
        String username = model.getUsername();
        String currentUserId = authRepository.currentUserId();
        if (currentUserId != null && Objects.equals(currentUserId, model.getUserId())) {
            username += " (Me)";
        }

        holder.usernameText.setText(username);
        holder.profilePic.setUser(model.getUserId(), model.getUsername());

        boolean isSelected = selectionListener != null
                && model.getUserId() != null && selectedIds.contains(model.getUserId());
        holder.selectionCheck.setVisibility(isSelected ? View.VISIBLE : View.GONE);

        holder.itemView.setOnClickListener(v -> {
            if (selectionListener != null) {
                String targetId = model.getUserId();
                if (targetId == null || currentUserId == null) {
                    AndroidUtil.showToast(context, R.string.not_signed_in);
                    return;
                }
                if (targetId.equals(currentUserId)) {
                    AndroidUtil.showToast(context, R.string.group_self_member);
                    return;
                }
                if (disabledIds.contains(targetId)) {
                    AndroidUtil.showToast(context, R.string.group_already_member);
                    return;
                }

                boolean nowSelected;
                if (selectedIds.contains(targetId)) {
                    selectedIds.remove(targetId);
                    nowSelected = false;
                } else {
                    selectedIds.add(targetId);
                    nowSelected = true;
                }
                holder.selectionCheck.setVisibility(nowSelected ? View.VISIBLE : View.GONE);
                selectionListener.onSelectionChanged(model, nowSelected);
                return;
            }

            if (currentUserId == null || model.getUserId() == null) {
                Log.e("SearchAdapter", "User IDs are null, cannot create chat");
                AndroidUtil.showToast(context, R.string.not_signed_in);
                return;
            }
            if (currentUserModel == null) {
                Log.e("SearchAdapter", "Current user model not loaded yet");
                AndroidUtil.showToast(context, R.string.loading_profile);
                fetchCurrentUser();
                return;
            }

            String chatroomId = ChatroomIdGenerator.getChatroomId(currentUserId, model.getUserId());

            ChatroomModel chatroomModel = new ChatroomModel();
            chatroomModel.setChatroomId(chatroomId);
            chatroomModel.setUserIds(Arrays.asList(currentUserId, model.getUserId()));
            chatroomModel.setLastMessage("");
            chatroomModel.setLastMessageSenderId("");

            Map<String, String> names = new HashMap<>();
            Map<String, String> pics = new HashMap<>();
            names.put(currentUserId, model.getUsername());
            names.put(model.getUserId(), currentUserModel.getUsername());
            pics.put(currentUserId, model.getProfilePic());
            pics.put(model.getUserId(), currentUserModel.getProfilePic());
            chatroomModel.setOtherUserNames(names);
            chatroomModel.setOtherUserProfilePics(pics);

            ChatroomRepository chatroomRepository = new ChatroomRepository();
            chatroomRepository.createChatroomSafely(chatroomModel,
                    new OnCompleteListener<DocumentSnapshot>() {
                        @Override
                        public void onComplete(@NonNull com.google.android.gms.tasks.Task<DocumentSnapshot> task) {
                            if (task.isSuccessful()) {
                                Log.d("Chatroom", "Chatroom created/updated");
                            } else {
                                Log.e("Chatroom", "Failed to create chatroom", task.getException());
                                AndroidUtil.showToast(context, R.string.failed_start_chat);
                            }
                        }
                    });

            Intent intent = new Intent(context, ChatActivity.class);
            AndroidUtil.passUserModelAsIntent(intent, model);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        });
    }

    @NonNull
    @Override
    public UserModelViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.search_user_recycler_row, parent, false);
        return new UserModelViewHolder(view);
    }

    @Override
    public int getItemCount() {
        return super.getItemCount();
    }

    @Override
    public long getItemId(int position) {
        String id = getItem(position).getUserId();
        return id == null ? position : id.hashCode();
    }

    static class UserModelViewHolder extends RecyclerView.ViewHolder {
        final TextView usernameText;
        final AvatarView profilePic;
        final ImageView selectionCheck;

        UserModelViewHolder(@NonNull View itemView) {
            super(itemView);
            usernameText = itemView.findViewById(R.id.user_name_text);
            profilePic = itemView.findViewById(R.id.profile_pic_image_view);
            selectionCheck = itemView.findViewById(R.id.member_selected_check);
        }
    }

    /** Diffs users by userId; content = username/profilePic. */
    private static final class UserDiffCallback extends DiffUtil.ItemCallback<UserModel> {

        @Override
        public boolean areItemsTheSame(@NonNull UserModel oldItem, @NonNull UserModel newItem) {
            String oldId = oldItem.getUserId();
            String newId = newItem.getUserId();
            return oldId != null && oldId.equals(newId);
        }

        @Override
        public boolean areContentsTheSame(@NonNull UserModel oldItem, @NonNull UserModel newItem) {
            return Objects.equals(oldItem.getUsername(), newItem.getUsername())
                    && Objects.equals(oldItem.getProfilePic(), newItem.getProfilePic());
        }
    }
}
