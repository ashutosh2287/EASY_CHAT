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
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.R;
import com.chatterbox.easychat.ui.AvatarView;
import com.google.firebase.Timestamp;
import com.chatterbox.easychat.model.ChatListEntry;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.PresenceRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.TimeFormatUtils;
import com.chatterbox.easychat.utils.UnreadCounts;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * List-backed Chats adapter: the rows come from two Firestore collections merged
 * by {@link com.chatterbox.easychat.utils.ChatListMerger}, not one query.
 */
public class RecentChatsAdapter extends RecyclerView.Adapter<RecentChatsAdapter.ChatViewHolder> {

    private static final Typeface UNREAD_NAME_TYPEFACE =
            Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public interface OnChatroomClickListener {
        void onChatroomClick(ChatroomModel model, String documentId);
    }

    public interface OnChatLongClickListener {
        void onChatLongClick(ChatListEntry entry);
    }

    public interface OnGroupClickListener {
        void onGroupClick(GroupModel group);
    }

    private final Context context;
    private final String myUserId;
    private final UserRepository userRepository = new UserRepository();
    private final List<ChatListEntry> entries = new ArrayList<>();

    private OnChatroomClickListener chatroomClickListener;
    private OnChatLongClickListener chatLongClickListener;
    private OnGroupClickListener groupClickListener;

    public RecentChatsAdapter(Context context, String myUserId) {
        this.context = context;
        this.myUserId = myUserId;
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

    public void setEntries(List<ChatListEntry> newEntries) {
        entries.clear();
        if (newEntries != null) {
            entries.addAll(newEntries);
        }
        notifyDataSetChanged();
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
        ChatListEntry entry = entries.get(position);
        if (entry.isGroup()) {
            bindGroup(holder, entry);
        } else {
            bindChatroom(holder, entry);
        }
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    /** Used by swipe gestures to resolve the row's entry without changing list state. */
    public ChatListEntry entryAt(int position) {
        return position >= 0 && position < entries.size() ? entries.get(position) : null;
    }

    private void bindGroup(ChatViewHolder holder, ChatListEntry entry) {
        GroupModel group = entry.getGroup();
        holder.usernameText.setText(group.getName() == null
                ? context.getString(R.string.group_default_name) : group.getName());
        holder.lastMessageText.setText(groupPreview(group));
        applyVoicePreview(holder, group.getLastMessageType(), group.getLastMessageDurationMs());
        holder.lastMessageTime.setText(TimeFormatUtils.formatRecentTime(group.getLastMessageTimestamp()));
        holder.lastSeenText.setVisibility(View.GONE);
        applyUnreadStyle(holder, entry.getUnreadCount());
        applyPrefsBadges(holder, entry);

        holder.profilePic.setGroup(group.getGroupId(), holder.usernameText.getText().toString(),
                group.getPhotoUrl());

        holder.itemView.setOnClickListener(v -> {
            if (groupClickListener != null) {
                groupClickListener.onGroupClick(group);
            }
        });
        holder.itemView.setOnLongClickListener(v -> notifyLongClick(entry));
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

    private void bindChatroom(ChatViewHolder holder, ChatListEntry entry) {
        ChatroomModel model = entry.getChatroom();
        String otherUserId = otherUserId(model.getUserIds());
        String otherUserName = model.getOtherUserName(myUserId);
        String otherUserPic = model.getOtherUserProfilePic(myUserId);

        if (model.hasOtherUserMetadata(myUserId)) {
            bindChatroomRow(holder, entry, otherUserId, otherUserName, otherUserPic);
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
                bindChatroomRow(holder, entry, otherUserId, other.getUsername(), other.getProfilePic());
            });
        }
    }

    private void bindChatroomRow(ChatViewHolder holder, ChatListEntry entry, String otherUserId,
                                 String otherUserName, String otherUserPic) {
        ChatroomModel model = entry.getChatroom();
        String preview = model.getLastMessage() == null ? "" : model.getLastMessage();
        boolean sentByMe = myUserId != null && myUserId.equals(model.getLastMessageSenderId());

        holder.usernameText.setText(otherUserName);
        holder.lastMessageText.setText(sentByMe
                ? context.getString(R.string.you_prefix) + preview : preview);
        applyVoicePreview(holder, model.getLastMessageType(), model.getLastMessageDurationMs());
        holder.lastMessageTime.setText(TimeFormatUtils.formatRecentTime(model.getLastMessageTimestamp()));
        applyUnreadStyle(holder, entry.getUnreadCount());
        applyPrefsBadges(holder, entry);

        holder.profilePic.setUser(otherUserId, otherUserName);

        holder.itemView.setOnClickListener(v -> {
            if (chatroomClickListener != null) {
                chatroomClickListener.onChatroomClick(model, entry.getId());
            }
        });
        holder.itemView.setOnLongClickListener(v -> notifyLongClick(entry));
        fetchLastSeen(holder, otherUserId);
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
            profilePic = itemView.findViewById(R.id.profile_pic_image_view);
            pinIcon = itemView.findViewById(R.id.chat_pin_icon);
            muteIcon = itemView.findViewById(R.id.chat_mute_icon);
            voiceIcon = itemView.findViewById(R.id.chat_voice_icon);
            voiceDuration = itemView.findViewById(R.id.chat_voice_duration);
        }
    }
}
