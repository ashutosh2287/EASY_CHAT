package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Null-safe model and pure builders for the separate groups collection. */
public class GroupModel {

    public static final String TYPE_TEXT = "text";
    public static final String TYPE_SYSTEM = "system";

    public static final String EVENT_CREATED = "created";
    public static final String EVENT_ADDED = "added";
    public static final String EVENT_REMOVED = "removed";
    public static final String EVENT_LEFT = "left";

    public static final int MIN_MEMBERS = 2;
    public static final int MAX_MEMBERS = 50;
    public static final int MAX_NAME_LENGTH = 40;
    public static final int MAX_MESSAGE_LENGTH = 5000;

    @DocumentId
    private String groupId;
    private String name;
    private String photoUrl;
    private String createdBy;
    private Timestamp createdAt;
    private List<String> members = new ArrayList<>();
    private List<String> admins = new ArrayList<>();
    private String lastMessage;
    private String lastMessageSenderId;
    private String lastMessageSenderName;
    private Timestamp lastMessageTimestamp;

    public GroupModel() {
    }

    public static GroupModel from(DocumentSnapshot snapshot) {
        if (snapshot == null) {
            return new GroupModel();
        }
        return from(snapshot.getData(), snapshot.getId());
    }

    public static GroupModel from(Map<String, Object> data, String documentId) {
        GroupModel model = new GroupModel();
        model.setGroupId(documentId);
        if (data == null) {
            return model;
        }

        model.setName(asString(data.get("name")));
        model.setPhotoUrl(asString(data.get("photoUrl")));
        model.setCreatedBy(asString(data.get("createdBy")));
        model.setCreatedAt(asTimestamp(data.get("createdAt")));
        model.setMembers(asStringList(data.get("members")));
        model.setAdmins(asStringList(data.get("admins")));
        model.setLastMessage(asString(data.get("lastMessage")));
        model.setLastMessageSenderId(asString(data.get("lastMessageSenderId")));
        model.setLastMessageSenderName(asString(data.get("lastMessageSenderName")));
        model.setLastMessageTimestamp(asTimestamp(data.get("lastMessageTimestamp")));
        return model;
    }

    /** Validates create limits before a write is attempted. */
    public static void validateCreation(String name, String creatorId, String creatorName,
                                        List<String> memberIds) {
        validateName(name);
        if (creatorId == null || creatorId.trim().isEmpty()) {
            throw new IllegalArgumentException("Creator id is required");
        }
        if (creatorName == null || creatorName.trim().isEmpty()) {
            throw new IllegalArgumentException("Creator name is required");
        }
        if (memberIds == null || memberIds.size() < MIN_MEMBERS || memberIds.size() > MAX_MEMBERS) {
            throw new IllegalArgumentException("Group must have between 2 and 50 members");
        }
        if (!memberIds.contains(creatorId)) {
            throw new IllegalArgumentException("Creator must be a member");
        }
        if (distinctCount(memberIds) != memberIds.size()) {
            throw new IllegalArgumentException("Duplicate members are not allowed");
        }
    }

    public static void validateName(String name) {
        if (name == null || name.trim().isEmpty() || name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Group name must be 1-40 characters");
        }
    }

    /** Pure builder so unit tests can assert exact keys without a Firestore runtime. */
    public static Map<String, Object> toGroupCreateMap(String name, String photoUrl,
                                                       String creatorId, String creatorName,
                                                       List<String> memberIds,
                                                       Object createdAt, Object lastMessageTimestamp) {
        validateCreation(name, creatorId, creatorName, memberIds);
        Map<String, Object> data = new HashMap<>();
        data.put("name", name);
        if (photoUrl != null && !photoUrl.trim().isEmpty()) {
            data.put("photoUrl", photoUrl);
        }
        data.put("createdBy", creatorId);
        data.put("createdAt", createdAt);
        data.put("members", new ArrayList<>(memberIds));
        data.put("admins", new ArrayList<>(Arrays.asList(creatorId)));
        data.put("lastMessage", "");
        data.put("lastMessageSenderId", creatorId);
        data.put("lastMessageSenderName", creatorName);
        data.put("lastMessageTimestamp", lastMessageTimestamp);
        return data;
    }

    public static Map<String, Object> toTextMessageMap(String senderId, String senderName,
                                                       String text, Object timestamp) {
        if (senderId == null || senderId.isEmpty()) {
            throw new IllegalArgumentException("Sender id is required");
        }
        if (senderName == null || senderName.isEmpty()) {
            throw new IllegalArgumentException("Sender name is required");
        }
        if (text == null || text.trim().isEmpty() || text.length() > MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException("Message must be 1-5000 characters");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", senderId);
        data.put("senderName", senderName);
        data.put("text", text);
        data.put("timestamp", timestamp);
        data.put("type", TYPE_TEXT);
        return data;
    }

    public static Map<String, Object> toSystemMessageMap(String senderId, String senderName,
                                                         Object timestamp, String systemEvent,
                                                         String targetUserId) {
        if (senderId == null || senderId.isEmpty()) {
            throw new IllegalArgumentException("Sender id is required");
        }
        if (senderName == null || senderName.isEmpty()) {
            throw new IllegalArgumentException("Sender name is required");
        }
        if (!isKnownEvent(systemEvent)) {
            throw new IllegalArgumentException("Unknown system event");
        }
        if (targetUserId == null || targetUserId.isEmpty()) {
            throw new IllegalArgumentException("Target user id is required");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", senderId);
        data.put("senderName", senderName);
        data.put("timestamp", timestamp);
        data.put("type", TYPE_SYSTEM);
        data.put("systemEvent", systemEvent);
        data.put("targetUserId", targetUserId);
        return data;
    }

    public static boolean isKnownEvent(String event) {
        return EVENT_CREATED.equals(event) || EVENT_ADDED.equals(event)
               || EVENT_REMOVED.equals(event) || EVENT_LEFT.equals(event);
    }

    public boolean isMember(String userId) {
        return userId != null && members != null && members.contains(userId);
    }

    public boolean isAdmin(String userId) {
        return userId != null && admins != null && admins.contains(userId);
    }

    public List<String> withMember(String userId) {
        List<String> result = copyOf(members);
        if (userId != null && !result.contains(userId)) {
            result.add(userId);
        }
        return result;
    }

    public List<String> withoutMember(String userId) {
        List<String> result = copyOf(members);
        if (userId != null) {
            result.remove(userId);
        }
        return result;
    }

    public List<String> withAdmin(String userId) {
        List<String> result = copyOf(admins);
        if (userId != null && !result.contains(userId)) {
            result.add(userId);
        }
        return result;
    }

    public List<String> withoutAdmin(String userId) {
        List<String> result = copyOf(admins);
        if (userId != null) {
            result.remove(userId);
        }
        return result;
    }

    public String getGroupId() {
        return groupId;
    }

    public void setGroupId(String groupId) {
        this.groupId = groupId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public void setPhotoUrl(String photoUrl) {
        this.photoUrl = photoUrl;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public List<String> getMembers() {
        return members;
    }

    public void setMembers(List<String> members) {
        this.members = asStringList(members);
    }

    public List<String> getAdmins() {
        return admins;
    }

    public void setAdmins(List<String> admins) {
        this.admins = asStringList(admins);
    }

    public String getLastMessage() {
        return lastMessage;
    }

    public void setLastMessage(String lastMessage) {
        this.lastMessage = lastMessage;
    }

    public String getLastMessageSenderId() {
        return lastMessageSenderId;
    }

    public void setLastMessageSenderId(String lastMessageSenderId) {
        this.lastMessageSenderId = lastMessageSenderId;
    }

    public String getLastMessageSenderName() {
        return lastMessageSenderName;
    }

    public void setLastMessageSenderName(String lastMessageSenderName) {
        this.lastMessageSenderName = lastMessageSenderName;
    }

    public Timestamp getLastMessageTimestamp() {
        return lastMessageTimestamp;
    }

    public void setLastMessageTimestamp(Timestamp lastMessageTimestamp) {
        this.lastMessageTimestamp = lastMessageTimestamp;
    }

    private static List<String> copyOf(List<String> source) {
        return source == null ? new ArrayList<>() : new ArrayList<>(source);
    }

    private static int distinctCount(List<String> values) {
        List<String> distinct = new ArrayList<>();
        for (String value : values) {
            if (value != null && !distinct.contains(value)) {
                distinct.add(value);
            }
        }
        return distinct.size();
    }

    private static String asString(Object value) {
        return value instanceof String ? (String) value : null;
    }

    private static List<String> asStringList(Object value) {
        List<String> result = new ArrayList<>();
        if (!(value instanceof List)) {
            return result;
        }
        for (Object item : (List<?>) value) {
            if (item instanceof String && !((String) item).isEmpty()) {
                result.add((String) item);
            }
        }
        return result;
    }

    private static Timestamp asTimestamp(Object value) {
        if (value instanceof Timestamp) {
            return (Timestamp) value;
        }
        if (value instanceof Date) {
            return new Timestamp((Date) value);
        }
        if (value instanceof Number) {
            return new Timestamp(new Date(((Number) value).longValue()));
        }
        return null;
    }
}
