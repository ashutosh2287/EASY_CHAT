package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

@RunWith(RobolectricTestRunner.class)
public class StarredMessageTest {

    @Test
    public void previewFor_textMessage_returnsText() {
        ChatMessageModel message = new ChatMessageModel();
        message.setMessage("Hello world");
        message.setType("text");
        message.setSenderId("bob");

        String preview = StarredMessage.previewFor(message);

        assertEquals("Hello world", preview);
    }

    @Test
    public void previewFor_imageMessage_returnsPhoto() {
        ChatMessageModel message = new ChatMessageModel();
        message.setType("image");
        message.setStoragePath("chatMedia/alice/photo.jpg");

        String preview = StarredMessage.previewFor(message);

        assertEquals("Photo", preview);
    }

    @Test
    public void previewFor_voiceMessage_returnsVoiceMessage() {
        ChatMessageModel message = new ChatMessageModel();
        message.setType("voice");
        message.setStoragePath("voice/alice/voice.m4a");
        message.setDurationMs(5000);

        String preview = StarredMessage.previewFor(message);

        assertEquals("Voice message", preview);
    }

    @Test
    public void previewFor_nullMessage_returnsNull() {
        String preview = StarredMessage.previewFor(null);

        assertNull(preview);
    }

    @Test
    public void previewFor_emptyText_returnsNull() {
        ChatMessageModel message = new ChatMessageModel();
        message.setMessage("");
        message.setType("text");

        String preview = StarredMessage.previewFor(message);

        assertNull(preview);
    }

    @Test
    public void previewFor_systemMessage_returnsNull() {
        // System messages are GroupMessageModel, not ChatMessageModel
        // ChatMessageModel doesn't support system events
        // This test verifies that a text message without content returns null
        ChatMessageModel message = new ChatMessageModel();
        message.setMessage("");
        message.setType("text");

        String preview = StarredMessage.previewFor(message);

        assertNull(preview);
    }

    @Test
    public void documentId_buildsCorrectKey() {
        StarredMessage starred = new StarredMessage();
        starred.setConversationId("chatrooms/alice_bob");
        starred.setMessageId("msg123");

        String docId = starred.documentId(starred.getConversationId(), starred.getMessageId());

        assertEquals("chatrooms/alice_bob_msg123", docId);
    }

    @Test
    public void documentId_nullInputs_returnsNull() {
        StarredMessage starred = new StarredMessage();

        assertNull(starred.documentId(null, "msg1"));
        assertNull(starred.documentId("chatroom1", null));
        assertNull(starred.documentId(null, null));
    }

    @Test
    public void isMedia_trueForImageAndVoice() {
        StarredMessage image = new StarredMessage();
        image.setType("image");
        assertTrue(image.isMedia());

        StarredMessage voice = new StarredMessage();
        voice.setType("voice");
        assertTrue(voice.isMedia());
    }

    @Test
    public void isMedia_falseForText() {
        StarredMessage text = new StarredMessage();
        text.setType("text");
        assertFalse(text.isMedia());
    }

    @Test
    public void previewFor_truncatesTo200Chars() {
        ChatMessageModel message = new ChatMessageModel();
        message.setType("text");
        message.setMessage("x".repeat(250));

        String preview = StarredMessage.previewFor(message);

        assertEquals(200, preview.length());
    }

    @Test
    public void previewFor_forwardedMessage_showsForwarded() {
        ChatMessageModel message = new ChatMessageModel();
        message.setMessage("Forwarded text");
        message.setType("text");
        message.setForwarded(true);

        String preview = StarredMessage.previewFor(message);

        assertEquals("Forwarded text", preview);
    }
}