package com.chatterbox.easychat.model;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Owner-only privacy settings stored at users/{uid}/settings/privacy. */
public final class PrivacySettings {

    public static final String EVERYONE = "everyone";
    public static final String CONTACTS = "contacts";
    public static final String NOBODY = "nobody";
    public static final String SELECTED = "selected";
    public static final String EXCEPT = "except";

    public static final int MAX_STATUS_UIDS = 50;

    private String lastSeen = CONTACTS;
    private String profilePhoto = CONTACTS;
    private String status = CONTACTS;
    private List<String> statusUids = new ArrayList<>();
    private boolean readReceipts = true;
    private String addToGroups = CONTACTS;
    private String findByUsername = EVERYONE;
    private boolean linkPreviews = true;
    private boolean notifyPreview = true;

    public static PrivacySettings defaults() {
        return new PrivacySettings();
    }

    public static PrivacySettings from(DocumentSnapshot snapshot) {
        PrivacySettings settings = new PrivacySettings();
        if (snapshot == null || !snapshot.exists()) {
            return settings;
        }
        settings.lastSeen = string(snapshot.get("lastSeen"), settings.lastSeen);
        settings.profilePhoto = string(snapshot.get("profilePhoto"), settings.profilePhoto);
        settings.status = string(snapshot.get("status"), settings.status);
        settings.statusUids = strings(snapshot.get("statusUids"));
        settings.readReceipts = bool(snapshot.get("readReceipts"), settings.readReceipts);
        settings.addToGroups = string(snapshot.get("addToGroups"), settings.addToGroups);
        settings.findByUsername = string(snapshot.get("findByUsername"), settings.findByUsername);
        settings.linkPreviews = bool(snapshot.get("linkPreviews"), settings.linkPreviews);
        settings.notifyPreview = bool(snapshot.get("notifyPreview"), settings.notifyPreview);
        return settings;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> data = new HashMap<>();
        data.put("lastSeen", lastSeen);
        data.put("profilePhoto", profilePhoto);
        data.put("status", status);
        data.put("statusUids", new ArrayList<>(statusUids));
        data.put("readReceipts", readReceipts);
        data.put("addToGroups", addToGroups);
        data.put("findByUsername", findByUsername);
        data.put("linkPreviews", linkPreviews);
        data.put("notifyPreview", notifyPreview);
        return data;
    }

    public boolean isValid() {
        return in(lastSeen, EVERYONE, CONTACTS, NOBODY)
                && in(profilePhoto, EVERYONE, CONTACTS, NOBODY)
                && in(status, CONTACTS, SELECTED, EXCEPT)
                && statusUids.size() <= MAX_STATUS_UIDS
                && uniqueStatusUids()
                && in(addToGroups, EVERYONE, CONTACTS)
                && in(findByUsername, EVERYONE, NOBODY);
    }

    public boolean canSeeLastSeen(String viewerUid, boolean contact, boolean blocked) {
        return canSee(lastSeen, viewerUid, null, contact, blocked);
    }

    public boolean canSeeProfilePhoto(String viewerUid, boolean contact, boolean blocked) {
        return canSee(profilePhoto, viewerUid, null, contact, blocked);
    }

    public boolean canSeeStatus(String ownerUid, String viewerUid, boolean contact, boolean blocked) {
        return canSee(status, viewerUid, ownerUid, contact, blocked);
    }

    private boolean canSee(String audience, String viewerUid, String ownerUid,
                           boolean contact, boolean blocked) {
        if (viewerUid != null && viewerUid.equals(ownerUid)) {
            return true;
        }
        if (viewerUid == null || blocked) {
            return false;
        }
        if (EVERYONE.equals(audience)) {
            return true;
        }
        if (CONTACTS.equals(audience)) {
            return contact;
        }
        if (SELECTED.equals(audience)) {
            return statusUids.contains(viewerUid);
        }
        if (EXCEPT.equals(audience)) {
            return !statusUids.contains(viewerUid);
        }
        return false;
    }

    private boolean uniqueStatusUids() {
        Set<String> unique = new HashSet<>(statusUids);
        return unique.size() == statusUids.size();
    }

    private static boolean in(String value, String... allowed) {
        for (String candidate : allowed) {
            if (candidate.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static String string(Object value, String fallback) {
        return value instanceof String && !((String) value).isEmpty() ? (String) value : fallback;
    }

    private static boolean bool(Object value, boolean fallback) {
        return value instanceof Boolean ? (Boolean) value : fallback;
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(Object value) {
        if (!(value instanceof List)) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>();
        for (Object item : (List<Object>) value) {
            if (item instanceof String && !((String) item).isEmpty()) {
                result.add((String) item);
            }
        }
        return result;
    }

    public String getLastSeen() { return lastSeen; }
    public void setLastSeen(String lastSeen) { this.lastSeen = lastSeen; }

    public String getProfilePhoto() { return profilePhoto; }
    public void setProfilePhoto(String profilePhoto) { this.profilePhoto = profilePhoto; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public List<String> getStatusUids() { return Collections.unmodifiableList(statusUids); }
    public void setStatusUids(List<String> statusUids) {
        this.statusUids = statusUids == null ? new ArrayList<>() : new ArrayList<>(statusUids);
    }

    public boolean isReadReceipts() { return readReceipts; }
    public void setReadReceipts(boolean readReceipts) { this.readReceipts = readReceipts; }

    public String getAddToGroups() { return addToGroups; }
    public void setAddToGroups(String addToGroups) { this.addToGroups = addToGroups; }

    public String getFindByUsername() { return findByUsername; }
    public void setFindByUsername(String findByUsername) { this.findByUsername = findByUsername; }

    public boolean isLinkPreviews() { return linkPreviews; }
    public void setLinkPreviews(boolean linkPreviews) { this.linkPreviews = linkPreviews; }

    public boolean isNotifyPreview() { return notifyPreview; }
    public void setNotifyPreview(boolean notifyPreview) { this.notifyPreview = notifyPreview; }

    public boolean isUsernameDiscoverable() {
        return EVERYONE.equals(findByUsername);
    }
}
