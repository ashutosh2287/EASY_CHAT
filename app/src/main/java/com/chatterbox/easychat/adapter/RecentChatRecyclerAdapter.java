package com.chatterbox.easychat.adapter;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.chatterbox.easychat.ChatActivity;
import com.chatterbox.easychat.ProfilePicViewActivity;
import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.FirebaseUtil;
import com.firebase.ui.firestore.FirestoreRecyclerAdapter;
import com.firebase.ui.firestore.FirestoreRecyclerOptions;

import java.util.List;
import java.util.Objects;

public class RecentChatRecyclerAdapter extends FirestoreRecyclerAdapter<ChatroomModel, RecentChatRecyclerAdapter.ChatroomModelViewHolder> {

    Context context;
    AuthRepository authRepository;

    public RecentChatRecyclerAdapter(@NonNull FirestoreRecyclerOptions<ChatroomModel> options, Context context) {
        super(options);
        this.context = context;
        this.authRepository = new AuthRepository();
    }

    @Override
    protected void onBindViewHolder(@NonNull ChatroomModelViewHolder holder, int position, @NonNull ChatroomModel model) {
        String currentUserId = authRepository.currentUserId();
        String otherUserId = getOtherUserId(model.getUserIds(), currentUserId);
        String otherUserName = model.getOtherUserName(currentUserId);
        String otherUserProfilePic = model.getOtherUserProfilePic(currentUserId);

        if (model.hasOtherUserMetadata(currentUserId)) {
            bindWithDenormalizedData(holder, model, otherUserId, otherUserName, otherUserProfilePic);
        } else {
            bindWithFetch(holder, model, otherUserId);
        }
    }

    void bindWithDenormalizedData(ChatroomModelViewHolder holder, ChatroomModel model, String otherUserId,
                                  String otherUserName, String otherUserProfilePic) {
        boolean lastMessageSentByMe = Objects.equals(authRepository.currentUserId(), model.getLastMessageSenderId());

        holder.usernameText.setText(otherUserName);
        holder.lastMessageText.setText(lastMessageSentByMe
                ? "You : " + model.getLastMessage()
                : model.getLastMessage());
        holder.lastMessageTime.setText(FirebaseUtil.timestampToString(model.getLastMessageTimestamp()));

        Glide.with(context)
                .load(otherUserProfilePic)
                .circleCrop()
                .placeholder(R.drawable.default_profile_pic)
                .error(R.drawable.default_profile_pic)
                .into(holder.profilePic);

        UserModel otherUserModel = new UserModel();
        otherUserModel.setUserId(otherUserId);
        otherUserModel.setUsername(otherUserName);
        otherUserModel.setProfilePic(otherUserProfilePic);
        setClickListeners(holder, otherUserModel, otherUserProfilePic);
    }

    void bindWithFetch(ChatroomModelViewHolder holder, ChatroomModel model, String otherUserId) {
        if (otherUserId == null) {
            return;
        }
        FirebaseUtil.getOtherUserFromChatroom(model.getUserIds())
                .get().addOnCompleteListener(task -> {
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
                    holder.lastMessageTime.setText(FirebaseUtil.timestampToString(model.getLastMessageTimestamp()));

                    Glide.with(context)
                            .load(otherUserModel.getProfilePic())
                            .circleCrop()
                            .placeholder(R.drawable.default_profile_pic)
                            .error(R.drawable.default_profile_pic)
                            .into(holder.profilePic);
                    setClickListeners(holder, otherUserModel, otherUserModel.getProfilePic());
                });
    }

    private void setClickListeners(ChatroomModelViewHolder holder, UserModel otherUserModel, String profilePicUrl) {
        holder.profilePic.setOnClickListener(v -> {
            Intent intent = new Intent(context, ProfilePicViewActivity.class);
            intent.putExtra("imgUrl", profilePicUrl);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        });

        holder.itemView.setOnClickListener(v -> {
            Intent intent = new Intent(context, ChatActivity.class);
            AndroidUtil.passUserModelAsIntent(intent, otherUserModel);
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
        View view = LayoutInflater.from(context).inflate(R.layout.recent_chat_recycler_row, parent, false);
        return new ChatroomModelViewHolder(view);
    }

    static class ChatroomModelViewHolder extends RecyclerView.ViewHolder {
        TextView usernameText;
        TextView lastMessageText;
        TextView lastMessageTime;
        ImageView profilePic;

        public ChatroomModelViewHolder(@NonNull View itemView) {
            super(itemView);
            usernameText = itemView.findViewById(R.id.user_name_text);
            lastMessageText = itemView.findViewById(R.id.last_message_text);
            lastMessageTime = itemView.findViewById(R.id.last_message_time_text);
            profilePic = itemView.findViewById(R.id.profile_pic_image_view);
        }
    }
}
