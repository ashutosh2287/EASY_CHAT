package com.chatterbox.easychat.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.R;
import com.chatterbox.easychat.adapter.MediaGalleryAdapter;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.repository.MessageRepository;

import java.util.ArrayList;
import java.util.List;

/** Base fragment for media gallery tabs (Photos, Voice, Links). */
public abstract class MediaGalleryFragment extends androidx.fragment.app.Fragment {

    protected RecyclerView recyclerView;
    protected ProgressBar progressBar;
    protected TextView emptyText;
    protected MediaGalleryAdapter adapter;
    protected MessageRepository messageRepository;
    protected String conversationId;
    protected String currentUserId;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        messageRepository = new MessageRepository();
        if (getArguments() != null) {
            conversationId = getArguments().getString("conversationId");
            currentUserId = getArguments().getString("currentUserId");
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_media_gallery, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        recyclerView = view.findViewById(R.id.media_recycler);
        progressBar = view.findViewById(R.id.media_progress);
        emptyText = view.findViewById(R.id.media_empty);
        
        setupRecyclerView();
        loadMedia();
    }

    protected abstract void setupRecyclerView();
    protected abstract void loadMedia();

    protected void showLoading(boolean show) {
        if (progressBar != null) {
            progressBar.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (recyclerView != null) {
            recyclerView.setVisibility(show ? View.GONE : View.VISIBLE);
        }
    }

    protected void showEmpty(String message) {
        if (emptyText != null) {
            emptyText.setText(message);
            emptyText.setVisibility(View.VISIBLE);
        }
        if (recyclerView != null) {
            recyclerView.setVisibility(View.GONE);
        }
        if (progressBar != null) {
            progressBar.setVisibility(View.GONE);
        }
    }

    protected void showContent() {
        if (recyclerView != null) {
            recyclerView.setVisibility(View.VISIBLE);
        }
        if (emptyText != null) {
            emptyText.setVisibility(View.GONE);
        }
        if (progressBar != null) {
            progressBar.setVisibility(View.GONE);
        }
    }
}