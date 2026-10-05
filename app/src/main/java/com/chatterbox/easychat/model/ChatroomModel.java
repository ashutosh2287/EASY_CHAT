package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChatroomModel {
    String chatroomId;
    List<String> userIds;
    Timestamp lastMessageTimestamp;
    String lastMessageSenderId;
    String lastMessage;
    private String otherUserProfilePic;
    private String otherUserName;
    private Map<String, String> otherUserNames;
    private Map<String, String> otherUserProfilePics;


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

    public boolean hasOtherUserMetadata(String userId) {
        return userId != null && otherUserNames != null
                && otherUserNames.containsKey(userId)
                && otherUserProfilePics != null
                && otherUserProfilePics.containsKey(userId);
    }

    private String getStringForUser(Map<String, String> values, String userId) {
        return values == null || userId == null ? null : values.get(userId);
    }

}

