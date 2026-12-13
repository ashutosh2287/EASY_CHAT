package com.chatterbox.easychat.adapter;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.ChatActivity;
import com.google.firebase.Timestamp;
import com.chatterbox.easychat.ProfilePicViewActivity;
import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.PresenceRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.utils.FirebaseUtil;
import com.chatterbox.easychat.utils.Motion;
import com.chatterbox.easychat.utils.MotionTokens;
import com.chatterbox.easychat.utils.TimeFormatUtils;
import com.chatterbox.easychat.utils.UnreadCounts;
import com.firebase.ui.firestore.FirestoreRecyclerAdapter;
import com.firebase.ui.firestore.FirestoreRecyclerOptions;
import com.google.firebase.firestore.DocumentReference;

import java.util.List;
import java.util.Objects;

public class RecentChatRecyclerAdapter extends FirestoreRecyclerAdapter<ChatroomModel, RecentChatRecyclerAdapter.ChatroomModelViewHolder> {

    /** Long-press callback used to delete a conversation. */
    public interface OnChatroomLongClickListener {
        void onChatroomLongClick(ChatroomModel model);
    }

    Context context;
    AuthRepository authRepository;
    private OnChatroomLongClickListener longClickListener;

    public RecentChatRecyclerAdapter(@NonNull FirestoreRecyclerOptions<ChatroomModel> options, Context context) {
        super(options);
        this.context = context;
        this.authRepository = new AuthRepository();
    }

    public void setOnChatroomLongClickListener(OnChatroomLongClickListener listener) {
        this.longClickListener = listener;
    }

    @Override
    protected void onBindViewHolder(@NonNull ChatroomModelViewHolder holder, int position, @NonNull ChatroomModel model) {
        String currentUserId = authRepository.currentUserId();
        String otherUserId = getOtherUserId(model.getUserIds(), currentUserId);
        String otherUserName = model.getOtherUserName(currentUserId);
        String otherUserProfilePic = model.getOtherUserProfilePic(currentUserId);
        // Pass the real document ID so legacy (non-canonical) rooms open their
        // existing messages instead of creating an empty duplicate.
        String chatroomId = getSnapshots().getSnapshot(position).getId();

        if (model.hasOtherUserMetadata(currentUserId)) {
            bindWithDenormalizedData(holder, model, otherUserId, otherUserName, otherUserProfilePic, chatroomId);
        } else {
            bindWithFetch(holder, model, otherUserId, chatroomId);
        }
        bindUnreadBadge(holder, model, currentUserId);
        fetchLastSeen(holder, otherUserId);
        holder.itemView.setOnLongClickListener(v -> {
            if (longClickListener != null) {
                longClickListener.onChatroomLongClick(model);
                return true;
            }
            return false;
        });
    }

    /** Shows the stored unread count; the writer only increments the recipient's key. */
    private void bindUnreadBadge(ChatroomModelViewHolder holder, ChatroomModel model, String currentUserId) {
        String label = UnreadCounts.label(model.getUnreadCount(currentUserId));
        if (!label.isEmpty()) {
            holder.unreadBadge.setText(label);
            holder.unreadBadge.setVisibility(View.VISIBLE);
        } else {
            holder.unreadBadge.setVisibility(View.GONE);
        }
    }

    /** Shows "Online" or the last-seen time below the other user's name (best effort). */
    private void fetchLastSeen(ChatroomModelViewHolder holder, String otherUserId) {
        if (otherUserId == null) {
            holder.lastSeenText.setVisibility(View.GONE);
            return;
        }
        new PresenceRepository().getLastSeen(otherUserId, task -> {
            Timestamp lastSeen = task.isSuccessful() ? task.getResult() : null;
            String status = UserRepository.formatLastSeen(lastSeen);
            if (status != null) {
                holder.lastSeenText.setText(status);
                holder.lastSeenText.setVisibility(View.VISIBLE);
            } else {
                holder.lastSeenText.setVisibility(View.GONE);
            }
        });
    }

    void bindWithDenormalizedData(ChatroomModelViewHolder holder, ChatroomModel model, String otherUserId,
                                  String otherUserName, String otherUserProfilePic, String chatroomId) {
        boolean lastMessageSentByMe = Objects.equals(authRepository.currentUserId(), model.getLastMessageSenderId());

        holder.usernameText.setText(otherUserName);
        holder.lastMessageText.setText(lastMessageSentByMe
                ? "You : " + model.getLastMessage()
                : model.getLastMessage());
        holder.lastMessageTime.setText(TimeFormatUtils.formatRecentTime(model.getLastMessageTimestamp()));

        holder.profilePic.setUser(otherUserId, otherUserName);

        UserModel otherUserModel = new UserModel();
        otherUserModel.setUserId(otherUserId);
        otherUserModel.setUsername(otherUserName);
        otherUserModel.setProfilePic(otherUserProfilePic);
        setClickListeners(holder, otherUserModel, otherUserProfilePic, chatroomId);
    }

    void bindWithFetch(ChatroomModelViewHolder holder, ChatroomModel model, String otherUserId,
                       String chatroomId) {
        if (otherUserId == null) {
            return;
        }
        DocumentReference otherUserRef = FirebaseUtil.getOtherUserFromChatroom(model.getUserIds());
        if (otherUserRef == null) {
            return;
        }
        otherUserRef.get().addOnCompleteListener(task -> {
                    if (!task.isSuccessful() || task.getResult() == null) {
                        return;
                    }
                    UserModel otherUserModel = task.getResult().toObject(UserModel.class);
                    if (otherUserModel == null) {
                        return;
                    }
                    otherUserModel.setUserId(otherUserId);
                    boolean lastMessageSentByMe = Objects.equals(authRepository.currentUserId(), model.getLastMessageSenderId());
                    holder.usernameText.setText(otherUserModel.getUsername());
                    holder.lastMessageText.setText(lastMessageSentByMe
                            ? "You : " + model.getLastMessage()
                            : model.getLastMessage());
                    holder.lastMessageTime.setText(TimeFormatUtils.formatRecentTime(model.getLastMessageTimestamp()));

                    holder.profilePic.setUser(otherUserId, otherUserModel.getUsername());
                    setClickListeners(holder, otherUserModel, otherUserModel.getProfilePic(), chatroomId);
                });
    }

    private void setClickListeners(ChatroomModelViewHolder holder, UserModel otherUserModel,
                                   String profilePicUrl, String chatroomId) {
        holder.profilePic.setOnClickListener(v -> {
            Intent intent = new Intent(context, ProfilePicViewActivity.class);
            intent.putExtra("imgUrl", profilePicUrl);
            intent.putExtra("uid", otherUserModel.getUserId());
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (profilePicUrl != null && !profilePicUrl.isEmpty() && Motion.enabled(context)
                    && context instanceof android.app.Activity) {
                holder.profilePic.setSharedElementTransitionName("profilePic");
                android.app.ActivityOptions options = android.app.ActivityOptions
                        .makeSceneTransitionAnimation((android.app.Activity) context,
                                holder.profilePic.sharedElementView(), "profilePic");
                context.startActivity(intent, options.toBundle());
            } else {
                context.startActivity(intent);
            }
        });

        holder.itemView.setOnClickListener(v -> {
            Intent intent = new Intent(context, ChatActivity.class);
            AndroidUtil.passUserModelAsIntent(intent, otherUserModel);
            if (chatroomId != null) {
                intent.putExtra(ChatActivity.EXTRA_CHATROOM_ID, chatroomId);
            }
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        });
    }

    private String getOtherUserId(List<String> userIds, String currentUserId) {
        if (userIds == null || userIds.size() != 2 || currentUserId == null) {
            return null;
        }
        if (Objects.equals(userIds.get(0), currentUserId)) {
            return userIds.get(1);
        }
        if (Objects.equals(userIds.get(1), currentUserId)) {
            return userIds.get(0);
        }
        return null;
    }

    @NonNull
    @Override
    public ChatroomModelViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // Use the themed parent context so ?attr/... in the row resolves correctly.
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.recent_chat_recycler_row, parent, false);
        return new ChatroomModelViewHolder(view);
    }

    static class ChatroomModelViewHolder extends RecyclerView.ViewHolder {
        TextView usernameText;
        TextView lastMessageText;
        TextView lastMessageTime;
        TextView lastSeenText;
        TextView unreadBadge;
        AvatarView profilePic;

        public ChatroomModelViewHolder(@NonNull View itemView) {
            super(itemView);
            usernameText = itemView.findViewById(R.id.user_name_text);
            lastMessageText = itemView.findViewById(R.id.last_message_text);
            lastMessageTime = itemView.findViewById(R.id.last_message_time_text);
            lastSeenText = itemView.findViewById(R.id.last_seen_text);
            unreadBadge = itemView.findViewById(R.id.unread_badge);
            profilePic = itemView.findViewById(R.id.profile_pic_image_view);
        }
    }
}
