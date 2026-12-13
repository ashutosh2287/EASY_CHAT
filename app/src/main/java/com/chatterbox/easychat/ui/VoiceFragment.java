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

import java.util.ArrayList;
import java.util.List;

/** Voice messages tab: list with sender and duration. */
public class VoiceFragment extends MediaGalleryFragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        // Use LinearLayoutManager for vertical list
        recyclerView = view.findViewById(R.id.media_recycler);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        return view;
    }

    @Override
    protected void setupRecyclerView() {
        adapter = new MediaGalleryAdapter(new ArrayList<>(), MediaGalleryAdapter.MEDIA_TYPE_VOICE,
                message -> playVoice(message));
        recyclerView.setAdapter(adapter);
    }

    @Override
    protected void loadMedia() {
        if (conversationId == null || currentUserId == null) {
            showEmpty(getString(R.string.no_media_voice));
            return;
        }
        showLoading(true);
        
        // Query for voice messages
        new MessageRepository().getVoiceMessages(conversationId, 30)
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded()) return;
                    List<ChatMessageModel> voices = new ArrayList<>();
                    if (snapshot != null) {
                        for (com.google.firebase.firestore.DocumentSnapshot doc : snapshot.getDocuments()) {
                            ChatMessageModel msg = ChatMessageModel.from(doc);
                            if (msg != null && "voice".equals(msg.getType())) {
                                voices.add(msg);
                            }
                        }
                    }
                    if (voices.isEmpty()) {
                        showEmpty(getString(R.string.no_media_voice));
                    } else {
                        adapter.submit(voices);
                        showContent();
                    }
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) showEmpty(getString(R.string.media_gallery_loading));
                });
    }

    private void playVoice(ChatMessageModel message) {
        // TODO: Implement voice playback
    }
}