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
import com.chatterbox.easychat.utils.FirebaseUtil;
import com.google.firebase.Timestamp;

import java.util.ArrayList;
import java.util.List;

public class ChatRecyclerAdapter extends RecyclerView.Adapter<ChatRecyclerAdapter.ChatModelViewHolder> {

    /** Long-press callback for message actions (copy/edit/delete). */
    public interface OnMessageActionListener {
        void onMessageAction(ChatMessageModel message, int position);
    }

    private final Context context;
    private final String currentUserId;
    private final List<ChatMessageModel> messages = new ArrayList<>();
    private OnMessageActionListener actionListener;
    private Timestamp otherLastRead;

    public ChatRecyclerAdapter(Context context, String currentUserId) {
        this.context = context;
        this.currentUserId = currentUserId;
    }

    public void setOnMessageActionListener(OnMessageActionListener listener) {
        this.actionListener = listener;
    }

    /** Updates the other participant's read receipt; refreshes the newest bubble. */
    public void setOtherLastRead(Timestamp timestamp) {
        if (otherLastRead == timestamp || (otherLastRead != null && otherLastRead.equals(timestamp))) {
            return;
        }
        otherLastRead = timestamp;
        if (!messages.isEmpty()) {
            notifyItemChanged(0);
        }
    }

    public void setMessages(List<ChatMessageModel> newMessages) {
        messages.clear();
        messages.addAll(newMessages);
        notifyDataSetChanged();
    }

    public void addMessages(List<ChatMessageModel> newMessages) {
        int start = messages.size();
        messages.addAll(newMessages);
        notifyItemRangeInserted(start, newMessages.size());
    }

    @NonNull
    @Override
    public ChatModelViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // parent.getContext() is the themed Activity context. Using the
        // application context here makes ?attr/textAppearanceBodyMedium and
        // ?attr/colorOnSurface fail to resolve on some devices.
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.chat_message_recycler_row, parent, false);
        return new ChatModelViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ChatModelViewHolder holder, int position) {
        ChatMessageModel model = messages.get(position);
        String senderId = model.getSenderId();
        String message = model.getMessage() == null ? "" : model.getMessage();
        boolean sentByMe = currentUserId != null && currentUserId.equals(senderId);
        String time = FirebaseUtil.timestampToString(model.getTimestamp());
        int maxWidth = bubbleMaxWidthPx();

        holder.leftChatTextview.setMaxWidth(maxWidth);
        holder.rightChatTextview.setMaxWidth(maxWidth);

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
        boolean seen = sentByMe && position == 0
                && otherLastRead != null && model.getTimestamp() != null
                && !otherLastRead.toDate().before(model.getTimestamp().toDate());
        holder.rightChatStatus.setVisibility(seen ? View.VISIBLE : View.GONE);

        holder.itemView.setOnLongClickListener(v -> {
            if (actionListener != null) {
                actionListener.onMessageAction(model, holder.getBindingAdapterPosition());
                return true;
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return messages.size();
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

    static class ChatModelViewHolder extends RecyclerView.ViewHolder {

        LinearLayout leftChatLayout;
        LinearLayout rightChatLayout;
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
            leftChatTextview = itemView.findViewById(R.id.left_chat_textview);
            rightChatTextview = itemView.findViewById(R.id.right_chat_textview);
            leftChatTime = itemView.findViewById(R.id.left_chat_time);
            rightChatTime = itemView.findViewById(R.id.right_chat_time);
            leftChatEdited = itemView.findViewById(R.id.left_chat_edited);
            rightChatEdited = itemView.findViewById(R.id.right_chat_edited);
            rightChatStatus = itemView.findViewById(R.id.right_chat_status);
        }
    }
}
