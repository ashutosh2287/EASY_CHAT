package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.PrivacySettings;
import com.google.firebase.Timestamp;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure computation helpers for message info (seen/read status). No Android framework dependencies. */
public final class MessageInfoUtil {

    private MessageInfoUtil() {
    }

    /** Result for 1-to-1 seen time computation. */
    public static class SeenTimeResult {
        public final boolean hasSeen;
        public final Timestamp seenAt;
        public final String displayText;

        SeenTimeResult(boolean hasSeen, Timestamp seenAt, String displayText) {
            this.hasSeen = hasSeen;
            this.seenAt = seenAt;
            this.displayText = displayText;
        }
    }

    /** Result for group read-by computation. */
    public static class GroupReadResult {
        public final List<ReadEntry> readEntries;
        public final List<String> notReadYet;
        public final List<String> notShown;

        GroupReadResult(List<ReadEntry> readEntries, List<String> notReadYet, List<String> notShown) {
            this.readEntries = readEntries;
            this.notReadYet = notReadYet;
            this.notShown = notShown;
        }
    }

    /** Single entry in the read-by list. */
    public static class ReadEntry {
        public final String memberId;
        public final Timestamp lastRead;
        public final boolean isRead;

        public ReadEntry(String memberId, Timestamp lastRead, boolean isRead) {
            this.memberId = memberId;
            this.lastRead = lastRead;
            this.isRead = isRead;
        }
    }

    /**
     * Computes seen time for a 1-to-1 message.
     * @param model Chatroom model containing lastRead map
     * @param messageTimestamp Message timestamp
     * @param currentUserId Current user's UID
     * @param otherUserId Other participant's UID
     * @return SeenTimeResult with seen status and display text
     */
    public static SeenTimeResult computeSeenTime(ChatroomModel model,
                                                 Timestamp messageTimestamp,
                                                 String currentUserId,
                                                 String otherUserId) {
        if (model == null || model.getLastRead() == null || otherUserId == null) {
            return new SeenTimeResult(false, null, "Unknown");
        }
        Timestamp lastRead = model.getLastRead().get(otherUserId);
        if (lastRead != null && messageTimestamp != null
                && lastRead.toDate().getTime() >= messageTimestamp.toDate().getTime()) {
            return new SeenTimeResult(true, lastRead, "Seen at " + TimeFormatUtils.formatTime(lastRead));
        }
        return new SeenTimeResult(false, null, "Not read yet");
    }

    /**
     * Computes group read-by information.
     * @param group Group model containing members and lastRead map
     * @param messageTimestamp Message timestamp
     * @param currentUserId Current user's UID
     * @param privacy Current user's privacy settings
     * @return GroupReadResult with read entries, not-read-yet, and not-shown lists
     */
    public static GroupReadResult computeGroupReadInfo(GroupModel group,
                                                       Timestamp messageTimestamp,
                                                       String currentUserId,
                                                       PrivacySettings privacy) {
        if (group == null || group.getLastRead() == null || group.getMembers() == null) {
            return new GroupReadResult(new java.util.ArrayList<>(),
                    new java.util.ArrayList<>(), new java.util.ArrayList<>());
        }

        Map<String, Timestamp> lastReadMap = group.getLastRead();
        List<String> members = group.getMembers();
        boolean readReceiptsEnabled = privacy != null && privacy.isReadReceipts();

        List<ReadEntry> readEntries = new java.util.ArrayList<>();
        List<String> notReadYet = new java.util.ArrayList<>();
        List<String> notShown = new java.util.ArrayList<>();

        for (String memberId : members) {
            if (memberId.equals(currentUserId)) {
                continue;
            }
            Timestamp lastRead = lastReadMap.get(memberId);
            if (lastRead != null && messageTimestamp != null
                    && lastRead.toDate().getTime() >= messageTimestamp.toDate().getTime()) {
                readEntries.add(new ReadEntry(memberId, lastRead, true));
            } else {
                notReadYet.add(memberId);
            }
        }

        // Note: "Not shown" would require checking each member's privacy settings
        // which requires extra reads. For now, we return empty list.
        // In a full implementation, this would check each member's privacy settings.

        return new GroupReadResult(readEntries, notReadYet, notShown);
    }
}