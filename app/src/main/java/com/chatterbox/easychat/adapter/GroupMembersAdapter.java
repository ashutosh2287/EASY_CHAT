package com.chatterbox.easychat.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.utils.AvatarResolver;
import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.UserRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Live member list for group info; removal is available to admins only. */
public class GroupMembersAdapter extends RecyclerView.Adapter<GroupMembersAdapter.MemberViewHolder> {

    public interface OnRemoveMemberListener {
        void onRemoveMember(String userId, String userName);
    }

    public interface OnSafetyActionListener {
        void onSafetyAction(String userId, String userName);
    }

    public interface OnRoleToggleListener {
        void onRoleToggle(String userId, String userName, boolean makeAdmin);
    }

    private final Context context;
    private final String myUserId;
    private final UserRepository userRepository = new UserRepository();
    private final List<String> memberIds = new ArrayList<>();
    private final Map<String, UserModel> users = new HashMap<>();
    private GroupModel group;
    private OnRemoveMemberListener removeListener;
    private OnSafetyActionListener safetyListener;
    private OnRoleToggleListener roleListener;

    public GroupMembersAdapter(Context context, String myUserId) {
        this.context = context;
        this.myUserId = myUserId;
    }

    public void setOnRemoveMemberListener(OnRemoveMemberListener listener) {
        this.removeListener = listener;
    }

    public void setOnSafetyActionListener(OnSafetyActionListener listener) {
        this.safetyListener = listener;
    }

    public void setOnRoleToggleListener(OnRoleToggleListener listener) {
        this.roleListener = listener;
    }

    public void setGroup(GroupModel group, List<String> ids) {
        this.group = group;
        memberIds.clear();
        if (ids != null) {
            memberIds.addAll(ids);
        }
        for (String id : memberIds) {
            final String memberId = id;
            userRepository.getUser(memberId, task -> {
                if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                    UserModel user = task.getResult().toObject(UserModel.class);
                    if (user != null) {
                        users.put(memberId, user);
                        notifyDataSetChanged();
                    }
                }
            });
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public MemberViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.group_member_recycler_row, parent, false);
        return new MemberViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MemberViewHolder holder, int position) {
        String memberId = memberIds.get(position);
        UserModel user = users.get(memberId);
        String displayName = user == null || user.getUsername() == null
                ? context.getString(R.string.group_unknown_member) : user.getUsername();
        if (memberId.equals(myUserId)) {
            displayName = context.getString(R.string.group_you) + " (" + displayName + ")";
        }
        final String name = displayName;
        holder.nameText.setText(name);

        AvatarResolver.load(holder.profilePic, memberId, R.drawable.default_profile_pic);

        boolean admin = group != null && group.isAdmin(memberId);
        holder.adminLabel.setVisibility(admin ? View.VISIBLE : View.GONE);

        boolean canToggleRole = group != null && group.isAdmin(myUserId)
                && !memberId.equals(myUserId);
        holder.roleButton.setVisibility(canToggleRole ? View.VISIBLE : View.GONE);
        holder.roleButton.setImageResource(admin
                ? R.drawable.ic_close : R.drawable.ic_person);
        holder.roleButton.setContentDescription(context.getString(admin
                ? R.string.group_remove_admin : R.string.group_make_admin));
        holder.roleButton.setOnClickListener(v -> {
            if (roleListener != null) {
                roleListener.onRoleToggle(memberId, name, !admin);
            }
        });

        boolean canRemove = group != null && group.isAdmin(myUserId) && !memberId.equals(myUserId);
        holder.removeButton.setVisibility(canRemove ? View.VISIBLE : View.GONE);
        holder.removeButton.setOnClickListener(v -> {
            if (removeListener != null) {
                removeListener.onRemoveMember(memberId, name);
            }
        });

        boolean self = memberId.equals(myUserId);
        holder.safetyButton.setVisibility(self ? View.GONE : View.VISIBLE);
        holder.safetyButton.setOnClickListener(v -> {
            if (safetyListener != null) {
                safetyListener.onSafetyAction(memberId, name);
            }
        });
    }

    @Override
    public int getItemCount() {
        return memberIds.size();
    }

    static class MemberViewHolder extends RecyclerView.ViewHolder {
        final ImageView profilePic;
        final TextView nameText;
        final TextView adminLabel;
        final ImageButton roleButton;
        final ImageButton removeButton;
        final ImageButton safetyButton;

        MemberViewHolder(@NonNull View itemView) {
            super(itemView);
            profilePic = itemView.findViewById(R.id.profile_pic_image_view);
            nameText = itemView.findViewById(R.id.member_name_text);
            adminLabel = itemView.findViewById(R.id.member_admin_label);
            roleButton = itemView.findViewById(R.id.member_role_button);
            removeButton = itemView.findViewById(R.id.remove_member_button);
            safetyButton = itemView.findViewById(R.id.member_safety_button);
        }
    }
}
