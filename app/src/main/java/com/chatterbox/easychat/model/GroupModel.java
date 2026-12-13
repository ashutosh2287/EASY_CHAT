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
    public static final String TYPE_POLL = "poll";
    public static final String TYPE_EVENT = "event";

    public static final String EVENT_CREATED = "created";
    public static final String EVENT_ADDED = "added";
    public static final String EVENT_REMOVED = "removed";
    public static final String EVENT_LEFT = "left";

    public static final int MIN_MEMBERS = 2;
    public static final int MAX_MEMBERS = 50;
    public static final int MAX_NAME_LENGTH = 40;
    public static final int MAX_MESSAGE_LENGTH = 5000;
    public static final int MAX_POLL_QUESTION_LENGTH = 200;
    public static final int MAX_POLL_OPTION_LENGTH = 60;
    public static final int MIN_POLL_OPTIONS = 2;
    public static final int MAX_POLL_OPTIONS = 6;
    public static final int MAX_EVENT_TITLE_LENGTH = 100;
    public static final int MAX_EVENT_LOCATION_LENGTH = 100;
    public static final int MAX_EVENT_NOTE_LENGTH = 500;
    public static final int MAX_DESCRIPTION_LENGTH = 200;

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
    private String lastMessageType;
    private long lastMessageDurationMs;
    private Map<String, Timestamp> lastRead = new HashMap<>();
    private Map<String, Timestamp> clearedAt = new HashMap<>();
    private String pinnedMessageId;
    private String description;
    private boolean adminsOnly;
    private Long disappearAfterSec;            // 0, 86400, 604800, 7776000; null = 0 (off)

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
        model.setLastMessageType(asString(data.get("lastMessageType")));
        model.setLastMessageDurationMs(data.get("lastMessageDurationMs") instanceof Number
                ? ((Number) data.get("lastMessageDurationMs")).longValue() : 0);
        model.setLastRead(asTimestampMap(data.get("lastRead")));
        model.setClearedAt(asTimestampMap(data.get("clearedAt")));
        model.setPinnedMessageId(asString(data.get("pinnedMessageId")));
        model.setDescription(asString(data.get("description")));
        model.setAdminsOnly(data.get("adminsOnly") instanceof Boolean
                && (Boolean) data.get("adminsOnly"));
        model.setDisappearAfterSec(asLong(data.get("disappearAfterSec")));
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

    /** Empty clears the description; otherwise at most 200 characters. */
    public static void validateDescription(String description) {
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("Description must be at most 200 characters");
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
        return toTextMessageMap(senderId, senderName, text, timestamp, null, false);
    }

    public static Map<String, Object> toTextMessageMap(String senderId, String senderName,
                                                       String text, Object timestamp,
                                                       Map<String, Object> replyTo) {
        return toTextMessageMap(senderId, senderName, text, timestamp, replyTo, false);
    }

    public static Map<String, Object> toTextMessageMap(String senderId, String senderName,
                                                       String text, Object timestamp,
                                                       Map<String, Object> replyTo,
                                                       boolean forwarded) {
        return toTextMessageMap(senderId, senderName, text, timestamp, replyTo, forwarded, null);
    }

    public static Map<String, Object> toTextMessageMap(String senderId, String senderName,
                                                       String text, Object timestamp,
                                                       Map<String, Object> replyTo,
                                                       boolean forwarded,
                                                       Map<String, Object> linkPreview) {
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
        if (replyTo != null) {
            data.put("replyTo", replyTo);
        }
        if (forwarded) {
            data.put("forwarded", true);
        }
        if (linkPreview != null) {
            data.put("linkPreview", linkPreview);
        }
        return data;
    }

    /** Same limits the Firestore rules enforce, reusable before showing a composer. */
    public static void validatePoll(String question, List<String> options) {
        if (question == null || question.trim().isEmpty()
                || question.length() > MAX_POLL_QUESTION_LENGTH) {
            throw new IllegalArgumentException("Question must be 1-200 characters");
        }
        if (options == null || options.size() < MIN_POLL_OPTIONS
                || options.size() > MAX_POLL_OPTIONS) {
            throw new IllegalArgumentException("Poll needs between 2 and 6 options");
        }
        for (String option : options) {
            if (option == null || option.trim().isEmpty()
                    || option.length() > MAX_POLL_OPTION_LENGTH) {
                throw new IllegalArgumentException("Options must be 1-60 characters");
            }
        }
    }

    /** Pure poll builder; validates the same limits the Firestore rules enforce. */
    public static Map<String, Object> toPollMessageMap(String senderId, String senderName,
                                                       String question, List<String> options,
                                                       boolean multiChoice, boolean anonymous,
                                                       Long closesAtMillis, Object timestamp) {
        if (senderId == null || senderId.isEmpty()) {
            throw new IllegalArgumentException("Sender id is required");
        }
        if (senderName == null || senderName.isEmpty()) {
            throw new IllegalArgumentException("Sender name is required");
        }
        validatePoll(question, options);
        List<String> cleaned = new ArrayList<>(options);
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", senderId);
        data.put("senderName", senderName);
        data.put("timestamp", timestamp);
        data.put("type", TYPE_POLL);
        data.put("question", question);
        data.put("options", cleaned);
        data.put("multiChoice", multiChoice);
        data.put("anonymous", anonymous);
        data.put("votes", new HashMap<String, Object>());
        if (closesAtMillis != null) {
            data.put("closesAt", new Timestamp(new Date(closesAtMillis)));
        }
        return data;
    }

    /** Same limits the Firestore rules enforce, reusable before showing a composer. */
    public static void validateEvent(String title, Long startAtMillis, Long endAtMillis,
                                     String location, String note) {
        if (title == null || title.trim().isEmpty()
                || title.length() > MAX_EVENT_TITLE_LENGTH) {
            throw new IllegalArgumentException("Title must be 1-100 characters");
        }
        if (startAtMillis == null) {
            throw new IllegalArgumentException("Start time is required");
        }
        if (endAtMillis != null && endAtMillis < startAtMillis) {
            throw new IllegalArgumentException("End time must be after the start");
        }
        if (location != null && location.length() > MAX_EVENT_LOCATION_LENGTH) {
            throw new IllegalArgumentException("Location must be at most 100 characters");
        }
        if (note != null && note.length() > MAX_EVENT_NOTE_LENGTH) {
            throw new IllegalArgumentException("Note must be at most 500 characters");
        }
    }

    public static Map<String, Object> toEventMessageMap(String senderId, String senderName,
                                                        String title, Long startAtMillis,
                                                        Long endAtMillis, String location,
                                                        String note, Object timestamp) {
        if (senderId == null || senderId.isEmpty()) {
            throw new IllegalArgumentException("Sender id is required");
        }
        if (senderName == null || senderName.isEmpty()) {
            throw new IllegalArgumentException("Sender name is required");
        }
        validateEvent(title, startAtMillis, endAtMillis, location, note);
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", senderId);
        data.put("senderName", senderName);
        data.put("timestamp", timestamp);
        data.put("type", TYPE_EVENT);
        data.put("title", title);
        data.put("startAt", new Timestamp(new Date(startAtMillis)));
        if (endAtMillis != null) {
            data.put("endAt", new Timestamp(new Date(endAtMillis)));
        }
        if (location != null && !location.trim().isEmpty()) {
            data.put("location", location);
        }
        if (note != null && !note.trim().isEmpty()) {
            data.put("note", note);
        }
        data.put("rsvp", new HashMap<String, Object>());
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

    public String getPinnedMessageId() {
        return pinnedMessageId;
    }

    public void setPinnedMessageId(String pinnedMessageId) {
        this.pinnedMessageId = pinnedMessageId;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isAdminsOnly() {
        return adminsOnly;
    }

    public void setAdminsOnly(boolean adminsOnly) {
        this.adminsOnly = adminsOnly;
    }

    public Long getDisappearAfterSec() {
        return disappearAfterSec;
    }

    public void setDisappearAfterSec(Long disappearAfterSec) {
        if (disappearAfterSec != null && !DisappearDurations.isAllowed(disappearAfterSec)) {
            throw new IllegalArgumentException("Invalid disappearAfterSec value");
        }
        this.disappearAfterSec = disappearAfterSec;
    }

    public long getDisappearAfterSecOrDefault() {
        return disappearAfterSec != null ? disappearAfterSec : DisappearDurations.OFF;
    }

    public boolean hasDisappearingMessagesEnabled() {
        return getDisappearAfterSecOrDefault() > 0;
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

    public String getLastMessageType() {
        return lastMessageType;
    }

    public void setLastMessageType(String lastMessageType) {
        this.lastMessageType = lastMessageType;
    }

    public long getLastMessageDurationMs() {
        return lastMessageDurationMs;
    }

    public void setLastMessageDurationMs(long lastMessageDurationMs) {
        this.lastMessageDurationMs = lastMessageDurationMs;
    }

    public Map<String, Timestamp> getLastRead() {
        return lastRead;
    }

    public void setLastRead(Map<String, Timestamp> lastRead) {
        this.lastRead = lastRead == null ? new HashMap<>() : new HashMap<>(lastRead);
    }

    /** Null for legacy groups that never recorded a read time. */
    public Timestamp getLastRead(String userId) {
        return userId == null || lastRead == null ? null : lastRead.get(userId);
    }

    public Map<String, Timestamp> getClearedAt() {
        return clearedAt;
    }

    public void setClearedAt(Map<String, Timestamp> clearedAt) {
        this.clearedAt = clearedAt == null ? new HashMap<>() : new HashMap<>(clearedAt);
    }

    /** Null for legacy groups that never recorded a clear cutoff. */
    public Timestamp getClearedAt(String userId) {
        return userId == null || clearedAt == null ? null : clearedAt.get(userId);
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

    private static Map<String, Timestamp> asTimestampMap(Object value) {
        Map<String, Timestamp> result = new HashMap<>();
        if (!(value instanceof Map)) {
            return result;
        }
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
            if (entry.getKey() instanceof String) {
                result.put((String) entry.getKey(), asTimestamp(entry.getValue()));
            }
        }
        return result;
    }

    private static Long asLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String) {
            try {
                return Long.parseLong((String) value);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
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
