package com.chatterbox.easychat.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.R;
import com.chatterbox.easychat.adapter.MediaGalleryAdapter;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.repository.MessageRepository;
import com.chatterbox.easychat.utils.LinkPreviewFetcher;

import java.util.ArrayList;
import java.util.List;

/** Links tab: link preview cards. */
public class LinksFragment extends MediaGalleryFragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        recyclerView = view.findViewById(R.id.media_recycler);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        return view;
    }

    @Override
    protected void setupRecyclerView() {
        adapter = new MediaGalleryAdapter(new ArrayList<>(), MediaGalleryAdapter.MEDIA_TYPE_LINK,
                message -> openLink(message));
        recyclerView.setAdapter(adapter);
    }

    @Override
    protected void loadMedia() {
        if (conversationId == null || currentUserId == null) {
            showEmpty(getString(R.string.no_media_links));
            return;
        }
        showLoading(true);
        
        // Query for link messages - use "link" type or check for linkPreview field
        new MessageRepository().getLinkMessages(conversationId, 30)
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded()) return;
                    List<ChatMessageModel> links = new ArrayList<>();
                    if (snapshot != null) {
                        for (com.google.firebase.firestore.DocumentSnapshot doc : snapshot.getDocuments()) {
                            ChatMessageModel msg = ChatMessageModel.from(doc);
                            if (msg != null && ("link".equals(msg.getType()) || msg.getLinkPreview() != null)) {
                                links.add(msg);
                            }
                        }
                    }
                    if (links.isEmpty()) {
                        showEmpty(getString(R.string.no_media_links));
                    } else {
                        adapter.submit(links);
                        showContent();
                    }
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) showEmpty(getString(R.string.media_gallery_loading));
                });
    }

    private void openLink(ChatMessageModel message) {
        if (message.getLinkPreview() != null && message.getLinkPreview().getUrl() != null) {
            // TODO: Open link in browser or web view
        }
    }
}