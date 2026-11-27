package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class ChatMessageModelTest {

    @Test
    public void defaultConstructor_createsEmptyModel() {
        ChatMessageModel model = new ChatMessageModel();
        assertNull(model.getMessage());
        assertNull(model.getSenderId());
        assertNull(model.getTimestamp());
        assertNull(model.getDocumentId());
        assertNull(model.getEditedAt());
        assertFalse(model.isEdited());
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

    @Test
    public void documentIdAndEditedAt_roundTrip() {
        ChatMessageModel model = new ChatMessageModel();
        Timestamp editedAt = new Timestamp(new Date(1700000000000L));

        model.setDocumentId("message123");
        model.setEditedAt(editedAt);

        assertEquals("message123", model.getDocumentId());
        assertSame(editedAt, model.getEditedAt());
        assertTrue(model.isEdited());
    }

    @Test
    public void isEdited_falseUntilEditedAtIsSet() {
        ChatMessageModel model = new ChatMessageModel("hi", "alice", new Timestamp(new Date()));
        assertFalse(model.isEdited());

        model.setEditedAt(new Timestamp(new Date()));
        assertTrue(model.isEdited());
    }

    @Test
    public void fromMap_handlesMissingAndNullFields() {
        ChatMessageModel model = ChatMessageModel.from(new HashMap<>(), "m1");

        assertEquals("m1", model.getDocumentId());
        assertEquals("", model.getMessage());
        assertNull(model.getSenderId());
        assertNull(model.getTimestamp());
        assertFalse(model.isEdited());
    }

    @Test
    public void fromMap_coercesLegacyTimestampTypesAndDocumentId() {
        Map<String, Object> data = new HashMap<>();
        data.put("message", "legacy");
        data.put("senderId", "alice");
        data.put("timestamp", 1700000000000L);
        data.put("editedAt", new Date(1700000001000L));

        ChatMessageModel model = ChatMessageModel.from(data, "m2");

        assertEquals("m2", model.getDocumentId());
        assertEquals("legacy", model.getMessage());
        assertEquals("alice", model.getSenderId());
        assertEquals(1700000000000L, model.getTimestamp().toDate().getTime());
        assertTrue(model.isEdited());
    }
}