package com.chatterbox.easychat.adapter;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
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
import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.utils.AvatarResolver;
import com.google.firebase.Timestamp;
import com.chatterbox.easychat.model.ChatListEntry;
import com.chatterbox.easychat.model.ChatPrefs;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.PresenceRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.TimeFormatUtils;
import com.chatterbox.easychat.utils.UnreadCounts;
import com.chatterbox.easychat.utils.DraftPrefs;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * List-backed Chats adapter: the rows come from two Firestore collections merged
 * by {@link com.chatterbox.easychat.utils.ChatListMerger}, not one query.
 * <p>
 * Uses {@link ListAdapter} with a {@link DiffUtil.ItemCallback} so a single
 * row (unread count, last message, pinned/muted badges) rebinds instead of the
 * whole list. Stable IDs keep row identity across submissions.
 */
public class RecentChatsAdapter extends ListAdapter<ChatListEntry, RecentChatsAdapter.ChatViewHolder> {

    private static final Typeface UNREAD_NAME_TYPEFACE =
            Typeface.create("sans-serif-medium", Typeface.NORMAL);

    /** Payload keys returned by {@link #getChangePayload} for targeted rebinds. */
    private enum Change {
        UNREAD, LAST_MESSAGE, PREFS, DRAFT, ALL
    }

    public interface OnChatroomClickListener {
        void onChatroomClick(ChatroomModel model, String documentId);
    }

    public interface OnChatLongClickListener {
        void onChatLongClick(ChatListEntry entry);
    }

    public interface OnGroupClickListener {
        void onGroupClick(GroupModel group);
    }

    private static final int THUMB_AVATAR_PX = 96;

    private final Context context;
    private final String myUserId;
    private final UserRepository userRepository = new UserRepository();

    private OnChatroomClickListener chatroomClickListener;
    private OnChatLongClickListener chatLongClickListener;
    private OnGroupClickListener groupClickListener;

    public RecentChatsAdapter(Context context, String myUserId) {
        super(new EntryDiffCallback());
        this.context = context;
        this.myUserId = myUserId;
        setHasStableIds(true);
    }

    public void setOnChatroomClickListener(OnChatroomClickListener listener) {
        this.chatroomClickListener = listener;
    }

    public void setOnChatLongClickListener(OnChatLongClickListener listener) {
        this.chatLongClickListener = listener;
    }

    public void setOnGroupClickListener(OnGroupClickListener listener) {
        this.groupClickListener = listener;
    }

    /** Replaces the current list with a diffed, animated submission. */
    public void submitEntries(List<ChatListEntry> newEntries) {
        submitList(newEntries == null ? new ArrayList<>() : newEntries);
    }

    /** Pre-warms avatar thumbnails for entries in [startPosition, endPosition) so the
     * disk cache is hot before the user scrolls to them. Best-effort and idempotent:
     * entries without a resolvable avatar are silently skipped. Called with a window
     * about +5 beyond the visible range. */
    public void preloadAvatars(int startPosition, int endPosition) {
        int last = Math.min(getItemCount(), endPosition);
        for (int i = Math.max(0, startPosition); i < last; i++) {
            ChatListEntry entry = getItem(i);
            String uid = avatarUid(entry);
            if (uid == null) {
                continue;
            }
            AvatarResolver.resolve(uid, new AvatarResolver.Callback() {
                @Override
                public void onUrl(String url) {
                    Glide.with(context)
                            .asBitmap()
                            .load(url)
                            .apply(new RequestOptions()
                                    .override(THUMB_AVATAR_PX, THUMB_AVATAR_PX)
                                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC))
                            .preload();
                }

                @Override
                public void onUnavailable() {
                }
            });
        }
    }

    private String avatarUid(ChatListEntry entry) {
        if (entry.isGroup()) {
            return null; // group photo preload handled by GroupPhotoResolver on demand
        }
        ChatroomModel model = entry.getChatroom();
        if (model == null || model.getUserIds() == null) {
            return null;
        }
        return otherUserId(model.getUserIds());
    }

    @NonNull
    @Override
    public ChatViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.recent_chat_recycler_row, parent, false);
        return new ChatViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ChatViewHolder holder, int position) {
        onBindViewHolder(holder, position, List.of());
    }

    @Override
    public void onBindViewHolder(@NonNull ChatViewHolder holder, int position,
                                 @NonNull List<Object> payloads) {
        ChatListEntry entry = getItem(position);
        boolean hasUnread = containsPayload(payloads, Change.UNREAD) || payloads.isEmpty();
        boolean hasLastMessage = containsPayload(payloads, Change.LAST_MESSAGE) || payloads.isEmpty();
        boolean hasPrefs = containsPayload(payloads, Change.PREFS) || payloads.isEmpty();

        if (entry.isGroup()) {
            bindGroup(holder, entry, hasLastMessage, hasPrefs);
        } else {
            bindChatroom(holder, entry, hasUnread, hasLastMessage, hasPrefs, payloads);
        }

        holder.itemView.setOnClickListener(v -> {
            if (entry.isGroup() && groupClickListener != null) {
                groupClickListener.onGroupClick(entry.getGroup());
            } else if (!entry.isGroup() && chatroomClickListener != null) {
                chatroomClickListener.onChatroomClick(entry.getChatroom(), entry.getId());
            }
        });
        holder.itemView.setOnLongClickListener(v -> notifyLongClick(entry));
    }

    @Override
    public int getItemCount() {
        return super.getItemCount();
    }

    @Override
    public long getItemId(int position) {
        String id = getItem(position).getId();
        return id == null ? position : id.hashCode();
    }

    private void bindGroup(ChatViewHolder holder, ChatListEntry entry,
                           boolean bindLastMessage, boolean bindPrefs) {
        GroupModel group = entry.getGroup();
        holder.usernameText.setText(group.getName() == null
                ? context.getString(R.string.group_default_name) : group.getName());
        if (bindLastMessage) {
            holder.lastMessageText.setText(groupPreview(group));
            applyVoicePreview(holder, group.getLastMessageType(), group.getLastMessageDurationMs());
            holder.lastMessageTime.setText(TimeFormatUtils.formatRecentTime(group.getLastMessageTimestamp()));
        }
        holder.lastSeenText.setVisibility(View.GONE);
        if (bindPrefs) {
            applyUnreadStyle(holder, entry.getUnreadCount());
            applyPrefsBadges(holder, entry);
        }

        holder.profilePic.setGroup(group.getGroupId(), holder.usernameText.getText().toString(),
                group.getPhotoUrl());
    }

    private void applyVoicePreview(ChatViewHolder holder, String type, long durationMs) {
        boolean voice = "voice".equals(type);
        holder.voiceIcon.setVisibility(voice ? View.VISIBLE : View.GONE);
        holder.voiceDuration.setVisibility(voice ? View.VISIBLE : View.GONE);
        if (voice) {
            holder.voiceDuration.setText(TimeFormatUtils.formatDuration(durationMs));
        }
    }

    private void applyPrefsBadges(ChatViewHolder holder, ChatListEntry entry) {
        holder.pinIcon.setVisibility(entry.isPinned() ? View.VISIBLE : View.GONE);
        holder.muteIcon.setVisibility(entry.isMuted() ? View.VISIBLE : View.GONE);
    }

    private boolean notifyLongClick(ChatListEntry entry) {
        if (chatLongClickListener == null) {
            return false;
        }
        chatLongClickListener.onChatLongClick(entry);
        return true;
    }

    /** Unread rows keep normal preview text but emphasize the name, time, and badge. */
    private void applyUnreadStyle(ChatViewHolder holder, long count) {
        String label = UnreadCounts.label(count);
        boolean unread = !label.isEmpty();
        holder.usernameText.setTypeface(unread ? UNREAD_NAME_TYPEFACE : Typeface.DEFAULT);
        holder.lastMessageText.setTextColor(themeColor(
                unread ? com.google.android.material.R.attr.colorOnSurface
                        : com.google.android.material.R.attr.colorOnSurfaceVariant));
        holder.lastMessageTime.setTextColor(themeColor(
                unread ? androidx.appcompat.R.attr.colorPrimary
                        : com.google.android.material.R.attr.colorOnSurfaceVariant));
        if (unread) {
            holder.unreadBadge.setText(label);
            holder.unreadBadge.setVisibility(View.VISIBLE);
        } else {
            holder.unreadBadge.setVisibility(View.GONE);
        }
    }

    private int themeColor(int attribute) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(attribute, value, true);
        return value.data;
    }

    private static boolean containsPayload(List<Object> payloads, Change change) {
        for (Object p : payloads) {
            if (p == change || p == Change.ALL) {
                return true;
            }
        }
        return false;
    }

    /**
     * Preview text is derived from stored metadata; system events never store
     * text. Until the first text message, show the "created" system event so a
     * freshly created group has a meaningful last line in the Chats list.
     */
    private String groupPreview(GroupModel group) {
        String text = group.getLastMessage() == null ? "" : group.getLastMessage();
        if (text.isEmpty()) {
            String senderName = group.getLastMessageSenderName();
            if (senderName == null || senderName.trim().isEmpty()) {
                return "";
            }
            if (myUserId != null && myUserId.equals(group.getLastMessageSenderId())) {
                senderName = context.getString(R.string.group_you);
            }
            return context.getString(R.string.group_event_created, senderName);
        }
        if (myUserId != null && myUserId.equals(group.getLastMessageSenderId())) {
            return context.getString(R.string.you_prefix) + text;
        }
        String senderName = group.getLastMessageSenderName();
        if (senderName != null && !senderName.trim().isEmpty()) {
            return context.getString(R.string.group_preview_from, senderName, text);
        }
        return text;
    }

    private void bindChatroom(ChatViewHolder holder, ChatListEntry entry,
                              boolean bindUnread, boolean bindLastMessage, boolean bindPrefs,
                              List<Object> payloads) {
        ChatroomModel model = entry.getChatroom();
        String otherUserId = otherUserId(model.getUserIds());
        String otherUserName = model.getOtherUserName(myUserId);
        String otherUserPic = model.getOtherUserProfilePic(myUserId);

        if (model.hasOtherUserMetadata(myUserId)) {
            bindChatroomRow(holder, entry, otherUserId, otherUserName, otherUserPic,
                    bindUnread, bindLastMessage, bindPrefs, payloads);
        } else if (otherUserId != null) {
            userRepository.getUser(otherUserId, task -> {
                if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                    return;
                }
                UserModel other = task.getResult().toObject(UserModel.class);
                if (other == null) {
                    return;
                }
                other.setUserId(otherUserId);
                bindChatroomRow(holder, entry, otherUserId, other.getUsername(), other.getProfilePic(),
                        bindUnread, bindLastMessage, bindPrefs, payloads);
            });
        }
    }

    private void bindChatroomRow(ChatViewHolder holder, ChatListEntry entry, String otherUserId,
                                 String otherUserName, String otherUserPic,
                                 boolean bindUnread, boolean bindLastMessage, boolean bindPrefs,
                                 List<Object> payloads) {
        ChatroomModel model = entry.getChatroom();
        String preview = model.getLastMessage() == null ? "" : model.getLastMessage();
        boolean sentByMe = myUserId != null && myUserId.equals(model.getLastMessageSenderId());

        holder.usernameText.setText(otherUserName);
        if (bindLastMessage) {
            holder.lastMessageText.setText(sentByMe
                    ? context.getString(R.string.you_prefix) + preview : preview);
            applyVoicePreview(holder, model.getLastMessageType(), model.getLastMessageDurationMs());
            holder.lastMessageTime.setText(TimeFormatUtils.formatRecentTime(model.getLastMessageTimestamp()));
        }
        if (bindUnread) {
            applyUnreadStyle(holder, entry.getUnreadCount());
        }
        if (bindPrefs) {
            applyPrefsBadges(holder, entry);
        }

        holder.profilePic.setUser(otherUserId, otherUserName);
        fetchLastSeen(holder, otherUserId);

        // Draft is a local-only per-conversation value; groups never have drafts here.
        if (payloads.contains(Change.DRAFT) || payloads.contains(Change.ALL)) {
            String draft = DraftPrefs.getDraft(context, entry.getId());
            if (draft != null && !draft.isEmpty()) {
                holder.draftText.setVisibility(View.VISIBLE);
                holder.draftText.setText(context.getString(R.string.draft_prefix) + " " + draft);
            } else {
                holder.draftText.setVisibility(View.GONE);
            }
        }
    }

    /** Best-effort "Online"/last-seen label; hidden for group rows. */
    private void fetchLastSeen(ChatViewHolder holder, String otherUserId) {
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

    private String otherUserId(List<String> userIds) {
        if (userIds == null || userIds.size() != 2 || myUserId == null) {
            return null;
        }
        if (Objects.equals(userIds.get(0), myUserId)) {
            return userIds.get(1);
        }
        if (Objects.equals(userIds.get(1), myUserId)) {
            return userIds.get(0);
        }
        return null;
    }

    static class ChatViewHolder extends RecyclerView.ViewHolder {
        final TextView usernameText;
        final TextView lastMessageText;
        final TextView lastMessageTime;
        final TextView lastSeenText;
        final TextView unreadBadge;
        final TextView draftText;
        final AvatarView profilePic;
        final ImageView pinIcon;
        final ImageView muteIcon;
        final ImageView voiceIcon;
        final TextView voiceDuration;

        ChatViewHolder(@NonNull View itemView) {
            super(itemView);
            usernameText = itemView.findViewById(R.id.user_name_text);
            lastMessageText = itemView.findViewById(R.id.last_message_text);
            lastMessageTime = itemView.findViewById(R.id.last_message_time_text);
            lastSeenText = itemView.findViewById(R.id.last_seen_text);
            unreadBadge = itemView.findViewById(R.id.unread_badge);
            draftText = itemView.findViewById(R.id.chat_draft_text);
            profilePic = itemView.findViewById(R.id.profile_pic_image_view);
            pinIcon = itemView.findViewById(R.id.chat_pin_icon);
            muteIcon = itemView.findViewById(R.id.chat_mute_icon);
            voiceIcon = itemView.findViewById(R.id.chat_voice_icon);
            voiceDuration = itemView.findViewById(R.id.chat_voice_duration);
        }
    }

    /** Diffs chat-list entries by id; reports which payload applies per field. */
    private static final class EntryDiffCallback extends DiffUtil.ItemCallback<ChatListEntry> {

        @Override
        public boolean areItemsTheSame(@NonNull ChatListEntry oldItem,
                                       @NonNull ChatListEntry newItem) {
            String oldId = oldItem.getId();
            String newId = newItem.getId();
            return oldId != null && oldId.equals(newId);
        }

        @Override
        public boolean areContentsTheSame(@NonNull ChatListEntry oldItem,
                                          @NonNull ChatListEntry newItem) {
            return sameUnread(oldItem, newItem)
                    && sameLastMessage(oldItem, newItem)
                    && samePrefs(oldItem, newItem);
        }

        @Nullable
        @Override
        public Object getChangePayload(@NonNull ChatListEntry oldItem,
                                       @NonNull ChatListEntry newItem) {
            boolean unread = oldItem.getUnreadCount() != newItem.getUnreadCount();
            boolean message = !sameLastMessage(oldItem, newItem);
            boolean prefs = !samePrefs(oldItem, newItem);
            int count = (unread ? 1 : 0) + (message ? 1 : 0) + (prefs ? 1 : 0);
            if (count == 0) {
                return null;
            }
            if (count == 1) {
                if (unread) {
                    return Change.UNREAD;
                }
                if (message) {
                    return Change.LAST_MESSAGE;
                }
                return Change.PREFS;
            }
            return Change.ALL;
        }

        private static boolean sameUnread(ChatListEntry a, ChatListEntry b) {
            return a.getUnreadCount() == b.getUnreadCount();
        }

        private static boolean sameLastMessage(ChatListEntry a, ChatListEntry b) {
            Timestamp ta = a.getLastMessageTimestamp();
            Timestamp tb = b.getLastMessageTimestamp();
            if (!Objects.equals(ta, tb)) {
                return false;
            }
            String ma = a.getChatroom() != null ? a.getChatroom().getLastMessage() : null;
            String mb = b.getChatroom() != null ? b.getChatroom().getLastMessage() : null;
            if (!Objects.equals(ma, mb)) {
                return false;
            }
            String sa = a.getChatroom() != null ? a.getChatroom().getLastMessageSenderId() : null;
            String sb = b.getChatroom() != null ? b.getChatroom().getLastMessageSenderId() : null;
            if (!Objects.equals(sa, sb)) {
                return false;
            }
            String ta2 = a.getChatroom() != null ? a.getChatroom().getLastMessageType() : null;
            String tb2 = b.getChatroom() != null ? b.getChatroom().getLastMessageType() : null;
            if (!Objects.equals(ta2, tb2)) {
                return false;
            }
            long da = a.getChatroom() != null ? a.getChatroom().getLastMessageDurationMs() : 0;
            long db = b.getChatroom() != null ? b.getChatroom().getLastMessageDurationMs() : 0;
            return da == db;
        }

        private static boolean samePrefs(ChatListEntry a, ChatListEntry b) {
            ChatPrefs pa = a.getPrefs();
            ChatPrefs pb = b.getPrefs();
            if ((pa == null) != (pb == null)) {
                return false;
            }
            if (pa != null) {
                if (pa.isPinned() != pb.isPinned()) {
                    return false;
                }
                if (pa.isArchived() != pb.isArchived()) {
                    return false;
                }
                Timestamp ma = pa.getMutedUntil();
                Timestamp mb2 = pb.getMutedUntil();
                if (!Objects.equals(ma, mb2)) {
                    return false;
                }
            }
            return a.isPinned() == b.isPinned()
                    && a.isMuted() == b.isMuted();
        }
    }
}
