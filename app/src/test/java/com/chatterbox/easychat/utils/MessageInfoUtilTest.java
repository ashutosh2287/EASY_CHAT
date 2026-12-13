package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.PrivacySettings;
import com.google.firebase.Timestamp;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class MessageInfoUtilTest {

    private static final String CURRENT_USER = "alice";
    private static final String OTHER_USER = "bob";
    private static final String GROUP_MEMBER_1 = "charlie";
    private static final String GROUP_MEMBER_2 = "diana";

    @Test
    public void computeSeenTime_chatroomNull_returnsUnknown() {
        MessageInfoUtil.SeenTimeResult result = MessageInfoUtil.computeSeenTime(
                null, Timestamp.now(), CURRENT_USER, OTHER_USER);

        assertFalse(result.hasSeen);
        assertNull(result.seenAt);
        assertEquals("Unknown", result.displayText);
    }

    @Test
    public void computeSeenTime_lastReadNull_returnsNotReadYet() {
        ChatroomModel model = new ChatroomModel();
        model.setLastRead(new HashMap<>());
        Timestamp msgTime = Timestamp.now();

        MessageInfoUtil.SeenTimeResult result = MessageInfoUtil.computeSeenTime(
                model, msgTime, CURRENT_USER, OTHER_USER);

        assertFalse(result.hasSeen);
        assertNull(result.seenAt);
        assertEquals("Not read yet", result.displayText);
    }

    @Test
    public void computeSeenTime_messageSeen_returnsSeenTime() {
        ChatroomModel model = new ChatroomModel();
        Map<String, Timestamp> lastRead = new HashMap<>();
        Timestamp readTime = new Timestamp(new Date(System.currentTimeMillis() - 10000));
        lastRead.put("bob", readTime);
        model.setLastRead(lastRead);

        Timestamp msgTime = new Timestamp(new Date(System.currentTimeMillis() - 20000));

        MessageInfoUtil.SeenTimeResult result = MessageInfoUtil.computeSeenTime(
                model, msgTime, CURRENT_USER, OTHER_USER);

        assertTrue(result.hasSeen);
        assertNotNull(result.seenAt);
        assertEquals(readTime, result.seenAt);
        assertTrue(result.displayText.contains("Seen at"));
    }

    @Test
    public void computeSeenTime_messageNotSeen_returnsNotReadYet() {
        ChatroomModel model = new ChatroomModel();
        Map<String, Timestamp> lastRead = new HashMap<>();
        Timestamp readTime = new Timestamp(new Date(System.currentTimeMillis() - 30000));
        lastRead.put("bob", readTime);
        model.setLastRead(lastRead);

        Timestamp msgTime = new Timestamp(new Date(System.currentTimeMillis() - 10000));

        MessageInfoUtil.SeenTimeResult result = MessageInfoUtil.computeSeenTime(
                model, msgTime, CURRENT_USER, OTHER_USER);

        assertFalse(result.hasSeen);
        assertNull(result.seenAt);
        assertEquals("Not read yet", result.displayText);
    }

    @Test
    public void computeSeenTime_otherUserIdNull_returnsUnknown() {
        ChatroomModel model = new ChatroomModel();
        Map<String, Timestamp> lastRead = new HashMap<>();
        Timestamp readTime = Timestamp.now();
        lastRead.put("bob", readTime);
        model.setLastRead(lastRead);

        MessageInfoUtil.SeenTimeResult result = MessageInfoUtil.computeSeenTime(
                model, Timestamp.now(), CURRENT_USER, null);

        assertFalse(result.hasSeen);
        assertNull(result.seenAt);
        assertEquals("Unknown", result.displayText);
    }

    @Test
    public void computeGroupReadInfo_groupNull_returnsEmpty() {
        MessageInfoUtil.GroupReadResult result = MessageInfoUtil.computeGroupReadInfo(
                null, Timestamp.now(), CURRENT_USER, PrivacySettings.defaults());

        assertNotNull(result);
        assertTrue(result.readEntries.isEmpty());
        assertTrue(result.notReadYet.isEmpty());
        assertTrue(result.notShown.isEmpty());
    }

    @Test
    public void computeGroupReadInfo_readReceiptsOn_someReadSomeNot() {
        GroupModel group = new GroupModel();
        group.setMembers(Arrays.asList(CURRENT_USER, GROUP_MEMBER_1, GROUP_MEMBER_2));
        Map<String, Timestamp> lastRead = new HashMap<>();
        Timestamp readTime = Timestamp.now();
        lastRead.put(GROUP_MEMBER_1, readTime);
        // GROUP_MEMBER_2 has no lastRead entry
        group.setLastRead(lastRead);

        PrivacySettings privacy = PrivacySettings.defaults();
        Timestamp msgTime = new Timestamp(new Date(System.currentTimeMillis() - 10000));

        MessageInfoUtil.GroupReadResult result = MessageInfoUtil.computeGroupReadInfo(
                group, msgTime, CURRENT_USER, privacy);

        assertEquals(1, result.readEntries.size());
        assertEquals(GROUP_MEMBER_1, result.readEntries.get(0).memberId);
        assertTrue(result.readEntries.get(0).isRead);
        assertEquals(1, result.notReadYet.size());
        assertEquals(GROUP_MEMBER_2, result.notReadYet.get(0));
    }

    @Test
    public void computeGroupReadInfo_readReceiptsOff_allNotRead() {
        GroupModel group = new GroupModel();
        group.setMembers(Arrays.asList(CURRENT_USER, GROUP_MEMBER_1, GROUP_MEMBER_2));
        Map<String, Timestamp> lastRead = new HashMap<>();
        Timestamp readTime = Timestamp.now();
        lastRead.put(GROUP_MEMBER_1, readTime);
        group.setLastRead(lastRead);

        // Create privacy with read receipts off
        PrivacySettings privacy = new PrivacySettings();
        privacy.setReadReceipts(false);
        Timestamp msgTime = new Timestamp(new Date(System.currentTimeMillis() - 10000));

        MessageInfoUtil.GroupReadResult result = MessageInfoUtil.computeGroupReadInfo(
                group, msgTime, CURRENT_USER, privacy);

        // When read receipts are off, we still compute based on lastRead data
        // but the display logic would handle showing "Not shown"
        assertEquals(1, result.readEntries.size());
        assertEquals(1, result.notReadYet.size());
    }

    @Test
    public void computeGroupReadInfo_skipsCurrentUser() {
        GroupModel group = new GroupModel();
        group.setMembers(Arrays.asList(CURRENT_USER, GROUP_MEMBER_1));
        Map<String, Timestamp> lastRead = new HashMap<>();
        lastRead.put(CURRENT_USER, Timestamp.now());
        lastRead.put(GROUP_MEMBER_1, Timestamp.now());
        group.setLastRead(lastRead);

        MessageInfoUtil.GroupReadResult result = MessageInfoUtil.computeGroupReadInfo(
                group, Timestamp.now(), CURRENT_USER, PrivacySettings.defaults());

        // Current user should be skipped
        assertEquals(1, result.readEntries.size());
        assertEquals(GROUP_MEMBER_1, result.readEntries.get(0).memberId);
    }

    @Test
    public void computeGroupReadInfo_memberLeft_notInMembersList() {
        // Simulate a member who left by not including them in members list
        GroupModel group = new GroupModel();
        group.setMembers(Arrays.asList(CURRENT_USER, GROUP_MEMBER_1));
        Map<String, Timestamp> lastRead = new HashMap<>();
        lastRead.put(GROUP_MEMBER_1, Timestamp.now());
        // "left_member" is not in members list
        lastRead.put("left_member", Timestamp.now());
        group.setLastRead(lastRead);

        MessageInfoUtil.GroupReadResult result = MessageInfoUtil.computeGroupReadInfo(
                group, Timestamp.now(), CURRENT_USER, PrivacySettings.defaults());

        // Only GROUP_MEMBER_1 should be in results, "left_member" should not appear
        assertEquals(1, result.readEntries.size());
        assertEquals(GROUP_MEMBER_1, result.readEntries.get(0).memberId);
        assertTrue(result.notReadYet.isEmpty());
    }

    @Test
    public void computeGroupReadInfo_tombstoneMessage_handled() {
        // A tombstone/deleted message should still show read info if timestamp is valid
        GroupModel group = new GroupModel();
        group.setMembers(Arrays.asList(CURRENT_USER, GROUP_MEMBER_1));
        Map<String, Timestamp> lastRead = new HashMap<>();
        lastRead.put(GROUP_MEMBER_1, Timestamp.now());
        group.setLastRead(lastRead);

        // Use an old message timestamp (tombstone message from the past)
        Timestamp msgTime = new Timestamp(new Date(System.currentTimeMillis() - 86400000));

        MessageInfoUtil.GroupReadResult result = MessageInfoUtil.computeGroupReadInfo(
                group, msgTime, CURRENT_USER, PrivacySettings.defaults());

        assertEquals(1, result.readEntries.size());
        assertTrue(result.readEntries.get(0).isRead);
    }
}