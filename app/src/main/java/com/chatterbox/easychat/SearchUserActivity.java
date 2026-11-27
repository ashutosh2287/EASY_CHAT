package com.chatterbox.easychat;

import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.EditText;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chatterbox.easychat.adapter.SearchUserRecyclerAdapter;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.UserRepository;
import com.firebase.ui.firestore.FirestoreRecyclerOptions;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.Query;

public class SearchUserActivity extends BaseActivity {

    EditText searchInput;
    TextInputLayout searchInputLayout;
    RecyclerView recyclerView;

    SearchUserRecyclerAdapter adapter;
    UserRepository userRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search_user);

        searchInput = findViewById(R.id.search_username_input);
        searchInputLayout = findViewById(R.id.search_input_layout);
        recyclerView = findViewById(R.id.search_user_recycler_view);
        userRepository = new UserRepository();

        // Back button via the toolbar's navigation icon
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());

        // Search trigger: the custom end icon of the input + IME search action
        searchInputLayout.setEndIconOnClickListener(v -> doSearch());
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                doSearch();
                return true;
            }
            return false;
        });

        searchInput.requestFocus();
    }

    private void doSearch() {
        String searchTerm = searchInput.getText().toString();
        if (searchTerm.isEmpty() || searchTerm.length() < 3) {
            searchInputLayout.setError("Invalid Username");
            return;
        }
        searchInputLayout.setError(null);
        setupSearchRecyclerView(searchTerm);
    }

    void setupSearchRecyclerView(String searchTerm){

        Query query = userRepository.searchUsers(searchTerm);

        FirestoreRecyclerOptions<UserModel> options =
                new FirestoreRecyclerOptions.Builder<UserModel>()
                        .setQuery(query, UserModel.class)
                        .build();

        adapter = new SearchUserRecyclerAdapter(options, getApplicationContext());

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);
        adapter.startListening();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if(adapter!=null)
            adapter.startListening();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if(adapter!=null)
            adapter.stopListening();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if(adapter!=null)
            adapter.startListening();
    }
}