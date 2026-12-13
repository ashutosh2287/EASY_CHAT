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

import java.util.ArrayList;
import java.util.List;

/** Results for the in-chat message search screen. */
public class ChatSearchAdapter extends ListAdapter<ChatSearchAdapter.Result, ChatSearchAdapter.ViewHolder> {

    public static final class Result {
        public final String messageId;
        public final String senderLabel;
        public final String text;

        public Result(String messageId, String senderLabel, String text) {
            this.messageId = messageId;
            this.senderLabel = senderLabel;
            this.text = text;
        }
    }

    public interface OnResultClickListener {
        void onResultClick(Result result);
    }

    private final OnResultClickListener listener;

    public ChatSearchAdapter(OnResultClickListener listener) {
        super(RESULT_DIFF);
        this.listener = listener;
        setHasStableIds(true);
    }

    public void setResults(List<Result> results) {
        submitList(results == null ? new ArrayList<>() : results);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.chat_search_result_row, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Result result = getItem(position);
        holder.sender.setText(result.senderLabel);
        holder.message.setText(result.text);
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onResultClick(result);
            }
        });
    }

    @Override
    public long getItemId(int position) {
        Result result = getItem(position);
        return result.messageId != null ? result.messageId.hashCode() : position;
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView sender;
        final TextView message;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            sender = itemView.findViewById(R.id.result_sender_text);
            message = itemView.findViewById(R.id.result_message_text);
        }
    }

    private static final DiffUtil.ItemCallback<Result> RESULT_DIFF =
            new DiffUtil.ItemCallback<Result>() {
                @Override
                public boolean areItemsTheSame(@NonNull Result oldItem, @NonNull Result newItem) {
                    return oldItem.messageId != null
                            && oldItem.messageId.equals(newItem.messageId);
                }

                @Override
                public boolean areContentsTheSame(@NonNull Result oldItem,
                                                  @NonNull Result newItem) {
                    return oldItem.messageId.equals(newItem.messageId)
                            && java.util.Objects.equals(oldItem.senderLabel, newItem.senderLabel)
                            && java.util.Objects.equals(oldItem.text, newItem.text);
                }
            };
}
