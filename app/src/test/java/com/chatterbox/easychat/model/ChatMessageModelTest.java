package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.Date;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class ChatMessageModelTest {

    @Test
    public void defaultConstructor_createsEmptyModel() {
        ChatMessageModel model = new ChatMessageModel();
        assertNull(model.getMessage());
        assertNull(model.getSenderId());
        assertNull(model.getTimestamp());
    }

    @Test
    public void constructorWithArgs_setsAllFields() {
        Timestamp timestamp = new Timestamp(new Date(1234567890000L));
        ChatMessageModel model = new ChatMessageModel("Hello", "user123", timestamp);

        assertEquals("Hello", model.getMessage());
        assertEquals("user123", model.getSenderId());
        assertSame(timestamp, model.getTimestamp());
    }

    @Test
    public void setters_updateFields() {
        ChatMessageModel model = new ChatMessageModel();
        Timestamp timestamp = new Timestamp(new Date(9876543210000L));

        model.setMessage("Updated message");
        model.setSenderId("user456");
        model.setTimestamp(timestamp);

        assertEquals("Updated message", model.getMessage());
        assertEquals("user456", model.getSenderId());
        assertSame(timestamp, model.getTimestamp());
    }

    @Test
    public void setters_acceptNullValues() {
        ChatMessageModel model = new ChatMessageModel("msg", "sender", new Timestamp(new Date()));
        model.setMessage(null);
        model.setSenderId(null);
        model.setTimestamp(null);

        assertNull(model.getMessage());
        assertNull(model.getSenderId());
        assertNull(model.getTimestamp());
    }
}