package com.chatterbox.easychat.model;

import com.chatterbox.easychat.utils.UnreadCounts;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChatroomModel {
    String chatroomId;
    List<String> userIds;
    Timestamp lastMessageTimestamp;
    String lastMessageSenderId;
    String lastMessage;
    private String lastMessageType;
    private long lastMessageDurationMs;
    private String otherUserProfilePic;
    private String otherUserName;
    private Map<String, String> otherUserNames;
    private Map<String, String> otherUserProfilePics;
    private Map<String, Long> unreadCounts;   // uid -> unread message count
    private Map<String, Timestamp> lastRead;   // uid -> last read timestamp (read receipts)
    private Map<String, Timestamp> clearedAt;  // uid -> clear-chat cutoff for that user
    private Long disappearAfterSec;            // 0, 86400, 604800, 7776000; null = 0 (off)

    public ChatroomModel() {
    }

    public ChatroomModel(String chatroomId, List<String> userIds, Timestamp lastMessageTimestamp, String lastMessageSenderId, String lastMessage) {
        this.chatroomId = chatroomId;
        this.userIds = userIds;
        this.lastMessageTimestamp = lastMessageTimestamp;
        this.lastMessageSenderId = lastMessageSenderId;
        this.lastMessage = lastMessage;
    }

    public ChatroomModel(String chatroomId, List<String> userIds, Timestamp lastMessageTimestamp, String lastMessage) {
        this.chatroomId = chatroomId;
        this.userIds = userIds;
        this.lastMessageTimestamp = lastMessageTimestamp;
        this.lastMessageSenderId = null;  // optional for first time
        this.lastMessage = lastMessage;
    }

    /**
     * Null-safe parser for both current and legacy documents. Firestore's default
     * object mapper throws on a field whose stored type no longer matches the
     * declared Java type; older rooms contain missing/null metadata maps and
     * occasionally non-Timestamp values, so parse defensively instead.
     */
    public static ChatroomModel from(DocumentSnapshot snapshot) {
        if (snapshot == null) {
            return new ChatroomModel();
        }
        return from(snapshot.getData(), snapshot.getId());
    }

    public static ChatroomModel from(Map<String, Object> data, String documentId) {
        ChatroomModel model = new ChatroomModel();
        if (data == null) {
            model.setChatroomId(documentId);
            return model;
        }

        String storedId = asString(data.get("chatroomId"));
        model.setChatroomId(storedId != null && !storedId.isEmpty() ? storedId : documentId);
        model.setUserIds(asStringList(data.get("userIds")));
        model.setLastMessageTimestamp(asTimestamp(data.get("lastMessageTimestamp")));
        model.setLastMessageSenderId(asString(data.get("lastMessageSenderId")));
        model.setLastMessage(asString(data.get("lastMessage")));
        model.setLastMessageType(asString(data.get("lastMessageType")));
        model.setLastMessageDurationMs(data.get("lastMessageDurationMs") instanceof Number
                ? ((Number) data.get("lastMessageDurationMs")).longValue() : 0);
        model.setOtherUserName(asString(data.get("otherUserName")));
        model.setOtherUserProfilePic(asString(data.get("otherUserProfilePic")));
        model.setOtherUserNames(asStringMap(data.get("otherUserNames")));
        model.setOtherUserProfilePics(asStringMap(data.get("otherUserProfilePics")));
        model.setUnreadCounts(asLongMap(data.get("unreadCounts")));
        model.setLastRead(asTimestampMap(data.get("lastRead")));
        model.setClearedAt(asTimestampMap(data.get("clearedAt")));
        model.setDisappearAfterSec(asLong(data.get("disappearAfterSec")));
        return model;
    }

    public String getChatroomId() {
        return chatroomId;
    }

    public void setChatroomId(String chatroomId) {
        this.chatroomId = chatroomId;
    }

    public List<String> getUserIds() {
        return userIds;
    }

    public void setUserIds(List<String> userIds) {
        this.userIds = userIds;
    }

    public Timestamp getLastMessageTimestamp() {
        return lastMessageTimestamp;
    }

    public void setLastMessageTimestamp(Timestamp lastMessageTimestamp) {
        this.lastMessageTimestamp = lastMessageTimestamp;
    }

    public String getLastMessageSenderId() {
        return lastMessageSenderId;
    }

    public void setLastMessageSenderId(String lastMessageSenderId) {
        this.lastMessageSenderId = lastMessageSenderId;
    }

    public String getLastMessage() {
        return lastMessage;
    }

    public void setLastMessage(String lastMessage) {
        this.lastMessage = lastMessage;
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

    public String getOtherUserProfilePic() {
        return otherUserProfilePic;
    }

    public void setOtherUserProfilePic(String otherUserProfilePic) {
        this.otherUserProfilePic = otherUserProfilePic;
    }

    public String getOtherUserName() {
        return otherUserName;
    }

    public void setOtherUserName(String otherUserName) {
        this.otherUserName = otherUserName;
    }

    public Map<String, String> getOtherUserNames() {
        return otherUserNames;
    }

    public void setOtherUserNames(Map<String, String> otherUserNames) {
        this.otherUserNames = otherUserNames;
    }

    public String getOtherUserName(String userId) {
        return getStringForUser(otherUserNames, userId);
    }

    public Map<String, String> getOtherUserProfilePics() {
        return otherUserProfilePics;
    }

    public void setOtherUserProfilePics(Map<String, String> otherUserProfilePics) {
        this.otherUserProfilePics = otherUserProfilePics;
    }

    public String getOtherUserProfilePic(String userId) {
        return getStringForUser(otherUserProfilePics, userId);
    }

    public Map<String, Long> getUnreadCounts() {
        return unreadCounts;
    }

    public void setUnreadCounts(Map<String, Long> unreadCounts) {
        this.unreadCounts = unreadCounts;
    }

    /** Number of unread messages for the given user (0 when unknown). */
    public long getUnreadCount(String userId) {
        if (unreadCounts == null || userId == null) {
            return 0;
        }
        Long count = unreadCounts.get(userId);
        return count == null ? 0L : UnreadCounts.nonNegative(count);
    }

    public Map<String, Timestamp> getLastRead() {
        return lastRead;
    }

    public void setLastRead(Map<String, Timestamp> lastRead) {
        this.lastRead = lastRead;
    }

    /** Timestamp at which the given user last read the chat (may be null). */
    public Timestamp getLastRead(String userId) {
        if (lastRead == null || userId == null) {
            return null;
        }
        return lastRead.get(userId);
    }

    public Map<String, Timestamp> getClearedAt() {
        return clearedAt;
    }

    public void setClearedAt(Map<String, Timestamp> clearedAt) {
        this.clearedAt = clearedAt;
    }

    /** Timestamp at which the given user cleared the chat (may be null). */
    public Timestamp getClearedAt(String userId) {
        if (clearedAt == null || userId == null) {
            return null;
        }
        return clearedAt.get(userId);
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

    public boolean hasOtherUserMetadata(String userId) {
        return userId != null && otherUserNames != null
                && otherUserNames.containsKey(userId)
                && otherUserProfilePics != null
                && otherUserProfilePics.containsKey(userId);
    }

    private String getStringForUser(Map<String, String> values, String userId) {
        return values == null || userId == null ? null : values.get(userId);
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

    private static Map<String, String> asStringMap(Object value) {
        Map<String, String> result = new HashMap<>();
        if (!(value instanceof Map)) {
            return result;
        }
        for (Map.Entry<Object, Object> entry : ((Map<Object, Object>) value).entrySet()) {
            if (entry.getKey() instanceof String) {
                Object item = entry.getValue();
                result.put((String) entry.getKey(), item == null ? null : item.toString());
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

    @SuppressWarnings("unchecked")
    private static Map<String, Long> asLongMap(Object value) {
        Map<String, Long> result = new HashMap<>();
        if (!(value instanceof Map)) {
            return result;
        }
        for (Map.Entry<Object, Object> entry : ((Map<Object, Object>) value).entrySet()) {
            if (entry.getKey() instanceof String && entry.getValue() instanceof Number) {
                result.put((String) entry.getKey(), ((Number) entry.getValue()).longValue());
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Timestamp> asTimestampMap(Object value) {
        Map<String, Timestamp> result = new HashMap<>();
        if (!(value instanceof Map)) {
            return result;
        }
        for (Map.Entry<Object, Object> entry : ((Map<Object, Object>) value).entrySet()) {
            if (entry.getKey() instanceof String) {
                Timestamp timestamp = asTimestamp(entry.getValue());
                if (timestamp != null) {
                    result.put((String) entry.getKey(), timestamp);
                }
            }
        }
        return result;
    }
}