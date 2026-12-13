package com.chatterbox.easychat.model;

import com.chatterbox.easychat.utils.ImageMessageFactory;
import com.chatterbox.easychat.utils.LinkPreviewFetcher.LinkPreview;
import com.chatterbox.easychat.utils.PollTally;
import com.chatterbox.easychat.utils.Reactions;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/** Null-safe model for documents in groups/{groupId}/messages. */
public class GroupMessageModel implements ImageMessage {

    @DocumentId
    private String messageId;
    private String senderId;
    private String senderName;
    private String text;
    private Timestamp timestamp;
    private String type;
    private String systemEvent;
    private String targetUserId;
    private String storagePath;
    private String thumbPath;
    private int imageWidth;
    private int imageHeight;
    private String caption;
    private ReplyTo replyTo;
    private Map<String, String> reactions;
    private boolean forwarded;
    private LinkPreview linkPreview;
    private long durationMs;
    private String pollQuestion;
    private List<String> pollOptions = new ArrayList<>();
    private Map<String, List<Integer>> pollVotes = new java.util.HashMap<>();
    private boolean pollMultiChoice;
    private boolean pollAnonymous;
    private Timestamp pollClosesAt;
    private String eventTitle;
    private Timestamp eventStartAt;
    private Timestamp eventEndAt;
    private String eventLocation;
    private String eventNote;
    private Map<String, String> eventRsvp = new java.util.HashMap<>();
    private Timestamp expireAt;          // server timestamp when message should expire (disappearing messages)

    public GroupMessageModel() {
    }

    public static GroupMessageModel from(DocumentSnapshot snapshot) {
        if (snapshot == null) {
            return new GroupMessageModel();
        }
        return from(snapshot.getData(), snapshot.getId());
    }

    public static GroupMessageModel from(Map<String, Object> data, String documentId) {
        GroupMessageModel model = new GroupMessageModel();
        model.setMessageId(documentId);
        if (data == null) {
            return model;
        }

        model.setSenderId(asString(data.get("senderId")));
        model.setSenderName(asString(data.get("senderName")));
        model.setText(asString(data.get("text")));
        model.setTimestamp(asTimestamp(data.get("timestamp")));
        model.setType(asString(data.get("type")));
        model.setSystemEvent(asString(data.get("systemEvent")));
        model.setTargetUserId(asString(data.get("targetUserId")));
        model.setStoragePath(asString(data.get("storagePath")));
        model.setThumbPath(asString(data.get("thumbPath")));
        model.setImageWidth(asInt(data.get("width")));
        model.setImageHeight(asInt(data.get("height")));
        model.setCaption(asString(data.get("caption")));
        model.setReplyTo(ReplyTo.from(data.get("replyTo")));
        model.setReactions(Reactions.parse(data.get("reactions")));
        model.setForwarded(data.get("forwarded") instanceof Boolean
                && (Boolean) data.get("forwarded"));
        model.setLinkPreview(LinkPreview.from(data.get("linkPreview")));
        model.setDurationMs(data.get("durationMs") instanceof Number
                ? ((Number) data.get("durationMs")).longValue() : 0);
        model.setExpireAt(asTimestamp(data.get("expireAt")));
        model.setPollQuestion(asString(data.get("question")));
        model.setPollOptions(asStringList(data.get("options")));
        model.setPollVotes(PollTally.parseVotes(data.get("votes")));
        model.setPollMultiChoice(data.get("multiChoice") instanceof Boolean
                && (Boolean) data.get("multiChoice"));
        model.setPollAnonymous(data.get("anonymous") instanceof Boolean
                && (Boolean) data.get("anonymous"));
        model.setPollClosesAt(asTimestamp(data.get("closesAt")));
        model.setEventTitle(asString(data.get("title")));
        model.setEventStartAt(asTimestamp(data.get("startAt")));
        model.setEventEndAt(asTimestamp(data.get("endAt")));
        model.setEventLocation(asString(data.get("location")));
        model.setEventNote(asString(data.get("note")));
        model.setEventRsvp(asStringMap(data.get("rsvp")));
        return model;
    }

    private static Map<String, String> asStringMap(Object value) {
        Map<String, String> result = new java.util.HashMap<>();
        if (value instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (entry.getKey() instanceof String && entry.getValue() instanceof String) {
                    result.put((String) entry.getKey(), (String) entry.getValue());
                }
            }
        }
        return result;
    }

    private static List<String> asStringList(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof List) {
            for (Object item : (List<?>) value) {
                if (item instanceof String) {
                    result.add((String) item);
                }
            }
        }
        return result;
    }

    private static int asInt(Object value) {
        return value instanceof Number ? Math.max(0, ((Number) value).intValue()) : 0;
    }

    public boolean isText() {
        return GroupModel.TYPE_TEXT.equals(type);
    }

    public boolean isSystem() {
        return GroupModel.TYPE_SYSTEM.equals(type);
    }

    @Override
    public boolean isPoll() {
        return GroupModel.TYPE_POLL.equals(type);
    }

    @Override
    public boolean isEvent() {
        return GroupModel.TYPE_EVENT.equals(type);
    }

    @Override
    public boolean isImage() {
        return ImageMessageFactory.TYPE_IMAGE.equals(type);
    }

    public boolean isEvent(String event) {
        return event != null && event.equals(systemEvent);
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    @Override
    public String getDocumentId() {
        return messageId;
    }

    @Override
    public String getDisplayText() {
        if (isPoll()) {
            return pollQuestion;
        }
        if (isEvent()) {
            return eventTitle;
        }
        return isImage() ? caption : text;
    }

    @Override
    public String getStoragePath() {
        return storagePath;
    }

    public void setStoragePath(String storagePath) {
        this.storagePath = storagePath;
    }

    @Override
    public String getThumbPath() {
        return thumbPath;
    }

    public void setThumbPath(String thumbPath) {
        this.thumbPath = thumbPath;
    }

    @Override
    public int getImageWidth() {
        return imageWidth;
    }

    public void setImageWidth(int imageWidth) {
        this.imageWidth = imageWidth;
    }

    @Override
    public int getImageHeight() {
        return imageHeight;
    }

    public void setImageHeight(int imageHeight) {
        this.imageHeight = imageHeight;
    }

    @Override
    public String getCaption() {
        return caption;
    }

    public void setCaption(String caption) {
        this.caption = caption;
    }

    @Override
    public String getLocalImageUri() {
        return null;
    }

    @Override
    public boolean isUploading() {
        return false;
    }

    @Override
    public boolean isUploadFailed() {
        return false;
    }

    @Override
    public int getUploadProgress() {
        return 0;
    }

    @Override
    public boolean isEdited() {
        return false;
    }

    public String getSenderId() {
        return senderId;
    }

    public void setSenderId(String senderId) {
        this.senderId = senderId;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Timestamp getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Timestamp timestamp) {
        this.timestamp = timestamp;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    @Override
    public ReplyTo getReplyTo() {
        return replyTo;
    }

    public void setReplyTo(ReplyTo replyTo) {
        this.replyTo = replyTo;
    }

    @Override
    public Map<String, String> getReactions() {
        return reactions;
    }

    public void setReactions(Map<String, String> reactions) {
        this.reactions = reactions;
    }

    @Override
    public boolean isForwarded() {
        return forwarded;
    }

    public void setForwarded(boolean forwarded) {
        this.forwarded = forwarded;
    }

    @Override
    public LinkPreview getLinkPreview() {
        return linkPreview;
    }

    public void setLinkPreview(LinkPreview linkPreview) {
        this.linkPreview = linkPreview;
    }

    @Override
    public boolean isVoice() {
        return "voice".equals(type);
    }

    @Override
    public String getVoiceStoragePath() {
        return storagePath;
    }

    @Override
    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }

    public Timestamp getExpireAt() {
        return expireAt;
    }

    public void setExpireAt(Timestamp expireAt) {
        this.expireAt = expireAt;
    }

    public boolean isExpired() {
        if (expireAt == null) {
            return false;
        }
        return expireAt.toDate().getTime() <= System.currentTimeMillis();
    }

    @Override
    public boolean isDeleted() {
        return "deleted".equals(type);
    }

    public String getSystemEvent() {
        return systemEvent;
    }

    public void setSystemEvent(String systemEvent) {
        this.systemEvent = systemEvent;
    }

    public String getTargetUserId() {
        return targetUserId;
    }

    public void setTargetUserId(String targetUserId) {
        this.targetUserId = targetUserId;
    }

    @Override
    public String getPollQuestion() {
        return pollQuestion;
    }

    public void setPollQuestion(String pollQuestion) {
        this.pollQuestion = pollQuestion;
    }

    @Override
    public List<String> getPollOptions() {
        return pollOptions;
    }

    public void setPollOptions(List<String> pollOptions) {
        this.pollOptions = pollOptions == null ? new ArrayList<>() : pollOptions;
    }

    @Override
    public Map<String, List<Integer>> getPollVotes() {
        return pollVotes;
    }

    public void setPollVotes(Map<String, List<Integer>> pollVotes) {
        this.pollVotes = pollVotes == null ? new java.util.HashMap<>() : pollVotes;
    }

    @Override
    public boolean isPollMultiChoice() {
        return pollMultiChoice;
    }

    public void setPollMultiChoice(boolean pollMultiChoice) {
        this.pollMultiChoice = pollMultiChoice;
    }

    @Override
    public boolean isPollAnonymous() {
        return pollAnonymous;
    }

    public void setPollAnonymous(boolean pollAnonymous) {
        this.pollAnonymous = pollAnonymous;
    }

    @Override
    public Timestamp getPollClosesAt() {
        return pollClosesAt;
    }

    public void setPollClosesAt(Timestamp pollClosesAt) {
        this.pollClosesAt = pollClosesAt;
    }

    @Override
    public String getEventTitle() {
        return eventTitle;
    }

    public void setEventTitle(String eventTitle) {
        this.eventTitle = eventTitle;
    }

    @Override
    public Timestamp getEventStartAt() {
        return eventStartAt;
    }

    public void setEventStartAt(Timestamp eventStartAt) {
        this.eventStartAt = eventStartAt;
    }

    @Override
    public Timestamp getEventEndAt() {
        return eventEndAt;
    }

    public void setEventEndAt(Timestamp eventEndAt) {
        this.eventEndAt = eventEndAt;
    }

    @Override
    public String getEventLocation() {
        return eventLocation;
    }

    public void setEventLocation(String eventLocation) {
        this.eventLocation = eventLocation;
    }

    @Override
    public String getEventNote() {
        return eventNote;
    }

    public void setEventNote(String eventNote) {
        this.eventNote = eventNote;
    }

    @Override
    public Map<String, String> getEventRsvp() {
        return eventRsvp;
    }

    public void setEventRsvp(Map<String, String> eventRsvp) {
        this.eventRsvp = eventRsvp == null ? new java.util.HashMap<>() : eventRsvp;
    }

    private static String asString(Object value) {
        return value instanceof String ? (String) value : null;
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
