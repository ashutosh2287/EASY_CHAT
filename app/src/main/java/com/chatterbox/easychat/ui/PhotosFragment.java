package com.chatterbox.easychat.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.R;
import com.chatterbox.easychat.adapter.MediaGalleryAdapter;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.repository.MessageRepository;

import java.util.ArrayList;
import java.util.List;

/** Photos tab: 3-column grid of image thumbnails. */
public class PhotosFragment extends MediaGalleryFragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        // Use GridLayoutManager for 3-column grid
        recyclerView = view.findViewById(R.id.media_recycler);
        recyclerView.setLayoutManager(new GridLayoutManager(requireContext(), 3));
        return view;
    }

    @Override
    protected void setupRecyclerView() {
        adapter = new MediaGalleryAdapter(new ArrayList<>(), MediaGalleryAdapter.MEDIA_TYPE_PHOTO,
                message -> openImageViewer(message));
        recyclerView.setAdapter(adapter);
    }

    @Override
    protected void loadMedia() {
        if (conversationId == null || currentUserId == null) {
            showEmpty(getString(R.string.no_media_photos));
            return;
        }
        showLoading(true);
        
        // Query for image messages
        new MessageRepository().getImageMessages(conversationId, 30)
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded()) return;
                    List<ChatMessageModel> images = new ArrayList<>();
                    if (snapshot != null) {
                        for (com.google.firebase.firestore.DocumentSnapshot doc : snapshot.getDocuments()) {
                            ChatMessageModel msg = ChatMessageModel.from(doc);
                            if (msg != null && "image".equals(msg.getType())) {
                                images.add(msg);
                            }
                        }
                    }
                    if (images.isEmpty()) {
                        showEmpty(getString(R.string.no_media_photos));
                    } else {
                        adapter.submit(images);
                        showContent();
                    }
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) showEmpty(getString(R.string.media_gallery_loading));
                });
    }

    private void openImageViewer(ChatMessageModel message) {
        // Open ImageViewerActivity with swipe between loaded photos
        // TODO: Implement
    }
}