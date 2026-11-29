package com.chatterbox.easychat.model;

import com.chatterbox.easychat.utils.AndroidUtil;
import com.google.firebase.Timestamp;
import android.content.Context;

import java.util.Objects;

public class UserModel {
    private String phone;
    private String username;
    private String usernameLower;  // lowercase(username), for case-insensitive search
    private Timestamp createdTimestamp;
    private Timestamp lastSeenTimestamp;  // last activity timestamp (for "online" status)
    private String userId;
    private String fcmToken;
    private String profilePic;  // Profile picture URL
    private Boolean generateLinkPreviews; // Absent means enabled for legacy accounts.

    // Default constructor
    public UserModel() {
    }

    // Constructor with user details
    public UserModel(String phone, String username, Timestamp createdTimestamp, String userId) {
        this.phone = phone;
        this.username = username;
        this.createdTimestamp = createdTimestamp;
        this.userId = userId;
        this.profilePic = "profilePics/default_profile_pic.png"; // Default profile picture
    }

    // Getters and Setters
    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getUsernameLower() {
        return usernameLower;
    }

    public void setUsernameLower(String usernameLower) {
        this.usernameLower = usernameLower;
    }

    public Timestamp getCreatedTimestamp() {
        return createdTimestamp;
    }

    public void setCreatedTimestamp(Timestamp createdTimestamp) {
        this.createdTimestamp = createdTimestamp;
    }

    public Timestamp getLastSeenTimestamp() {
        return lastSeenTimestamp;
    }

    public void setLastSeenTimestamp(Timestamp lastSeenTimestamp) {
        this.lastSeenTimestamp = lastSeenTimestamp;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getFcmToken() {
        return fcmToken;
    }

    public void setFcmToken(String fcmToken) {
        this.fcmToken = fcmToken;
    }

    public String getProfilePic() {
        return profilePic;
    }

    public void setProfilePic(String profilePic) {
        this.profilePic = profilePic;
    }

    public boolean isGenerateLinkPreviews() {
        return !Boolean.FALSE.equals(generateLinkPreviews);
    }

    public void setGenerateLinkPreviews(Boolean generateLinkPreviews) {
        this.generateLinkPreviews = generateLinkPreviews;
    }

    // Method to update profile picture in Firestore
    public void updateProfilePictureInFirestore(Context context, String imageUrl, com.chatterbox.easychat.repository.UserRepository userRepository, com.google.android.gms.tasks.OnCompleteListener<Void> callback) {
        this.profilePic = imageUrl; // Update profile picture URL
        userRepository.updateProfilePic(imageUrl, callback);
    }
}
