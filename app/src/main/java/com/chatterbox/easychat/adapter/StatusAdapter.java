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
import com.chatterbox.easychat.model.StatusItem;

import java.util.ArrayList;
import java.util.List;

/** Horizontal status tray above the recent-chat list. */
public class StatusAdapter extends RecyclerView.Adapter<StatusAdapter.StatusViewHolder> {

    public static class Entry {
        public final String ownerId;
        public final String name;
        public final String profilePic;
        public final String chatroomId;
        public final StatusItem latest;
        public final boolean seen;
        public final boolean mine;

        public Entry(String ownerId, String name, String profilePic, String chatroomId,
                     StatusItem latest, boolean seen, boolean mine) {
            this.ownerId = ownerId;
            this.name = name;
            this.profilePic = profilePic;
            this.chatroomId = chatroomId;
            this.latest = latest;
            this.seen = seen;
            this.mine = mine;
        }
    }

    public interface OnStatusEntryClickListener {
        void onStatusEntryClick(Entry entry);
    }

    static class StatusViewHolder extends RecyclerView.ViewHolder {
        final View ringFrame;
        final ImageView avatar;
        final ImageView addBadge;
        final TextView name;

        StatusViewHolder(@NonNull View itemView) {
            super(itemView);
            ringFrame = itemView.findViewById(R.id.status_ring_frame);
            avatar = itemView.findViewById(R.id.status_avatar);
            addBadge = itemView.findViewById(R.id.status_add_badge);
            name = itemView.findViewById(R.id.status_name);
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private OnStatusEntryClickListener listener;

    public void setOnStatusEntryClickListener(OnStatusEntryClickListener listener) {
        this.listener = listener;
    }

    public void setEntries(List<Entry> newEntries) {
        entries.clear();
        if (newEntries != null) {
            entries.addAll(newEntries);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public StatusViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.status_tray_item, parent, false);
        return new StatusViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull StatusViewHolder holder, int position) {
        Entry entry = entries.get(position);
        holder.name.setText(entry.name);
        holder.ringFrame.setBackgroundResource(entry.seen
                ? R.drawable.status_ring_seen : R.drawable.status_ring_unseen);
        holder.addBadge.setVisibility(entry.mine && entry.latest == null ? View.VISIBLE : View.GONE);

        Glide.with(holder.avatar)
                .load(entry.profilePic)
                .circleCrop()
                .placeholder(R.drawable.ic_person_placeholder)
                .error(R.drawable.ic_person_placeholder)
                .into(holder.avatar);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onStatusEntryClick(entry);
            }
        });
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }
}
