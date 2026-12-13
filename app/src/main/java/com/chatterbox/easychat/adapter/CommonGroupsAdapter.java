package com.chatterbox.easychat.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.ui.AvatarView;

import java.util.ArrayList;
import java.util.List;

/** Compact list of groups shared by two users. */
public class CommonGroupsAdapter extends ListAdapter<GroupModel, CommonGroupsAdapter.ViewHolder> {

    public interface OnGroupClickListener {
        void onGroupClick(GroupModel group);
    }

    private final OnGroupClickListener listener;

    public CommonGroupsAdapter(OnGroupClickListener listener) {
        super(GROUP_DIFF);
        this.listener = listener;
        setHasStableIds(true);
    }

    public void setGroups(List<GroupModel> groups) {
        submitList(groups == null ? new ArrayList<>() : groups);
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
        GroupModel group = getItem(position);
        holder.name.setText(group.getName());
        List<String> members = group.getMembers();
        holder.members.setText(holder.itemView.getContext().getString(
                R.string.group_members_count, members == null ? 0 : members.size()));

        holder.avatar.setGroup(group.getGroupId(), group.getName(), group.getPhotoUrl());
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onGroupClick(group);
            }
        });
    }

    @Override
    public long getItemId(int position) {
        GroupModel group = getItem(position);
        return group.getGroupId() != null ? group.getGroupId().hashCode() : position;
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final AvatarView avatar;
        final TextView name;
        final TextView members;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.group_avatar);
            name = itemView.findViewById(R.id.group_name_text);
            members = itemView.findViewById(R.id.group_members_text);
        }
    }

    private static final DiffUtil.ItemCallback<GroupModel> GROUP_DIFF =
            new DiffUtil.ItemCallback<GroupModel>() {
                @Override
                public boolean areItemsTheSame(@NonNull GroupModel oldItem,
                                               @NonNull GroupModel newItem) {
                    return oldItem.getGroupId() != null
                            && oldItem.getGroupId().equals(newItem.getGroupId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull GroupModel oldItem,
                                                  @NonNull GroupModel newItem) {
                    return oldItem.getGroupId().equals(newItem.getGroupId())
                            && java.util.Objects.equals(oldItem.getName(), newItem.getName())
                            && java.util.Objects.equals(oldItem.getPhotoUrl(),
                            newItem.getPhotoUrl())
                            && java.util.Objects.equals(oldItem.getMembers(),
                            newItem.getMembers());
                }
            };
}
