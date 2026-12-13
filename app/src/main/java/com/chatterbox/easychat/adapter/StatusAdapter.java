package com.chatterbox.easychat.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.StatusItem;
import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.ui.StatusRingView;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.storage.FirebaseStorage;

import java.util.List;
import java.util.Objects;

/** Horizontal status tray above the recent-chat list. */
public class StatusAdapter extends ListAdapter<StatusAdapter.Entry, StatusAdapter.StatusViewHolder> {

    /** Payload keys for targeted rebinds (seen state, latest status text). */
    private enum Change {
        SEEN, LATEST
    }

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

    public interface OnStatusEntryListener {
        void onStatusEntryClick(Entry entry);

        void onStatusEntryLongClick(Entry entry);
    }

    static class StatusViewHolder extends RecyclerView.ViewHolder {
        final StatusRingView ringView;
        final AvatarView avatar;
        final ImageView addBadge;
        final TextView name;

        StatusViewHolder(@NonNull View itemView) {
            super(itemView);
            ringView = itemView.findViewById(R.id.status_ring_view);
            avatar = itemView.findViewById(R.id.status_avatar);
            addBadge = itemView.findViewById(R.id.status_add_badge);
            name = itemView.findViewById(R.id.status_name);
        }
    }

    private OnStatusEntryListener listener;

    public StatusAdapter() {
        super(new EntryDiffCallback());
        setHasStableIds(true);
    }

    public void setOnStatusEntryListener(OnStatusEntryListener listener) {
        this.listener = listener;
    }

    /** Replaces the current tray entries with a diffed submission. */
    public void submitEntries(List<Entry> newEntries) {
        submitList(newEntries == null ? new java.util.ArrayList<>() : newEntries);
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
        onBindViewHolder(holder, position, List.of());
    }

    @Override
    public void onBindViewHolder(@NonNull StatusViewHolder holder, int position,
                                 @NonNull List<Object> payloads) {
        Entry entry = getItem(position);
        boolean bindSeen = containsPayload(payloads, Change.SEEN) || payloads.isEmpty();
        boolean bindLatest = containsPayload(payloads, Change.LATEST) || payloads.isEmpty();

        holder.name.setText(entry.name);
        if (bindSeen) {
            holder.ringView.setSeen(entry.seen);
        }
        if (payloads.isEmpty()) {
            holder.ringView.sweepIn();
        }
        if (bindLatest) {
            holder.addBadge.setVisibility(entry.mine && entry.latest == null
                    ? View.VISIBLE : View.GONE);
        }

        bindAvatar(holder, entry);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onStatusEntryClick(entry);
            }
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) {
                listener.onStatusEntryLongClick(entry);
            }
            return true;
        });
    }

    private void bindAvatar(StatusViewHolder holder, Entry entry) {
        if (entry.latest != null && entry.latest.isImage() && entry.latest.getThumbPath() != null) {
            // Load the status thumb from Storage for the tray preview.
            FirebaseStorage.getInstance().getReference(entry.latest.getThumbPath())
                    .getDownloadUrl()
                    .addOnSuccessListener(new OnSuccessListener<android.net.Uri>() {
                        @Override
                        public void onSuccess(android.net.Uri uri) {
                            holder.avatar.setImageUrl(uri.toString());
                        }
                    });
        } else {
            holder.avatar.setUser(entry.ownerId, entry.name);
        }
    }

    @Override
    public int getItemCount() {
        return super.getItemCount();
    }

    @Override
    public long getItemId(int position) {
        String id = getItem(position).ownerId;
        return id == null ? position : id.hashCode();
    }

    private static boolean containsPayload(List<Object> payloads, Change change) {
        for (Object p : payloads) {
            if (p == change) {
                return true;
            }
        }
        return false;
    }

    /** Diffs status entries by owner; reports seen/latest payloads. */
    private static final class EntryDiffCallback extends DiffUtil.ItemCallback<Entry> {

        @Override
        public boolean areItemsTheSame(@NonNull Entry oldItem, @NonNull Entry newItem) {
            String oldId = oldItem.ownerId;
            String newId = newItem.ownerId;
            return oldId != null && oldId.equals(newId);
        }

        @Override
        public boolean areContentsTheSame(@NonNull Entry oldItem, @NonNull Entry newItem) {
            return Objects.equals(oldItem.name, newItem.name)
                    && Objects.equals(oldItem.profilePic, newItem.profilePic)
                    && oldItem.seen == newItem.seen
                    && oldItem.mine == newItem.mine
                    && Objects.equals(oldItem.latest, newItem.latest)
                    && Objects.equals(oldItem.chatroomId, newItem.chatroomId);
        }

        @Nullable
        @Override
        public Object getChangePayload(@NonNull Entry oldItem, @NonNull Entry newItem) {
            boolean seen = oldItem.seen != newItem.seen;
            boolean latest = !Objects.equals(oldItem.latest, newItem.latest)
                    || oldItem.mine != newItem.mine;
            if (seen && latest) {
                return null; // full bind
            }
            if (seen) {
                return Change.SEEN;
            }
            if (latest) {
                return Change.LATEST;
            }
            return null;
        }
    }
}
