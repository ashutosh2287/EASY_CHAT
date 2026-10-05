package com.chatterbox.easychat;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.RecentChatRecyclerAdapter;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.ChatroomRepository;
import com.firebase.ui.firestore.FirestoreRecyclerOptions;
import com.google.firebase.firestore.Query;

public class ChatFragment extends Fragment {

    RecyclerView recyclerView;
    RecentChatRecyclerAdapter adapter;
    ChatViewModel viewModel;
    TextView emptyStateText;
    ProgressBar loadingProgress;
    ChatroomRepository chatroomRepository;
    AuthRepository authRepository;

    public ChatFragment() {
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_chat, container, false);
        recyclerView = view.findViewById(R.id.recycler_view);
        emptyStateText = view.findViewById(R.id.empty_state_text);
        loadingProgress = view.findViewById(R.id.loading_progress);
        chatroomRepository = new ChatroomRepository();
        authRepository = new AuthRepository();
        setupViewModel();
        return view;
    }

    void setupViewModel() {
        viewModel = new ViewModelProvider(this).get(ChatViewModel.class);
        viewModel.getState().observe(getViewLifecycleOwner(), state -> {
            switch (state) {
                case LOADING:
                    showLoading();
                    break;
                case SUCCESS:
                    hideLoading();
                    hideEmptyState();
                    break;
                case EMPTY:
                    hideLoading();
                    showEmptyState();
                    break;
                case ERROR:
                    hideLoading();
                    Toast.makeText(getContext(), "Failed to load chats", Toast.LENGTH_SHORT).show();
                    break;
            }
        });
        loadChatrooms();
    }

    void loadChatrooms() {
        String currentUserId = authRepository.currentUserId();
        if (currentUserId == null) {
            viewModel.setState(ChatViewModel.ChatViewModelState.ERROR);
            return;
        }
        Query query = chatroomRepository.getChatroomsByUser(currentUserId);
        FirestoreRecyclerOptions<ChatroomModel> options = new FirestoreRecyclerOptions.Builder<ChatroomModel>()
                .setQuery(query, ChatroomModel.class).build();

        adapter = new RecentChatRecyclerAdapter(options, getContext());
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerView.setAdapter(adapter);
        adapter.startListening();
        viewModel.setState(ChatViewModel.ChatViewModelState.SUCCESS);
    }

    void showLoading() {
        if (loadingProgress != null) loadingProgress.setVisibility(View.VISIBLE);
        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
        if (emptyStateText != null) emptyStateText.setVisibility(View.GONE);
    }

    void hideLoading() {
        if (loadingProgress != null) loadingProgress.setVisibility(View.GONE);
    }

    void showEmptyState() {
        if (emptyStateText != null) emptyStateText.setVisibility(View.VISIBLE);
        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
    }

    void hideEmptyState() {
        if (emptyStateText != null) emptyStateText.setVisibility(View.GONE);
        if (recyclerView != null) recyclerView.setVisibility(View.VISIBLE);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (adapter != null) adapter.startListening();
    }

    @Override
    public void onStop() {
        super.onStop();
        if (adapter != null) adapter.stopListening();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter != null) adapter.notifyDataSetChanged();
    }
}
