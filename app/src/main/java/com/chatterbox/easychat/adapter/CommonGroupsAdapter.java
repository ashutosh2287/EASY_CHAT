package com.chatterbox.easychat.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.GroupModel;

import java.util.ArrayList;
import java.util.List;

/** Compact list of groups shared by two users. */
public class CommonGroupsAdapter extends RecyclerView.Adapter<CommonGroupsAdapter.ViewHolder> {

    public interface OnGroupClickListener {
        void onGroupClick(GroupModel group);
    }

    private final List<GroupModel> groups = new ArrayList<>();
    private final OnGroupClickListener listener;

    public CommonGroupsAdapter(OnGroupClickListener listener) {
        this.listener = listener;
    }

    public void setGroups(List<GroupModel> groups) {
        this.groups.clear();
        if (groups != null) {
            this.groups.addAll(groups);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.common_group_row, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        GroupModel group = groups.get(position);
        holder.name.setText(group.getName());
        List<String> members = group.getMembers();
        holder.members.setText(holder.itemView.getContext().getString(
                R.string.group_members_count, members == null ? 0 : members.size()));

        String photoUrl = group.getPhotoUrl();
        if (photoUrl == null || photoUrl.isEmpty()) {
            holder.avatar.setImageResource(R.drawable.ic_group);
        } else {
            Glide.with(holder.avatar)
                    .load(photoUrl)
                    .circleCrop()
                    .placeholder(R.drawable.ic_group)
                    .error(R.drawable.ic_group)
                    .into(holder.avatar);
        }
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onGroupClick(group);
            }
        });
    }

    @Override
    public int getItemCount() {
        return groups.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView avatar;
        final TextView name;
        final TextView members;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.group_avatar);
            name = itemView.findViewById(R.id.group_name_text);
            members = itemView.findViewById(R.id.group_members_text);
        }
    }
}
