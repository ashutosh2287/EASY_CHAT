package com.chatterbox.easychat;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.MutableLiveData;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class ChatViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private ChatViewModel viewModel;

    @Before
    public void setUp() {
        viewModel = new ChatViewModel();
    }

    @Test
    public void initialState_isLoading() {
        assertEquals(ChatViewModel.ChatViewModelState.LOADING, viewModel.getState().getValue());
    }

    @Test
    public void setState_updatesLiveData() {
        viewModel.setState(ChatViewModel.ChatViewModelState.SUCCESS);
        assertEquals(ChatViewModel.ChatViewModelState.SUCCESS, viewModel.getState().getValue());

        viewModel.setState(ChatViewModel.ChatViewModelState.ERROR);
        assertEquals(ChatViewModel.ChatViewModelState.ERROR, viewModel.getState().getValue());

        viewModel.setState(ChatViewModel.ChatViewModelState.EMPTY);
        assertEquals(ChatViewModel.ChatViewModelState.EMPTY, viewModel.getState().getValue());
    }

    @Test
    public void setChatrooms_updatesLiveData() {
        List<com.chatterbox.easychat.model.ChatroomModel> emptyList = Collections.emptyList();
        viewModel.setChatrooms(emptyList);
        assertSame(emptyList, viewModel.getChatrooms().getValue());

        com.chatterbox.easychat.model.ChatroomModel model = new com.chatterbox.easychat.model.ChatroomModel();
        model.setChatroomId("test_id");
        List<com.chatterbox.easychat.model.ChatroomModel> list = Arrays.asList(model);
        viewModel.setChatrooms(list);
        assertSame(list, viewModel.getChatrooms().getValue());
        assertEquals(1, viewModel.getChatrooms().getValue().size());
    }

    @Test
    public void setError_updatesLiveData() {
        assertNull(viewModel.getErrorState().getValue());

        viewModel.setError("Test error");
        assertEquals("Test error", viewModel.getErrorState().getValue());

        viewModel.setError(null);
        assertNull(viewModel.getErrorState().getValue());
    }

    @Test
    public void stateEnum_hasExpectedValues() {
        ChatViewModel.ChatViewModelState[] states = ChatViewModel.ChatViewModelState.values();
        assertEquals(4, states.length);
        assertEquals(ChatViewModel.ChatViewModelState.LOADING, states[0]);
        assertEquals(ChatViewModel.ChatViewModelState.SUCCESS, states[1]);
        assertEquals(ChatViewModel.ChatViewModelState.EMPTY, states[2]);
        assertEquals(ChatViewModel.ChatViewModelState.ERROR, states[3]);
    }
}