package com.chatterbox.easychat.adapter;

import com.chatterbox.easychat.model.DisplayMessage;

/** One row in the chat message list: a date header, a message, or a system row. */
final class DisplayItem {
    final boolean isHeader;
    final String label;
    final DisplayMessage message;
    final int messageIndex;

    private DisplayItem(boolean isHeader, String label, DisplayMessage message, int messageIndex) {
        this.isHeader = isHeader;
        this.label = label;
        this.message = message;
        this.messageIndex = messageIndex;
    }

    /** Stable row identity used by ListAdapter diffing and {@link #getItemId}. */
    String stableId() {
        if (isHeader) {
            return "header:" + (label == null ? "" : label);
        }
        return message == null ? null : message.getDocumentId();
    }

    static DisplayItem header(String label) {
        return new DisplayItem(true, label, null, -1);
    }

    static DisplayItem message(DisplayMessage model, int messageIndex) {
        return new DisplayItem(false, null, model, messageIndex);
    }

    static DisplayItem system(DisplayMessage model, int messageIndex) {
        return new DisplayItem(false, null, model, messageIndex);
    }
}
