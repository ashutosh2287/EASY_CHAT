package com.chatterbox.easychat.adapter;

import android.content.Context;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.DisplayMessage;
import com.chatterbox.easychat.utils.GroupSystemMessageText;
import com.chatterbox.easychat.utils.TimeFormatUtils;
import com.google.firebase.Timestamp;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Chat list with a date-chip row before the first message of each calendar day.
 * Handles both 1-to-1 messages and group text/system messages. Items stay in
 * newest-first order to match cursor pagination.
 */
public class ChatRecyclerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_MESSAGE = 0;
    private static final int VIEW_TYPE_DATE = 1;
    private static final int VIEW_TYPE_SYSTEM = 2;

    /** Long-press callback for 1-to-1 message actions (copy/edit/delete). */
    public interface OnMessageActionListener {
        void onMessageAction(ChatMessageModel message, int position);
    }

    private final Context context;
    private final String currentUserId;
    private final boolean showSenderNames;
    private final List<DisplayMessage> messages = new ArrayList<>();
    private final List<DisplayItem> displayItems = new ArrayList<>();
    private final Map<String, String> memberNames = new HashMap<>();
    private final GroupSystemMessageText.Strings systemStrings;
    private OnMessageActionListener actionListener;
    private Timestamp otherLastRead;

    public ChatRecyclerAdapter(Context context, String currentUserId) {
        this(context, currentUserId, false);
    }

    public ChatRecyclerAdapter(Context context, String currentUserId, boolean showSenderNames) {
        this.context = context;
        this.currentUserId = currentUserId;
        this.showSenderNames = showSenderNames;
        this.systemStrings = new GroupSystemMessageText.Strings(
                context.getString(R.string.group_event_created),
                context.getString(R.string.group_event_added),
                context.getString(R.string.group_event_removed),
                context.getString(R.string.group_event_left),
                context.getString(R.string.group_you),
                context.getString(R.string.group_you_object),
                context.getString(R.string.group_unknown_member));
    }

    public void setOnMessageActionListener(OnMessageActionListener listener) {
        this.actionListener = listener;
    }

    /** Names used to resolve system-event targets that are not the current user. */
    public void setMemberNames(Map<String, String> names) {
        memberNames.clear();
        if (names != null) {
            memberNames.putAll(names);
        }
        notifyDataSetChanged();
    }

    /** Updates the other participant's read receipt; refreshes the newest bubble. */
    public void setOtherLastRead(Timestamp timestamp) {
        if (otherLastRead == timestamp || (otherLastRead != null && otherLastRead.equals(timestamp))) {
            return;
        }
        otherLastRead = timestamp;
        int position = adapterPositionForMessage(0);
        if (position != RecyclerView.NO_POSITION) {
            notifyItemChanged(position);
        }
    }

    public void setMessages(List<? extends DisplayMessage> newMessages) {
        messages.clear();
        if (newMessages != null) {
            messages.addAll(newMessages);
        }
        rebuildDisplayItems();
        notifyDataSetChanged();
    }

    public void addMessages(List<? extends DisplayMessage> newMessages) {
        if (newMessages == null || newMessages.isEmpty()) {
            return;
        }
        int previousItemCount = displayItems.size();
        messages.addAll(newMessages);
        rebuildDisplayItems();
        notifyItemRangeInserted(previousItemCount, displayItems.size() - previousItemCount);
    }

    /** Rebuilds all headers from the full message list so pagination never leaves duplicates. */
    private void rebuildDisplayItems() {
        displayItems.clear();
        TimeZone zone = TimeZone.getDefault();
        Locale locale = Locale.getDefault();
        Date now = new Date();

        boolean hasDay = false;
        long previousDay = Long.MIN_VALUE;
        for (int messageIndex = 0; messageIndex < messages.size(); messageIndex++) {
            DisplayMessage model = messages.get(messageIndex);
            Timestamp timestamp = model.getTimestamp();
            Date date = timestamp == null ? null : timestamp.toDate();
            long day = date == null
                    ? Long.MIN_VALUE
                    : TimeFormatUtils.calendarDayKey(date, zone, locale);

            if (day != Long.MIN_VALUE && (!hasDay || day != previousDay)) {
                displayItems.add(DisplayItem.header(
                        TimeFormatUtils.formatChatDay(date, now, zone, locale)));
                hasDay = true;
                previousDay = day;
            }
            displayItems.add(model.isSystem()
                    ? DisplayItem.system(model, messageIndex)
                    : DisplayItem.message(model, messageIndex));
        }
    }

    private int adapterPositionForMessage(int messageIndex) {
        for (int i = 0; i < displayItems.size(); i++) {
            DisplayItem item = displayItems.get(i);
            if (!item.isHeader && item.messageIndex == messageIndex) {
                return i;
            }
        }
        return RecyclerView.NO_POSITION;
    }

    /**
     * Maps a message id to its true adapter position, including date-header rows.
     * Used by in-chat search so selecting a result lands on the actual bubble.
     */
    public int adapterPositionForDocumentId(String documentId) {
        if (documentId == null) {
            return RecyclerView.NO_POSITION;
        }
        for (int i = 0; i < messages.size(); i++) {
            if (documentId.equals(messages.get(i).getDocumentId())) {
                return adapterPositionForMessage(i);
            }
        }
        return RecyclerView.NO_POSITION;
    }

    @Override
    public int getItemViewType(int position) {
        DisplayItem item = displayItems.get(position);
        if (item.isHeader) {
            return VIEW_TYPE_DATE;
        }
        return item.message.isSystem() ? VIEW_TYPE_SYSTEM : VIEW_TYPE_MESSAGE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // parent.getContext() is the themed Activity context; ?attr/... must resolve there.
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_DATE) {
            return new DateViewHolder(inflater.inflate(R.layout.chat_date_separator, parent, false));
        }
        if (viewType == VIEW_TYPE_SYSTEM) {
            return new SystemViewHolder(inflater.inflate(R.layout.chat_system_message_row, parent, false));
        }
        return new ChatModelViewHolder(inflater.inflate(R.layout.chat_message_recycler_row, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        DisplayItem item = displayItems.get(position);
        if (holder instanceof DateViewHolder) {
            ((DateViewHolder) holder).dateText.setText(item.label);
        } else if (holder instanceof SystemViewHolder) {
            ((SystemViewHolder) holder).systemText.setText(
                    GroupSystemMessageText.build(item.message, currentUserId, memberNames, systemStrings));
        } else {
            bindMessage((ChatModelViewHolder) holder, item.message, item.messageIndex);
        }
    }

    private void bindMessage(ChatModelViewHolder holder, DisplayMessage model, int messageIndex) {
        String senderId = model.getSenderId();
        String message = model.getDisplayText() == null ? "" : model.getDisplayText();
        boolean sentByMe = currentUserId != null && currentUserId.equals(senderId);
        String time = TimeFormatUtils.formatTime(model.getTimestamp());
        int maxWidth = bubbleMaxWidthPx();

        holder.leftChatTextview.setMaxWidth(maxWidth);
        holder.rightChatTextview.setMaxWidth(maxWidth);

        if (showSenderNames && !sentByMe) {
            holder.leftChatSender.setText(model.getSenderName());
            holder.leftChatSender.setVisibility(View.VISIBLE);
        } else {
            holder.leftChatSender.setVisibility(View.GONE);
        }

        if (sentByMe) {
            holder.leftChatLayout.setVisibility(View.GONE);
            holder.rightChatLayout.setVisibility(View.VISIBLE);
            holder.rightChatTextview.setText(message);
            bindMeta(holder.rightChatTime, time);
            holder.rightChatEdited.setVisibility(model.isEdited() ? View.VISIBLE : View.GONE);
            holder.leftChatTime.setVisibility(View.GONE);
            holder.leftChatEdited.setVisibility(View.GONE);
        } else {
            holder.rightChatLayout.setVisibility(View.GONE);
            holder.leftChatLayout.setVisibility(View.VISIBLE);
            holder.leftChatTextview.setText(message);
            bindMeta(holder.leftChatTime, time);
            holder.leftChatEdited.setVisibility(model.isEdited() ? View.VISIBLE : View.GONE);
            holder.rightChatTime.setVisibility(View.GONE);
            holder.rightChatEdited.setVisibility(View.GONE);
        }

        // "Seen" indicator on my newest message when the other user has read it.
        boolean seen = !showSenderNames && sentByMe && messageIndex == 0
                && otherLastRead != null && model.getTimestamp() != null
                && !otherLastRead.toDate().before(model.getTimestamp().toDate());
        holder.rightChatStatus.setVisibility(seen ? View.VISIBLE : View.GONE);

        holder.itemView.setOnLongClickListener(v -> {
            if (actionListener != null && model instanceof ChatMessageModel) {
                int position = holder.getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION) {
                    actionListener.onMessageAction((ChatMessageModel) model, position);
                    return true;
                }
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return displayItems.size();
    }

    /** Keeps bubbles at roughly 80% of the viewport on every screen size. */
    private int bubbleMaxWidthPx() {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int rowPaddingPx = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 16, metrics));
        return Math.max(160, (int) (metrics.widthPixels * 0.8f) - rowPaddingPx);
    }

    private static void bindMeta(TextView view, String value) {
        boolean hasValue = value != null && !value.isEmpty();
        view.setVisibility(hasValue ? View.VISIBLE : View.GONE);
        if (hasValue) {
            view.setText(value);
        }
    }

    private static final class DisplayItem {
        final boolean isHeader;
        final String label;
        final DisplayMessage message;
        final int messageIndex;

        private DisplayItem(boolean isHeader, String label, DisplayMessage message, int messageIndex) {
            this.isHeader = isHeader;
            this.label = label;
            this.message = message;
            this.messageIndex = messageIndex;
        }

        static DisplayItem header(String label) {
            return new DisplayItem(true, label, null, -1);
        }

        static DisplayItem message(DisplayMessage model, int messageIndex) {
            return new DisplayItem(false, null, model, messageIndex);
        }

        static DisplayItem system(DisplayMessage model, int messageIndex) {
            return new DisplayItem(false, null, model, messageIndex);
        }
    }

    static class ChatModelViewHolder extends RecyclerView.ViewHolder {

        LinearLayout leftChatLayout;
        LinearLayout rightChatLayout;
        TextView leftChatSender;
        TextView leftChatTextview;
        TextView rightChatTextview;
        TextView leftChatTime;
        TextView rightChatTime;
        TextView leftChatEdited;
        TextView rightChatEdited;
        TextView rightChatStatus;

        ChatModelViewHolder(@NonNull View itemView) {
            super(itemView);
            leftChatLayout = itemView.findViewById(R.id.left_chat_layout);
            rightChatLayout = itemView.findViewById(R.id.right_chat_layout);
            leftChatSender = itemView.findViewById(R.id.left_chat_sender);
            leftChatTextview = itemView.findViewById(R.id.left_chat_textview);
            rightChatTextview = itemView.findViewById(R.id.right_chat_textview);
            leftChatTime = itemView.findViewById(R.id.left_chat_time);
            rightChatTime = itemView.findViewById(R.id.right_chat_time);
            leftChatEdited = itemView.findViewById(R.id.left_chat_edited);
            rightChatEdited = itemView.findViewById(R.id.right_chat_edited);
            rightChatStatus = itemView.findViewById(R.id.right_chat_status);
        }
    }

    static class DateViewHolder extends RecyclerView.ViewHolder {
        final TextView dateText;

        DateViewHolder(@NonNull View itemView) {
            super(itemView);
            dateText = itemView.findViewById(R.id.chat_date_text);
        }
    }

    static class SystemViewHolder extends RecyclerView.ViewHolder {
        final TextView systemText;

        SystemViewHolder(@NonNull View itemView) {
            super(itemView);
            systemText = itemView.findViewById(R.id.system_message_text);
        }
    }
}
