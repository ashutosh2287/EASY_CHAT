package com.chatterbox.easychat.adapter;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.chatterbox.easychat.ChatActivity;
import com.chatterbox.easychat.ChatroomIdGenerator;
import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.ChatroomRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.firebase.ui.firestore.FirestoreRecyclerAdapter;
import com.firebase.ui.firestore.FirestoreRecyclerOptions;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Objects;

public class SearchUserRecyclerAdapter extends FirestoreRecyclerAdapter<UserModel, SearchUserRecyclerAdapter.UserModelViewHolder> {

    Context context;
    AuthRepository authRepository;

    public SearchUserRecyclerAdapter(@NonNull FirestoreRecyclerOptions<UserModel> options, Context context) {
        super(options);
        this.context = context;
        this.authRepository = new AuthRepository();
    }

    @Override
    protected void onBindViewHolder(@NonNull UserModelViewHolder holder, int position, @NonNull UserModel model) {
        String username = model.getUsername();

        if (authRepository.currentUserId() != null && Objects.equals(authRepository.currentUserId(), model.getUserId())) {
            username += " (Me)";
        }

        holder.usernameText.setText(username);

        Glide.with(context)
                .load(model.getProfilePic())
                .placeholder(R.drawable.default_profile_pic)
                .error(R.drawable.default_profile_pic)
                .into(holder.profilePic);

        holder.itemView.setOnClickListener(v -> {
            String currentUserId = authRepository.currentUserId();
            if (currentUserId == null || model.getUserId() == null) {
                Log.e("SearchAdapter", "User IDs are null, cannot create chat");
                return;
            }

            String chatroomId = ChatroomIdGenerator.getChatroomId(currentUserId, model.getUserId());

            ChatroomModel chatroomModel = new ChatroomModel();
            chatroomModel.setChatroomId(chatroomId);
            chatroomModel.setUserIds(java.util.Arrays.asList(currentUserId, model.getUserId()));
            chatroomModel.setLastMessage("");
            chatroomModel.setLastMessageSenderId("");
            chatroomModel.setOtherUserName(model.getUsername());
            chatroomModel.setOtherUserProfilePic(model.getProfilePic());

            ChatroomRepository chatroomRepository = new ChatroomRepository();
            chatroomRepository.createChatroomSafely(chatroomModel,
                    new OnCompleteListener<DocumentSnapshot>() {
                        @Override
                        public void onComplete(@NonNull com.google.android.gms.tasks.Task<com.google.firebase.firestore.DocumentSnapshot> task) {
                            if (task.isSuccessful()) {
                                Log.d("Chatroom", "Chatroom created/updated");
                            } else {
                                Log.e("Chatroom", "Failed to create chatroom", task.getException());
                                AndroidUtil.showToast(context, "Failed to start chat");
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
    public  UserModelViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.search_user_recycler_row,parent,false);
        return new UserModelViewHolder(view);
    }

    static class UserModelViewHolder extends RecyclerView.ViewHolder{
        TextView usernameText;
        ImageView profilePic;

        public UserModelViewHolder(@NonNull View itemView) {
            super(itemView);
            usernameText = itemView.findViewById(R.id.user_name_text);
            profilePic = itemView.findViewById(R.id.profile_pic_image_view);
        }
    }
}
