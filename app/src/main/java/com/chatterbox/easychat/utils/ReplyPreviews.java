package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.DisplayMessage;
import com.chatterbox.easychat.model.GroupMessageModel;
import com.chatterbox.easychat.model.ImageMessage;
import com.chatterbox.easychat.model.ReplyTo;

/** Pure preview/type derivation for reply quotes; labels come from resources. */
public final class ReplyPreviews {

    private ReplyPreviews() {
    }

    public static String type(DisplayMessage message) {
        if (message == null || message.isSystem()) {
            return null;
        }
        if (message.isDeleted()) {
            return "deleted";
        }
        if (message instanceof ImageMessage && ((ImageMessage) message).isImage()) {
            return "image";
        }
        if (message instanceof ChatMessageModel
                && "voice".equals(((ChatMessageModel) message).getType())) {
            return "voice";
        }
        if (message instanceof GroupMessageModel
                && "voice".equals(((GroupMessageModel) message).getType())) {
            return "voice";
        }
        return "text";
    }

    public static String preview(DisplayMessage message, String photoLabel, String voiceLabel,
                                 String deletedLabel) {
        if (message == null || message.isSystem()) {
            return "";
        }
        String type = type(message);
        if ("deleted".equals(type)) {
            return deletedLabel == null ? "" : deletedLabel;
        }
        if ("image".equals(type)) {
            return photoLabel;
        }
        if ("voice".equals(type)) {
            return voiceLabel;
        }
        String text = message.getDisplayText();
        if (text == null) {
            return "";
        }
        String oneLine = text.replace('\n', ' ').replace('\r', ' ').trim();
        return oneLine.length() <= ReplyTo.MAX_PREVIEW_LENGTH
                ? oneLine : oneLine.substring(0, ReplyTo.MAX_PREVIEW_LENGTH);
    }
}
