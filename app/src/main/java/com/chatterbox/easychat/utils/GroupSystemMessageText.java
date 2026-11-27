package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.DisplayMessage;
import com.chatterbox.easychat.model.GroupModel;

import java.util.Locale;
import java.util.Map;

/**
 * Builds group system-event text in the UI from the stored event + ids/names.
 * System messages never carry free-form text in Firestore.
 */
public final class GroupSystemMessageText {

    /** Localized format strings supplied by the caller (Android resources or tests). */
    public static final class Strings {
        public final String created;
        public final String added;
        public final String removed;
        public final String left;
        public final String you;
        public final String youObject;
        public final String unknownMember;

        public Strings(String created, String added, String removed, String left,
                       String you, String youObject, String unknownMember) {
            this.created = created;
            this.added = added;
            this.removed = removed;
            this.left = left;
            this.you = you;
            this.youObject = youObject;
            this.unknownMember = unknownMember;
        }
    }

    private GroupSystemMessageText() {
    }

    public static String build(DisplayMessage message, String myUid,
                               Map<String, String> memberNames, Strings strings) {
        if (message == null || strings == null || !message.isSystem()) {
            return "";
        }

        String actor = nameOf(message.getSenderId(), message.getSenderName(),
                myUid, memberNames, strings, true);
        String target = nameOf(message.getTargetUserId(), null,
                myUid, memberNames, strings, false);

        String event = message.getSystemEvent();
        if (GroupModel.EVENT_CREATED.equals(event)) {
            return format(strings.created, actor);
        }
        if (GroupModel.EVENT_ADDED.equals(event)) {
            return format(strings.added, actor, target);
        }
        if (GroupModel.EVENT_REMOVED.equals(event)) {
            return format(strings.removed, actor, target);
        }
        if (GroupModel.EVENT_LEFT.equals(event)) {
            return format(strings.left, actor);
        }
        return "";
    }

    private static String nameOf(String id, String storedName, String myUid,
                                 Map<String, String> memberNames, Strings strings,
                                 boolean subject) {
        if (id == null || id.isEmpty()) {
            return strings.unknownMember;
        }
        if (id.equals(myUid)) {
            return subject ? strings.you : strings.youObject;
        }
        if (storedName != null && !storedName.trim().isEmpty()) {
            return storedName;
        }
        String cached = memberNames == null ? null : memberNames.get(id);
        return cached != null && !cached.trim().isEmpty() ? cached : strings.unknownMember;
    }

    private static String format(String template, Object... args) {
        if (template == null) {
            return "";
        }
        try {
            return String.format(Locale.getDefault(), template, args);
        } catch (RuntimeException e) {
            return "";
        }
    }
}
