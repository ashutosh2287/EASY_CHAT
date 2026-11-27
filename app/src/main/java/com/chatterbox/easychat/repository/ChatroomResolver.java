package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.ChatroomIdGenerator;
import com.chatterbox.easychat.model.ChatroomModel;
import com.google.firebase.Timestamp;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure, Firebase-free decision logic shared by chat opening and the Chats list.
 *
 * A chatroom's document id is authoritative for navigation. The canonical
 * {@code uidA_uidB} id is checked first, but an older room with the same two
 * participants may hold the real history; in that case the room with a message
 * (and, if both have one, the newest timestamp) wins.
 */
public final class ChatroomResolver {

    public static final class Room {
        private final String id;
        private final List<String> userIds;
        private final String lastMessage;
        private final Timestamp lastMessageTimestamp;

        public Room(String id, List<String> userIds, String lastMessage,
                    Timestamp lastMessageTimestamp) {
            this.id = id;
            this.userIds = userIds == null ? null : new ArrayList<>(userIds);
            this.lastMessage = lastMessage;
            this.lastMessageTimestamp = lastMessageTimestamp;
        }

        public static Room from(ChatroomModel model) {
            if (model == null) {
                return null;
            }
            return new Room(model.getChatroomId(), model.getUserIds(),
                    model.getLastMessage(), model.getLastMessageTimestamp());
        }

        public String getId() {
            return id;
        }

        public List<String> getUserIds() {
            return userIds;
        }

        public String getLastMessage() {
            return lastMessage;
        }

        public Timestamp getLastMessageTimestamp() {
            return lastMessageTimestamp;
        }
    }

    public static final class Resolution {
        private final String resolvedId;
        private final boolean shouldCreateCanonical;

        private Resolution(String resolvedId, boolean shouldCreateCanonical) {
            this.resolvedId = resolvedId;
            this.shouldCreateCanonical = shouldCreateCanonical;
        }

        public String getResolvedId() {
            return resolvedId;
        }

        public boolean shouldCreateCanonical() {
            return shouldCreateCanonical;
        }
    }

    private ChatroomResolver() {
    }

    /**
     * Chooses the room a 1-to-1 chat must use. Returns {@code shouldCreateCanonical}
     * only when neither the canonical document nor a valid legacy document exists.
     */
    public static Resolution resolve(String canonicalId, List<String> participants,
                                     Room canonical, Collection<Room> legacyRooms) {
        List<Room> candidates = new ArrayList<>();
        if (hasSameParticipants(canonical, participants)) {
            candidates.add(canonical);
        }
        if (legacyRooms != null) {
            for (Room room : legacyRooms) {
                if (hasSameParticipants(room, participants) && !sameId(room.id, canonicalId)) {
                    candidates.add(room);
                }
            }
        }

        Room preferred = preferred(candidates, canonicalId);
        if (preferred == null) {
            return new Resolution(canonicalId, true);
        }
        return new Resolution(preferred.id, false);
    }

    /**
     * De-duplicates the Chats list by participant pair and hides rooms that have
     * never carried a message. The original models are returned unchanged.
     */
    public static List<ChatroomModel> forChatList(Collection<ChatroomModel> rooms) {
        Map<String, ChatroomModel> bestByParticipants = new LinkedHashMap<>();
        if (rooms == null) {
            return new ArrayList<>();
        }
        for (ChatroomModel model : rooms) {
            Room room = Room.from(model);
            if (room == null || room.id == null || !hasMessage(room)) {
                continue;
            }
            String key = participantKey(room);
            ChatroomModel existing = bestByParticipants.get(key);
            if (existing == null || better(room, Room.from(existing), null)) {
                bestByParticipants.put(key, model);
            }
        }
        return new ArrayList<>(bestByParticipants.values());
    }

    /** Returns the preferred ids in their original encounter order. */
    public static Set<String> preferredIds(Collection<Room> rooms) {
        Map<String, Room> bestByParticipants = new LinkedHashMap<>();
        if (rooms != null) {
            for (Room room : rooms) {
                if (room == null || room.id == null || !hasMessage(room)) {
                    continue;
                }
                String key = participantKey(room);
                Room existing = bestByParticipants.get(key);
                if (existing == null || better(room, existing, null)) {
                    bestByParticipants.put(key, room);
                }
            }
        }
        Set<String> ids = new LinkedHashSet<>();
        for (Room room : bestByParticipants.values()) {
            ids.add(room.id);
        }
        return ids;
    }

    public static boolean hasMessage(Room room) {
        return room != null && room.lastMessage != null && !room.lastMessage.trim().isEmpty();
    }

    private static Room preferred(Collection<Room> candidates, String canonicalId) {
        Room best = null;
        for (Room candidate : candidates) {
            if (best == null || better(candidate, best, canonicalId)) {
                best = candidate;
            }
        }
        return best;
    }

    private static boolean better(Room candidate, Room current, String canonicalId) {
        boolean candidateHasMessage = hasMessage(candidate);
        boolean currentHasMessage = hasMessage(current);
        if (candidateHasMessage != currentHasMessage) {
            return candidateHasMessage;
        }

        long candidateTime = millis(candidate.lastMessageTimestamp);
        long currentTime = millis(current.lastMessageTimestamp);
        if (candidateTime != currentTime) {
            return candidateTime > currentTime;
        }

        if (canonicalId != null) {
            boolean candidateIsCanonical = sameId(candidate.id, canonicalId);
            boolean currentIsCanonical = sameId(current.id, canonicalId);
            if (candidateIsCanonical != currentIsCanonical) {
                return candidateIsCanonical;
            }
        }
        return compareIds(candidate.id, current.id) < 0;
    }

    private static boolean hasSameParticipants(Room room, List<String> participants) {
        if (room == null || room.userIds == null || room.userIds.size() != 2
                || participants == null || participants.size() != 2) {
            return false;
        }
        List<String> expected = sorted(participants);
        List<String> actual = sorted(room.userIds);
        if (!expected.equals(actual)) {
            return false;
        }
        // Keep the documented {a_b}/{b_a} scheme; unknown legacy ids are reported
        // by the admin script instead of being silently rewritten by the client.
        return ChatroomIdGenerator.isValidIdForParticipants(
                room.id, expected.get(0), expected.get(1));
    }

    private static String participantKey(Room room) {
        if (room.userIds == null || room.userIds.size() != 2) {
            return "id:" + room.id;
        }
        List<String> sorted = sorted(room.userIds);
        return sorted.get(0) + "\u0000" + sorted.get(1);
    }

    private static List<String> sorted(List<String> ids) {
        List<String> copy = new ArrayList<>(ids);
        Collections.sort(copy);
        return copy;
    }

    private static long millis(Timestamp timestamp) {
        return timestamp == null ? Long.MIN_VALUE : timestamp.toDate().getTime();
    }

    private static boolean sameId(String left, String right) {
        return left != null && left.equals(right);
    }

    private static int compareIds(String left, String right) {
        if (left == null) {
            return right == null ? 0 : -1;
        }
        return right == null ? 1 : left.compareTo(right);
    }
}
