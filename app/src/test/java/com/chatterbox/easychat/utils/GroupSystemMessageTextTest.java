package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.GroupMessageModel;
import com.chatterbox.easychat.model.GroupModel;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class GroupSystemMessageTextTest {

    private static final GroupSystemMessageText.Strings STRINGS =
            new GroupSystemMessageText.Strings(
                    "%1$s created the group",
                    "%1$s added %2$s",
                    "%1$s removed %2$s",
                    "%1$s left the group",
                    "You",
                    "you",
                    "a member");

    private static GroupMessageModel system(String event, String senderId, String senderName,
                                             String targetId) {
        GroupMessageModel model = new GroupMessageModel();
        model.setType(GroupModel.TYPE_SYSTEM);
        model.setSystemEvent(event);
        model.setSenderId(senderId);
        model.setSenderName(senderName);
        model.setTargetUserId(targetId);
        return model;
    }

    private static Map<String, String> names(String... pairs) {
        Map<String, String> result = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put(pairs[i], pairs[i + 1]);
        }
        return result;
    }

    @Test
    public void createdUsesActorName() {
        assertEquals("Alice created the group", GroupSystemMessageText.build(
                system(GroupModel.EVENT_CREATED, "alice", "Alice", "alice"),
                "me", Collections.emptyMap(), STRINGS));
    }

    @Test
    public void createdByMeUsesYou() {
        assertEquals("You created the group", GroupSystemMessageText.build(
                system(GroupModel.EVENT_CREATED, "me", "Me", "me"),
                "me", Collections.emptyMap(), STRINGS));
    }

    @Test
    public void addedResolvesTargetNameFromCache() {
        assertEquals("Alice added Bob", GroupSystemMessageText.build(
                system(GroupModel.EVENT_ADDED, "alice", "Alice", "bob"),
                "me", names("bob", "Bob"), STRINGS));
    }

    @Test
    public void addedTargetMeUsesYou() {
        assertEquals("Alice added you", GroupSystemMessageText.build(
                system(GroupModel.EVENT_ADDED, "alice", "Alice", "me"),
                "me", Collections.emptyMap(), STRINGS));
    }

    @Test
    public void removedByMeUsesYouForActor() {
        assertEquals("You removed Bob", GroupSystemMessageText.build(
                system(GroupModel.EVENT_REMOVED, "me", "Me", "bob"),
                "me", names("bob", "Bob"), STRINGS));
    }

    @Test
    public void leftByMeUsesYou() {
        assertEquals("You left the group", GroupSystemMessageText.build(
                system(GroupModel.EVENT_LEFT, "me", "Me", "me"),
                "me", Collections.emptyMap(), STRINGS));
    }

    @Test
    public void unknownTargetUsesFallback() {
        assertEquals("Alice added a member", GroupSystemMessageText.build(
                system(GroupModel.EVENT_ADDED, "alice", "Alice", "bob"),
                "me", Collections.emptyMap(), STRINGS));
    }

    @Test
    public void textMessagesAndUnknownEventsRenderNothing() {
        GroupMessageModel text = new GroupMessageModel();
        text.setType(GroupModel.TYPE_TEXT);
        text.setText("hello");
        text.setSenderId("alice");
        text.setSenderName("Alice");
        assertEquals("", GroupSystemMessageText.build(text, "me", Collections.emptyMap(), STRINGS));

        assertEquals("", GroupSystemMessageText.build(
                system("unknown", "alice", "Alice", "bob"),
                "me", Collections.emptyMap(), STRINGS));
    }
}
