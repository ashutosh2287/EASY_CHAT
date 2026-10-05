package com.chatterbox.easychat;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;

import java.util.List;

public class ChatViewModel extends ViewModel {

    private MutableLiveData<List<com.chatterbox.easychat.model.ChatroomModel>> chatrooms = new MutableLiveData<>();
    private MutableLiveData<String> errorState = new MutableLiveData<>();
    private MutableLiveData<ChatViewModelState> state = new MutableLiveData<>(ChatViewModelState.LOADING);

    public LiveData<List<com.chatterbox.easychat.model.ChatroomModel>> getChatrooms() {
        return chatrooms;
    }

    public LiveData<String> getErrorState() {
        return errorState;
    }

    public LiveData<ChatViewModelState> getState() {
        return state;
    }

    public void setState(ChatViewModelState newState) {
        state.setValue(newState);
    }

    public void setChatrooms(List<com.chatterbox.easychat.model.ChatroomModel> models) {
        chatrooms.setValue(models);
    }

    public void setError(String message) {
        errorState.setValue(message);
    }

    public enum ChatViewModelState {
        LOADING,
        SUCCESS,
        EMPTY,
        ERROR
    }
}
