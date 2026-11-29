package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.GroupMessageModel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class ReplyPreviewsTest {

    @Test
    public void textPreviewIsOneLineAndCappedAt100() {
        ChatMessageModel message = new ChatMessageModel();
        message.setMessage("first\nsecond");
        assertEquals("first second", ReplyPreviews.preview(message, "Photo", "Voice message", "Deleted"));

        ChatMessageModel longMessage = new ChatMessageModel();
        longMessage.setMessage(new String(new char[150]).replace('\0', 'x'));
        String preview = ReplyPreviews.preview(longMessage, "Photo", "Voice message", "Deleted");
        assertEquals(100, preview.length());
    }

    @Test
    public void imageAndVoiceUseResourceLabels() {
        ChatMessageModel image = new ChatMessageModel();
        image.setType("image");
        image.setCaption("ignored caption");
        assertEquals("image", ReplyPreviews.type(image));
        assertEquals("Photo", ReplyPreviews.preview(image, "Photo", "Voice message", "Deleted"));

        GroupMessageModel voice = new GroupMessageModel();
        voice.setType("voice");
        assertEquals("voice", ReplyPreviews.type(voice));
        assertEquals("Voice message", ReplyPreviews.preview(voice, "Photo", "Voice message", "Deleted"));
    }

    @Test
    public void systemMessagesAreNotReplyable() {
        GroupMessageModel system = new GroupMessageModel();
        system.setType("system");
        assertNull(ReplyPreviews.type(system));
        assertEquals("", ReplyPreviews.preview(system, "Photo", "Voice message", "Deleted"));
    }

    @Test
    public void deletedMessagesUseTheDeletedLabel() {
        ChatMessageModel deleted = new ChatMessageModel();
        deleted.setType("deleted");
        assertEquals("deleted", ReplyPreviews.type(deleted));
        assertEquals("Deleted", ReplyPreviews.preview(
                deleted, "Photo", "Voice message", "Deleted"));
    }
}
