package com.chatterbox.easychat;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.model.StarredMessage;
import com.chatterbox.easychat.repository.StarredRepository;
import com.chatterbox.easychat.utils.TimeFormatUtils;

import java.util.ArrayList;
import java.util.List;

/** Paged list of the viewer's starred messages (30 per page, newest starred first).
 * Tapping opens the conversation at that message via quote-jump, or shows
 * 'Message not available' if the message can no longer be found. */
public class StarredMessagesActivity extends AppCompatActivity {

    private static final int PAGE_SIZE = 30;

    private StarredRepository repository;
    private StarredAdapter adapter;
    private QuerySnapshotPaginator paginator;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_starred_messages);

        repository = new StarredRepository();
        RecyclerView recyclerView = findViewById(R.id.starred_recycler_view);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new StarredAdapter(new ArrayList<>(), this::openStarredMessage);
        recyclerView.setAdapter(adapter);

        paginator = new QuerySnapshotPaginator(repository, PAGE_SIZE, adapter::submit);
        paginator.loadNext();
        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy <= 0) {
                    return;
                }
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (lm == null) {
                    return;
                }
                int visible = lm.getChildCount();
                int total = lm.getItemCount();
                int first = lm.findFirstVisibleItemPosition();
                if (first + visible >= total && paginator != null) {
                    paginator.loadNext();
                }
            }
        });
    }

    private void openStarredMessage(StarredMessage entry) {
        Intent intent = new Intent(this, ChatActivity.class);
        if (StarredMessage.KIND_GROUP.equals(entry.getKind())) {
            intent.putExtra(ChatActivity.EXTRA_GROUP_ID, entry.getConversationId());
        } else {
            intent.putExtra(ChatActivity.EXTRA_CHATROOM_ID, entry.getConversationId());
        }
        intent.putExtra(ChatActivity.EXTRA_MESSAGE_ID, entry.getMessageId());
        startActivity(intent);
    }

    static class StarredAdapter extends RecyclerView.Adapter<StarredAdapter.ViewHolder> {

        private final List<StarredMessage> items;
        private final OnItemClick listener;

        StarredAdapter(List<StarredMessage> items, OnItemClick listener) {
            this.items = items;
            this.listener = listener;
        }

        void submit(List<StarredMessage> next) {
            items.clear();
            items.addAll(next);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(android.R.layout.simple_list_item_2, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            StarredMessage item = items.get(position);
            holder.bind(item);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            ViewHolder(@NonNull View itemView) {
                super(itemView);
                itemView.setOnClickListener(v -> {
                    int pos = getBindingAdapterPosition();
                    if (pos != RecyclerView.NO_POSITION && listener != null) {
                        listener.onItemClick(items.get(pos));
                    }
                });
            }

            void bind(StarredMessage item) {
                ((TextView) itemView.findViewById(android.R.id.text1))
                        .setText(item.getSenderName() != null ? item.getSenderName() : "");
                String sub = item.getPreview() != null ? item.getPreview() : "";
                if (item.getTimestamp() != null) {
                    sub += "  ·  " + TimeFormatUtils.formatRecentTime(item.getTimestamp());
                }
                ((TextView) itemView.findViewById(android.R.id.text2)).setText(sub);
            }
        }
    }

    interface OnItemClick {
        void onItemClick(StarredMessage item);
    }

    /** Simple paginator: loads pages of [pageSize] from the repository. */
    static class QuerySnapshotPaginator {
        private final StarredRepository repository;
        private final int pageSize;
        private final PageListener listener;
        private boolean loading;
        private boolean hasMore;
        private boolean anyLoaded;

        QuerySnapshotPaginator(StarredRepository repository, int pageSize,
                               PageListener listener) {
            this.repository = repository;
            this.pageSize = pageSize;
            this.listener = listener;
            this.hasMore = true;
        }

        void loadNext() {
            if (loading || (!hasMore && anyLoaded)) {
                return;
            }
            loading = true;
            repository.getStarred(pageSize).addOnCompleteListener(task -> {
                loading = false;
                anyLoaded = true;
                if (task.isSuccessful() && task.getResult() != null) {
                    List<StarredMessage> page = task.getResult();
                    listener.onPage(page);
                    hasMore = page.size() == pageSize;
                }
            });
        }
    }

    interface PageListener {
        void onPage(List<StarredMessage> page);
    }
}
