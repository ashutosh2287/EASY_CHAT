package com.chatterbox.easychat.adapter;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.DisplayMessage;
import com.chatterbox.easychat.model.ImageMessage;
import com.chatterbox.easychat.model.PendingImageMessage;
import com.chatterbox.easychat.model.ReplyTo;
import com.chatterbox.easychat.utils.ChatImageUrlResolver;
import com.chatterbox.easychat.utils.EventFormatting;
import com.chatterbox.easychat.utils.GroupSystemMessageText;
import com.chatterbox.easychat.utils.LinkPreviewFetcher.LinkPreview;
import com.chatterbox.easychat.utils.MotionTokens;
import com.chatterbox.easychat.utils.PollTally;
import com.chatterbox.easychat.utils.Reactions;
import com.chatterbox.easychat.utils.TimeFormatUtils;
import com.chatterbox.easychat.utils.VoicePlaybackController;
import com.google.firebase.Timestamp;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;

/**
 * Chat list with a date-chip row before the first message of each calendar day.
 * Handles both 1-to-1 messages and group text/system messages. Items stay in
 * newest-first order to match cursor pagination.
 * <p>
 * Uses {@link ListAdapter} with a {@link DiffUtil.ItemCallback} so pagination
 * insertions/removals animate and a single row (reaction, text, upload progress)
 * rebinds via payloads instead of refreshing the whole list.
 */
public class ChatRecyclerAdapter extends ListAdapter<DisplayItem, ChatRecyclerAdapter.MessageViewHolder> {

    private static final int VIEW_TYPE_MESSAGE = 0;
    private static final int VIEW_TYPE_DATE = 1;
    private static final int VIEW_TYPE_SYSTEM = 2;
    private static final int VIEW_TYPE_IMAGE = 3;
    private static final int VIEW_TYPE_POLL = 4;
    private static final int VIEW_TYPE_EVENT = 5;

    /** Long-press callback for message actions (copy/edit/delete/report). */
    public interface OnMessageActionListener {
        void onMessageAction(DisplayMessage message, int position);
    }

    public interface OnImageActionListener {
        void onImageClick(ImageMessage message);

        void onCancelUpload(PendingImageMessage message);

        void onRetryUpload(PendingImageMessage message);
    }

    /** Poll option and voter-list taps; the Activity owns the write and the sheet. */
    public interface OnPollActionListener {
        void onPollOptionClick(DisplayMessage message, int optionIndex);

        void onPollVotersClick(DisplayMessage message);
    }

    /** RSVP and calendar taps; the Activity owns the write and the insert Intent. */
    public interface OnEventActionListener {
        void onRsvpClick(DisplayMessage message, String status);

        void onAddToCalendarClick(DisplayMessage message);
    }

    /** Tap on a quoted message to jump back to the original bubble. */
    public interface OnReplyClickListener {
        void onReplyClick(String messageId);
    }

    /** Payload keys returned by {@link #getChangePayload} for targeted rebinds. */
    private enum Change {
        REACTION, TEXT, PROGRESS, ALL
    }

    private final Context context;
    private final String currentUserId;
    private final boolean showSenderNames;
    private final List<DisplayMessage> messages = new ArrayList<>();
    private final List<PendingImageMessage> pendingImages = new ArrayList<>();
    private final Map<String, String> memberNames = new HashMap<>();
    private final GroupSystemMessageText.Strings systemStrings;
    private final RoundedCorners imageCorners;
    private OnMessageActionListener actionListener;
    private OnImageActionListener imageActionListener;
    private OnReplyClickListener replyClickListener;
    private OnPollActionListener pollActionListener;
    private OnEventActionListener eventActionListener;
    private VoicePlaybackController voiceController;
    private final Map<String, VoiceViews> voiceViews = new HashMap<>();
    private Timestamp otherLastRead;

    private static final class VoiceViews {
        final ImageButton play;
        final SeekBar seek;
        final TextView time;
        final TextView speed;
        final int fallbackMs;

        VoiceViews(ImageButton play, SeekBar seek, TextView time, TextView speed, long fallbackMs) {
            this.play = play;
            this.seek = seek;
            this.time = time;
            this.speed = speed;
            this.fallbackMs = (int) Math.max(1, fallbackMs);
        }
    }

    public void setVoicePlaybackController(VoicePlaybackController controller) {
        this.voiceController = controller;
    }

    /** Mirrors the shared player's position into whichever bubble owns the clip. */
    public void updateVoiceState(String messageId, boolean playing, int positionMs,
                                 int durationMs) {
        VoiceViews views = voiceViews.get(messageId);
        if (views == null) {
            return;
        }
        int max = Math.max(views.fallbackMs, durationMs);
        views.seek.setMax(max);
        views.seek.setProgress(Math.min(max, Math.max(0, positionMs)));
        views.time.setText(TimeFormatUtils.formatDuration(positionMs > 0 ? positionMs
                : views.fallbackMs));
        views.play.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        views.speed.setText(speedLabel(voiceController == null ? 1f : voiceController.getSpeed()));
    }

    private void refreshSpeedLabels() {
        String label = speedLabel(voiceController == null ? 1f : voiceController.getSpeed());
        for (VoiceViews views : voiceViews.values()) {
            views.speed.setText(label);
        }
    }

    private static String speedLabel(float speed) {
        return speed == 1.5f ? "1.5x" : speed == 2f ? "2x" : "1x";
    }

    public ChatRecyclerAdapter(Context context, String currentUserId) {
        this(context, currentUserId, false);
    }

    public ChatRecyclerAdapter(Context context, String currentUserId, boolean showSenderNames) {
        super(new DisplayItemDiffCallback());
        this.context = context;
        this.currentUserId = currentUserId;
        this.showSenderNames = showSenderNames;
        int radius = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12,
                context.getResources().getDisplayMetrics()));
        this.imageCorners = new RoundedCorners(radius);
        this.systemStrings = new GroupSystemMessageText.Strings(
                context.getString(R.string.group_event_created),
                context.getString(R.string.group_event_added),
                context.getString(R.string.group_event_removed),
                context.getString(R.string.group_event_left),
                context.getString(R.string.group_you),
                context.getString(R.string.group_you_object),
                context.getString(R.string.group_unknown_member));
        setHasStableIds(true);
    }

    /** Share one pool across all bubble view types so recycled views are reused. */
    public void setupRecycledViewPool(RecyclerView.RecycledViewPool pool) {
        pool.setMaxRecycledViews(VIEW_TYPE_MESSAGE, 8);
        pool.setMaxRecycledViews(VIEW_TYPE_IMAGE, 4);
        pool.setMaxRecycledViews(VIEW_TYPE_DATE, 2);
        pool.setMaxRecycledViews(VIEW_TYPE_SYSTEM, 2);
        pool.setMaxRecycledViews(VIEW_TYPE_POLL, 2);
        pool.setMaxRecycledViews(VIEW_TYPE_EVENT, 2);
    }

    public void setOnMessageActionListener(OnMessageActionListener listener) {
        this.actionListener = listener;
    }

    public void setOnImageActionListener(OnImageActionListener listener) {
        this.imageActionListener = listener;
    }

    public void setOnReplyClickListener(OnReplyClickListener listener) {
        this.replyClickListener = listener;
    }

    public void setOnPollActionListener(OnPollActionListener listener) {
        this.pollActionListener = listener;
    }

    public void setOnEventActionListener(OnEventActionListener listener) {
        this.eventActionListener = listener;
    }

    /** Uploads are newest-first and live above Firestore messages until confirmed. */
    public void addOrUpdatePendingImage(PendingImageMessage pending) {
        if (pending == null || pending.getDocumentId() == null) {
            return;
        }
        pendingImages.removeIf(item -> item.getDocumentId().equals(pending.getDocumentId()));
        pendingImages.add(0, pending);
        rebuildAndSubmit();
    }

    public void updatePendingProgress(String messageId, int progress) {
        for (PendingImageMessage pending : pendingImages) {
            if (pending.getDocumentId().equals(messageId)) {
                pending.setProgress(progress);
                int position = adapterPositionForDocumentId(messageId);
                if (position != RecyclerView.NO_POSITION) {
                    notifyItemChanged(position, Change.PROGRESS);
                }
                return;
            }
        }
    }

    public void removePendingImage(String messageId) {
        if (messageId == null) {
            return;
        }
        if (pendingImages.removeIf(item -> messageId.equals(item.getDocumentId()))) {
            rebuildAndSubmit();
        }
    }

    /** Names used to resolve system-event targets that are not the current user. */
    public void setMemberNames(Map<String, String> names) {
        memberNames.clear();
        if (names != null) {
            memberNames.putAll(names);
        }
        rebuildAndSubmit();
    }

    /** Updates the other participant's read receipt; refreshes the newest bubble. */
    public void setOtherLastRead(Timestamp timestamp) {
        if (otherLastRead == timestamp || (otherLastRead != null && otherLastRead.equals(timestamp))) {
            return;
        }
        otherLastRead = timestamp;
        int position = adapterPositionForMessage(0);
        if (position != RecyclerView.NO_POSITION) {
            notifyItemChanged(position);
        }
    }

    public void setMessages(List<? extends DisplayMessage> newMessages) {
        messages.clear();
        if (newMessages != null) {
            messages.addAll(newMessages);
        }
        rebuildAndSubmit();
    }

    public void addMessages(List<? extends DisplayMessage> newMessages) {
        if (newMessages == null || newMessages.isEmpty()) {
            return;
        }
        messages.addAll(newMessages);
        rebuildAndSubmit();
    }

    /** Rebuilds all headers from the full message list so pagination never leaves duplicates. */
    private void rebuildAndSubmit() {
        List<DisplayItem> items = buildDisplayItems();
        submitList(items);
    }

    private List<DisplayItem> buildDisplayItems() {
        List<DisplayItem> items = new ArrayList<>();
        for (PendingImageMessage pending : pendingImages) {
            items.add(DisplayItem.message(pending, -1));
        }
        TimeZone zone = TimeZone.getDefault();
        Locale locale = Locale.getDefault();
        Date now = new Date();

        boolean hasDay = false;
        long previousDay = Long.MIN_VALUE;
        for (int messageIndex = 0; messageIndex < messages.size(); messageIndex++) {
            DisplayMessage model = messages.get(messageIndex);
            Timestamp timestamp = model.getTimestamp();
            Date date = timestamp == null ? null : timestamp.toDate();
            long day = date == null
                    ? Long.MIN_VALUE
                    : TimeFormatUtils.calendarDayKey(date, zone, locale);

            if (day != Long.MIN_VALUE && (!hasDay || day != previousDay)) {
                items.add(DisplayItem.header(
                        TimeFormatUtils.formatChatDay(date, now, zone, locale)));
                hasDay = true;
                previousDay = day;
            }
            items.add(model.isSystem()
                    ? DisplayItem.system(model, messageIndex)
                    : DisplayItem.message(model, messageIndex));
        }
        return items;
    }

    private int adapterPositionForMessage(int messageIndex) {
        List<DisplayItem> items = getCurrentList();
        if (items == null) {
            return RecyclerView.NO_POSITION;
        }
        for (int i = 0; i < items.size(); i++) {
            DisplayItem item = items.get(i);
            if (!item.isHeader && item.messageIndex == messageIndex) {
                return i;
            }
        }
        return RecyclerView.NO_POSITION;
    }

    /**
     * Maps a message id to its true adapter row, including date-header rows.
     * Used by in-chat search so selecting a result lands on the actual bubble.
     */
    public int adapterPositionForDocumentId(String documentId) {
        if (documentId == null) {
            return RecyclerView.NO_POSITION;
        }
        List<DisplayItem> items = getCurrentList();
        if (items == null) {
            return RecyclerView.NO_POSITION;
        }
        for (int i = 0; i < items.size(); i++) {
            DisplayItem item = items.get(i);
            if (!item.isHeader && item.message instanceof PendingImageMessage
                    && documentId.equals(item.message.getDocumentId())) {
                return i;
            }
        }
        List<DisplayMessage> current = messages;
        for (int i = 0; i < current.size(); i++) {
            if (documentId.equals(current.get(i).getDocumentId())) {
                return adapterPositionForMessage(i);
            }
        }
        return RecyclerView.NO_POSITION;
    }

    /** Message at an adapter row, or null for date headers and system events. */
    public DisplayMessage messageAt(int position) {
        List<DisplayItem> items = getCurrentList();
        if (items == null || position < 0 || position >= items.size()) {
            return null;
        }
        DisplayItem item = items.get(position);
        return item.isHeader || item.message.isSystem() ? null : item.message;
    }

    @Override
    public int getItemViewType(int position) {
        DisplayItem item = getItem(position);
        if (item.isHeader) {
            return VIEW_TYPE_DATE;
        }
        if (item.message.isSystem()) {
            return VIEW_TYPE_SYSTEM;
        }
        if (item.message.isPoll()) {
            return VIEW_TYPE_POLL;
        }
        if (item.message.isEvent()) {
            return VIEW_TYPE_EVENT;
        }
        return item.message instanceof ImageMessage ? VIEW_TYPE_IMAGE : VIEW_TYPE_MESSAGE;
    }

    @NonNull
    @Override
    public MessageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // parent.getContext() is the themed Activity context; ?attr/... must resolve there.
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_DATE) {
            return new DateViewHolder(inflater.inflate(R.layout.chat_date_separator, parent, false));
        }
        if (viewType == VIEW_TYPE_SYSTEM) {
            return new SystemViewHolder(inflater.inflate(R.layout.chat_system_message_row, parent, false));
        }
        if (viewType == VIEW_TYPE_IMAGE) {
            return new ImageMessageViewHolder(inflater.inflate(R.layout.chat_image_message_row, parent, false));
        }
        if (viewType == VIEW_TYPE_POLL) {
            return new PollViewHolder(inflater.inflate(R.layout.chat_poll_message_row, parent, false));
        }
        if (viewType == VIEW_TYPE_EVENT) {
            return new EventViewHolder(inflater.inflate(R.layout.chat_event_message_row, parent, false));
        }
        return new ChatModelViewHolder(inflater.inflate(R.layout.chat_message_recycler_row, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull MessageViewHolder holder, int position) {
        onBindViewHolder(holder, position, List.of());
    }

    @Override
    public void onBindViewHolder(@NonNull MessageViewHolder holder, int position,
                                 @NonNull List<Object> payloads) {
        DisplayItem item = getItem(position);
        boolean bindReaction = containsPayload(payloads, Change.REACTION) || payloads.isEmpty();
        boolean bindText = containsPayload(payloads, Change.TEXT) || payloads.isEmpty();
        boolean bindProgress = containsPayload(payloads, Change.PROGRESS) || payloads.isEmpty();

        if (holder instanceof DateViewHolder) {
            ((DateViewHolder) holder).dateText.setText(item.label);
        } else if (holder instanceof SystemViewHolder) {
            ((SystemViewHolder) holder).systemText.setText(
                    GroupSystemMessageText.build(item.message, currentUserId, memberNames, systemStrings));
        } else if (holder instanceof ImageMessageViewHolder) {
            bindImage((ImageMessageViewHolder) holder, (ImageMessage) item.message, bindText);
        } else if (holder instanceof PollViewHolder) {
            bindPoll((PollViewHolder) holder, item.message);
        } else if (holder instanceof EventViewHolder) {
            bindEvent((EventViewHolder) holder, item.message);
        } else {
            bindMessage((ChatModelViewHolder) holder, item.message, item.messageIndex,
                    bindReaction, bindText);
        }

        if (holder instanceof ImageMessageViewHolder && item.message instanceof PendingImageMessage) {
            bindPendingImageState((ImageMessageViewHolder) holder, (PendingImageMessage) item.message,
                    bindProgress);
        }

        holder.itemView.setOnLongClickListener(v -> {
            notifyMessageAction(holder, item.message);
            return true;
        });
    }

    @Override
    public long getItemId(int position) {
        DisplayItem item = getItem(position);
        String id = item.stableId();
        return id == null ? position : id.hashCode();
    }

    private void bindReplyCard(LinearLayout card, TextView sender, TextView preview,
                               DisplayMessage model) {
        ReplyTo reply = model == null ? null : model.getReplyTo();
        if (card == null || reply == null) {
            if (card != null) {
                card.setVisibility(View.GONE);
            }
            return;
        }
        card.setVisibility(View.VISIBLE);
        sender.setText(reply.getSenderName());
        preview.setText(reply.getPreview());
        card.setOnClickListener(v -> {
            if (replyClickListener != null) {
                replyClickListener.onReplyClick(reply.getMessageId());
            }
        });
    }

    private void bindLinkCard(LinearLayout card, TextView site, TextView title,
                              DisplayMessage model) {
        LinkPreview preview = model == null || model.isDeleted() ? null : model.getLinkPreview();
        if (card == null || preview == null) {
            if (card != null) {
                card.setVisibility(View.GONE);
            }
            return;
        }
        card.setVisibility(View.VISIBLE);
        site.setText(preview.getSiteName());
        title.setText(preview.getTitle());
        card.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(preview.getUrl()));
            try {
                context.startActivity(intent);
            } catch (ActivityNotFoundException ignored) {
                // No browser installed: leave the preview visible.
            }
        });
    }

    private void bindVoiceCard(LinearLayout card, ImageButton play, SeekBar seek, TextView time,
                               TextView speed, DisplayMessage model) {
        String path = model != null && !model.isDeleted() && model.isVoice()
                ? model.getVoiceStoragePath() : null;
        String messageId = path == null ? null : model.getDocumentId();
        if (messageId == null) {
            card.setVisibility(View.GONE);
            return;
        }
        card.setVisibility(View.VISIBLE);
        long duration = model.getDurationMs();
        VoiceViews views = new VoiceViews(play, seek, time, speed, duration);
        voiceViews.put(messageId, views);
        updateVoiceState(messageId, voiceController != null && voiceController.isPlaying(messageId),
                voiceController == null || !voiceController.isActive(messageId)
                        ? 0 : voiceController.positionMs(),
                voiceController == null || !voiceController.isActive(messageId)
                        ? 0 : voiceController.durationMs());
        play.setOnClickListener(v -> {
            if (voiceController != null) {
                voiceController.toggle(messageId, path);
            }
        });
        speed.setOnClickListener(v -> {
            if (voiceController != null) {
                voiceController.cycleSpeed();
                refreshSpeedLabels();
            }
        });
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                if (voiceController != null) {
                    voiceController.seekTo(bar.getProgress());
                }
            }
        });
    }

    private void bindMessage(ChatModelViewHolder holder, DisplayMessage model, int messageIndex,
                             boolean bindReaction, boolean bindText) {
        String senderId = model.getSenderId();
        boolean deleted = model.isDeleted();
        String message = deleted ? context.getString(R.string.message_deleted)
                : model.getDisplayText() == null ? "" : model.getDisplayText();
        boolean sentByMe = currentUserId != null && currentUserId.equals(senderId);
        String time = TimeFormatUtils.formatTime(model.getTimestamp());
        String reactionSummary = deleted ? "" : Reactions.summary(model.getReactions());
        int maxWidth = bubbleMaxWidthPx();

        holder.leftChatLayout.setBackgroundResource(deleted
                ? R.drawable.bubble_deleted : R.drawable.bubble_receiver);
        holder.rightChatLayout.setBackgroundResource(deleted
                ? R.drawable.bubble_deleted : R.drawable.bubble_sender);
        holder.leftChatTextview.setMaxWidth(maxWidth);
        holder.rightChatTextview.setMaxWidth(maxWidth);
        bindReplyCard(holder.leftReplyCard, holder.leftReplySender, holder.leftReplyPreview,
                sentByMe || deleted ? null : model);
        bindReplyCard(holder.rightReplyCard, holder.rightReplySender, holder.rightReplyPreview,
                sentByMe || deleted ? null : model);
        bindLinkCard(holder.leftLinkCard, holder.leftLinkSite, holder.leftLinkTitle,
                sentByMe || deleted ? null : model);
        bindLinkCard(holder.rightLinkCard, holder.rightLinkSite, holder.rightLinkTitle,
                sentByMe || deleted ? null : model);
        voiceViews.remove(model.getDocumentId());
        bindVoiceCard(holder.leftVoiceCard, holder.leftVoicePlay, holder.leftVoiceSeek,
                holder.leftVoiceTime, holder.leftVoiceSpeed, sentByMe || deleted ? null : model);
        bindVoiceCard(holder.rightVoiceCard, holder.rightVoicePlay, holder.rightVoiceSeek,
                holder.rightVoiceTime, holder.rightVoiceSpeed, sentByMe ? model : null);
        boolean voice = !deleted && model.isVoice();
        holder.leftChatTextview.setVisibility(voice ? View.GONE : View.VISIBLE);
        holder.rightChatTextview.setVisibility(voice ? View.GONE : View.VISIBLE);
        holder.leftChatForwarded.setVisibility(!sentByMe && !deleted && model.isForwarded()
                ? View.VISIBLE : View.GONE);
        holder.rightChatForwarded.setVisibility(sentByMe && !deleted && model.isForwarded()
                ? View.VISIBLE : View.GONE);

        if (showSenderNames && !sentByMe && !deleted) {
            holder.leftChatSender.setText(model.getSenderName());
            holder.leftChatSender.setVisibility(View.VISIBLE);
        } else {
            holder.leftChatSender.setVisibility(View.GONE);
        }

        if (sentByMe) {
            holder.leftChatLayout.setVisibility(View.GONE);
            holder.rightChatLayout.setVisibility(View.VISIBLE);
            if (bindText) {
                holder.rightChatTextview.setText(message);
            }
            bindMeta(holder.rightChatTime, time);
            if (bindReaction) {
                bindReactionChip(holder.rightChatReactions, reactionSummary);
            }
            holder.rightChatEdited.setVisibility(!deleted && model.isEdited()
                    ? View.VISIBLE : View.GONE);
            holder.leftChatTime.setVisibility(View.GONE);
            holder.leftChatReactions.setVisibility(View.GONE);
            holder.leftChatEdited.setVisibility(View.GONE);
        } else {
            holder.rightChatLayout.setVisibility(View.GONE);
            holder.leftChatLayout.setVisibility(View.VISIBLE);
            if (bindText) {
                holder.leftChatTextview.setText(message);
            }
            bindMeta(holder.leftChatTime, time);
            if (bindReaction) {
                bindReactionChip(holder.leftChatReactions, reactionSummary);
            }
            holder.leftChatEdited.setVisibility(!deleted && model.isEdited()
                    ? View.VISIBLE : View.GONE);
            holder.rightChatTime.setVisibility(View.GONE);
            holder.rightChatReactions.setVisibility(View.GONE);
            holder.rightChatEdited.setVisibility(View.GONE);
        }

        // "Seen" indicator on my newest message when the other user has read it.
        boolean seen = !deleted && !showSenderNames && sentByMe && messageIndex == 0
                && otherLastRead != null && model.getTimestamp() != null
                && !otherLastRead.toDate().before(model.getTimestamp().toDate());
        holder.rightChatStatus.setVisibility(seen ? View.VISIBLE : View.GONE);

        holder.itemView.setOnLongClickListener(v -> {
            notifyMessageAction(holder, model);
            return true;
        });
    }

    private void bindPoll(PollViewHolder holder, DisplayMessage model) {
        List<String> options = model.getPollOptions();
        Map<String, List<Integer>> votes = model.getPollVotes();
        int[] counts = PollTally.counts(votes, options == null ? 0 : options.size());
        int voters = PollTally.voterCount(votes);
        List<Integer> mine = votes.get(currentUserId);
        boolean closed = model.getPollClosesAt() != null
                && model.getPollClosesAt().toDate().getTime() <= System.currentTimeMillis();

        holder.question.setText(model.isDeleted()
                ? context.getString(R.string.message_deleted) : model.getPollQuestion());
        holder.time.setText(TimeFormatUtils.formatTime(model.getTimestamp()));
        holder.options.removeAllViews();
        for (int index = 0; index < (options == null ? 0 : options.size()); index++) {
            final int optionIndex = index;
            View row = LayoutInflater.from(context).inflate(
                    R.layout.chat_poll_option_row, holder.options, false);
            TextView label = row.findViewById(R.id.poll_option_label);
            TextView percentText = row.findViewById(R.id.poll_option_percent);
            ProgressBar bar = row.findViewById(R.id.poll_option_bar);
            int percent = PollTally.percent(counts[index], voters);
            boolean selected = mine != null && mine.contains(index);
            label.setText(options.get(index));
            label.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            percentText.setText(percent + "%");
            bar.setProgress(percent);
            row.setEnabled(!closed && !model.isDeleted());
            row.setOnClickListener(v -> {
                if (pollActionListener != null && !closed && !model.isDeleted()) {
                    pollActionListener.onPollOptionClick(model, optionIndex);
                }
            });
            holder.options.addView(row);
        }

        String countText = context.getString(voters == 1
                ? R.string.poll_voter_count : R.string.poll_voter_count_plural, voters);
        holder.voterCount.setText(closed
                ? countText + " · " + context.getString(R.string.poll_closed_notice) : countText);
        if (model.isPollAnonymous()) {
            holder.votersButton.setVisibility(View.GONE);
        } else {
            holder.votersButton.setVisibility(View.VISIBLE);
            holder.votersButton.setOnClickListener(v -> {
                if (pollActionListener != null) {
                    pollActionListener.onPollVotersClick(model);
                }
            });
        }
        holder.card.setOnLongClickListener(v -> {
            notifyMessageAction(holder, model);
            return true;
        });
    }

    private void bindEvent(EventViewHolder holder, DisplayMessage model) {
        Map<String, String> rsvp = model.getEventRsvp();
        int[] counts = EventFormatting.rsvpCounts(rsvp);
        Date start = model.getEventStartAt() == null ? null : model.getEventStartAt().toDate();
        Date end = model.getEventEndAt() == null ? null : model.getEventEndAt().toDate();
        String mine = rsvp == null ? null : rsvp.get(currentUserId);
        boolean deleted = model.isDeleted();

        holder.title.setText(deleted
                ? context.getString(R.string.message_deleted) : model.getEventTitle());
        holder.when.setText(EventFormatting.formatWhen(
                start, end, TimeZone.getDefault(), Locale.getDefault()));
        String location = deleted ? null : model.getEventLocation();
        holder.location.setVisibility(location == null || location.isEmpty() ? View.GONE : View.VISIBLE);
        holder.location.setText(location);
        String note = deleted ? null : model.getEventNote();
        holder.note.setVisibility(note == null || note.isEmpty() ? View.GONE : View.VISIBLE);
        holder.note.setText(note);
        holder.counts.setText(context.getString(R.string.event_counts,
                counts[0], counts[1], counts[2]));

        bindRsvpButton(holder.going, "going", mine, !deleted);
        bindRsvpButton(holder.maybe, "maybe", mine, !deleted);
        bindRsvpButton(holder.no, "no", mine, !deleted);
        holder.going.setOnClickListener(v -> notifyRsvp(model, "going", deleted));
        holder.maybe.setOnClickListener(v -> notifyRsvp(model, "maybe", deleted));
        holder.no.setOnClickListener(v -> notifyRsvp(model, "no", deleted));
        holder.calendar.setEnabled(!deleted);
        holder.calendar.setOnClickListener(v -> {
            if (eventActionListener != null && !deleted) {
                eventActionListener.onAddToCalendarClick(model);
            }
        });
        holder.time.setText(TimeFormatUtils.formatTime(model.getTimestamp()));
        holder.card.setOnLongClickListener(v -> {
            notifyMessageAction(holder, model);
            return true;
        });
    }

    private void bindRsvpButton(TextView button, String status, String mine, boolean enabled) {
        button.setTypeface(null, status.equals(mine) ? Typeface.BOLD : Typeface.NORMAL);
        button.setEnabled(enabled);
    }

    private void notifyRsvp(DisplayMessage model, String status, boolean deleted) {
        if (eventActionListener != null && !deleted) {
            eventActionListener.onRsvpClick(model, status);
        }
    }

    private void bindImage(ImageMessageViewHolder holder, ImageMessage message, boolean bindText) {
        String loadKey = message.getLocalImageUri() != null
                ? message.getLocalImageUri() : message.getThumbPath();
        holder.image.setTag(loadKey);
        if (message instanceof PendingImageMessage && message.getLocalImageUri() != null) {
            Glide.with(context)
                    .load(Uri.parse(message.getLocalImageUri()))
                    .transform(imageCorners)
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .into(holder.image);
        } else if (message.getThumbPath() != null && !message.getThumbPath().isEmpty()) {
            String path = message.getThumbPath();
            ChatImageUrlResolver.resolve(path, new ChatImageUrlResolver.Callback() {
                @Override
                public void onUrl(String url) {
                    if (path.equals(holder.image.getTag())) {
                        Glide.with(context).load(url).transform(imageCorners)
                                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                                .into(holder.image);
                    }
                }

                @Override
                public void onError(Exception error) {
                    if (path.equals(holder.image.getTag())) {
                        holder.image.setImageResource(R.drawable.ic_image_placeholder);
                    }
                }
            });
        } else {
            holder.image.setImageResource(R.drawable.ic_image_placeholder);
        }

        holder.image.setOnClickListener(v -> {
            if (imageActionListener != null && !(message instanceof PendingImageMessage)) {
                imageActionListener.onImageClick(message);
            }
        });
    }

    private void bindPendingImageState(ImageMessageViewHolder holder, PendingImageMessage pending,
                                      boolean bindProgress) {
        if (bindProgress) {
            holder.progress.setProgress(pending.getUploadProgress());
        }
    }

    private int bubbleMaxWidthPx() {
        return context.getResources().getDimensionPixelSize(R.dimen.chat_bubble_max_width);
    }

    private void bindMeta(TextView view, String value) {
        view.setText(value);
    }

    /** Pop a reaction chip in (0.8 -> 1.1 -> 1, 180 ms) or fade it out when removed. */
    private void bindReactionChip(TextView chip, String summary) {
        bindMeta(chip, summary);
        if (summary != null && !summary.isEmpty()) {
            chip.setVisibility(View.VISIBLE);
            chip.setScaleX(0.8f);
            chip.setScaleY(0.8f);
            chip.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(MotionTokens.DURATION_NORMAL)
                    .setInterpolator(MotionTokens.EASING_DECELERATE)
                    .start();
        } else {
            chip.animate()
                    .alpha(0f)
                    .setDuration(MotionTokens.DURATION_NORMAL)
                    .setInterpolator(MotionTokens.EASING_DECELERATE)
                    .withEndAction(() -> chip.setVisibility(View.GONE))
                    .start();
        }
    }

    private void notifyMessageAction(RecyclerView.ViewHolder holder, DisplayMessage message) {
        if (actionListener != null) {
            actionListener.onMessageAction(message, holder.getBindingAdapterPosition());
        }
    }

    private static boolean containsPayload(List<Object> payloads, Change change) {
        for (Object p : payloads) {
            if (p == change || p == Change.ALL) {
                return true;
            }
        }
        return false;
    }

    /** Diffs display items by stable id; reports reaction/text/progress payloads. */
    private static final class DisplayItemDiffCallback extends DiffUtil.ItemCallback<DisplayItem> {

        @Override
        public boolean areItemsTheSame(@NonNull DisplayItem oldItem,
                                       @NonNull DisplayItem newItem) {
            String oldId = oldItem.stableId();
            String newId = newItem.stableId();
            return oldId != null && oldId.equals(newId);
        }

        @Override
        public boolean areContentsTheSame(@NonNull DisplayItem oldItem,
                                          @NonNull DisplayItem newItem) {
            if (oldItem.isHeader || newItem.isHeader) {
                return Objects.equals(oldItem.label, newItem.label);
            }
            DisplayMessage om = oldItem.message;
            DisplayMessage nm = newItem.message;
            if (om == null || nm == null) {
                return om == nm;
            }
            if (!Objects.equals(om.getDocumentId(), nm.getDocumentId())) {
                return false;
            }
            if (!Objects.equals(om.getTimestamp(), nm.getTimestamp())) {
                return false;
            }
            if (!Objects.equals(om.getDisplayText(), nm.getDisplayText())) {
                return false;
            }
            if (om.isDeleted() != nm.isDeleted()
                    || om.isForwarded() != nm.isForwarded()) {
                return false;
            }
            if (!Objects.equals(om.getReactions(), nm.getReactions())) {
                return false;
            }
            if (om instanceof PendingImageMessage && nm instanceof PendingImageMessage) {
                PendingImageMessage op = (PendingImageMessage) om;
                PendingImageMessage np = (PendingImageMessage) nm;
                return op.getUploadProgress() == np.getUploadProgress()
                        && op.isUploading() == np.isUploading()
                        && op.isUploadFailed() == np.isUploadFailed();
            }
            return !(om instanceof PendingImageMessage) && !(nm instanceof PendingImageMessage);
        }

        @Nullable
        @Override
        public Object getChangePayload(@NonNull DisplayItem oldItem,
                                       @NonNull DisplayItem newItem) {
            if (oldItem.isHeader || newItem.isHeader) {
                return null;
            }
            DisplayMessage om = oldItem.message;
            DisplayMessage nm = newItem.message;
            boolean text = !Objects.equals(om.getDisplayText(), nm.getDisplayText())
                    || !Objects.equals(om.getTimestamp(), nm.getTimestamp());
            boolean reaction = !Objects.equals(om.getReactions(), nm.getReactions());
            boolean progress = false;
            if (om instanceof PendingImageMessage && nm instanceof PendingImageMessage) {
                PendingImageMessage op = (PendingImageMessage) om;
                PendingImageMessage np = (PendingImageMessage) nm;
                progress = op.getUploadProgress() != np.getUploadProgress()
                        || op.isUploading() != np.isUploading()
                        || op.isUploadFailed() != np.isUploadFailed();
            }
            int count = (text ? 1 : 0) + (reaction ? 1 : 0) + (progress ? 1 : 0);
            if (count == 0) {
                return null;
            }
            if (count == 1) {
                if (reaction) return Change.REACTION;
                if (progress) return Change.PROGRESS;
                return Change.TEXT;
            }
            return Change.ALL;
        }
    }

    abstract static class MessageViewHolder extends RecyclerView.ViewHolder {
        MessageViewHolder(View itemView) {
            super(itemView);
        }
    }

    static class DateViewHolder extends MessageViewHolder {
        final TextView dateText;

        DateViewHolder(View itemView) {
            super(itemView);
            dateText = itemView.findViewById(R.id.chat_date_text);
        }
    }

    static class SystemViewHolder extends MessageViewHolder {
        final TextView systemText;

        SystemViewHolder(View itemView) {
            super(itemView);
            systemText = itemView.findViewById(R.id.system_message_text);
        }
    }

    static class ImageMessageViewHolder extends MessageViewHolder {
        final ImageView image;
        final ProgressBar progress;
        final ImageButton cancel;
        final TextView retry;

        ImageMessageViewHolder(View itemView) {
            super(itemView);
            image = itemView.findViewById(R.id.right_chat_image);
            progress = itemView.findViewById(R.id.right_image_progress);
            cancel = itemView.findViewById(R.id.right_image_cancel);
            retry = itemView.findViewById(R.id.right_image_retry);
        }
    }

    static class PollViewHolder extends MessageViewHolder {
        final LinearLayout card;
        final TextView question;
        final LinearLayout options;
        final TextView voterCount;
        final TextView votersButton;
        final TextView time;

        PollViewHolder(View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.poll_card);
            question = itemView.findViewById(R.id.poll_question);
            options = itemView.findViewById(R.id.poll_options);
            voterCount = itemView.findViewById(R.id.poll_voter_count);
            votersButton = itemView.findViewById(R.id.poll_voters_btn);
            time = itemView.findViewById(R.id.poll_time);
        }
    }

    static class EventViewHolder extends MessageViewHolder {
        final LinearLayout card;
        final TextView title;
        final TextView when;
        final TextView location;
        final TextView note;
        final TextView counts;
        final TextView going;
        final TextView maybe;
        final TextView no;
        final TextView calendar;
        final TextView time;

        EventViewHolder(View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.event_card);
            title = itemView.findViewById(R.id.event_title);
            when = itemView.findViewById(R.id.event_when);
            location = itemView.findViewById(R.id.event_location);
            note = itemView.findViewById(R.id.event_note);
            counts = itemView.findViewById(R.id.event_counts);
            going = itemView.findViewById(R.id.event_rsvp_going);
            maybe = itemView.findViewById(R.id.event_rsvp_maybe);
            no = itemView.findViewById(R.id.event_rsvp_no);
            calendar = itemView.findViewById(R.id.event_calendar_btn);
            time = itemView.findViewById(R.id.event_time);
        }
    }

    static class ChatModelViewHolder extends MessageViewHolder {
        LinearLayout leftChatLayout;
        LinearLayout rightChatLayout;
        LinearLayout leftReplyCard;
        LinearLayout rightReplyCard;
        TextView leftReplySender;
        TextView leftReplyPreview;
        TextView rightReplySender;
        TextView rightReplyPreview;
        TextView leftChatSender;
        TextView leftChatForwarded;
        TextView rightChatForwarded;
        TextView leftChatTextview;
        TextView rightChatTextview;
        LinearLayout leftLinkCard;
        LinearLayout rightLinkCard;
        TextView leftLinkSite;
        TextView leftLinkTitle;
        TextView rightLinkSite;
        TextView rightLinkTitle;
        LinearLayout leftVoiceCard;
        LinearLayout rightVoiceCard;
        ImageButton leftVoicePlay;
        ImageButton rightVoicePlay;
        SeekBar leftVoiceSeek;
        SeekBar rightVoiceSeek;
        TextView leftVoiceTime;
        TextView rightVoiceTime;
        TextView leftVoiceSpeed;
        TextView rightVoiceSpeed;
        TextView leftChatReactions;
        TextView rightChatReactions;
        TextView leftChatTime;
        TextView rightChatTime;
        TextView leftChatEdited;
        TextView rightChatEdited;
        TextView rightChatStatus;

        ChatModelViewHolder(View itemView) {
            super(itemView);
            leftChatLayout = itemView.findViewById(R.id.left_chat_layout);
            rightChatLayout = itemView.findViewById(R.id.right_chat_layout);
            leftReplyCard = itemView.findViewById(R.id.left_reply_card);
            rightReplyCard = itemView.findViewById(R.id.right_reply_card);
            leftReplySender = itemView.findViewById(R.id.left_reply_sender);
            leftReplyPreview = itemView.findViewById(R.id.left_reply_preview);
            rightReplySender = itemView.findViewById(R.id.right_reply_sender);
            rightReplyPreview = itemView.findViewById(R.id.right_reply_preview);
            leftChatSender = itemView.findViewById(R.id.left_chat_sender);
            leftChatForwarded = itemView.findViewById(R.id.left_chat_forwarded);
            rightChatForwarded = itemView.findViewById(R.id.right_chat_forwarded);
            leftChatTextview = itemView.findViewById(R.id.left_chat_textview);
            rightChatTextview = itemView.findViewById(R.id.right_chat_textview);
            leftLinkCard = itemView.findViewById(R.id.left_link_card);
            rightLinkCard = itemView.findViewById(R.id.right_link_card);
            leftLinkSite = itemView.findViewById(R.id.left_link_site);
            leftLinkTitle = itemView.findViewById(R.id.left_link_title);
            rightLinkSite = itemView.findViewById(R.id.right_link_site);
            rightLinkTitle = itemView.findViewById(R.id.right_link_title);
            leftVoiceCard = itemView.findViewById(R.id.left_voice_card);
            rightVoiceCard = itemView.findViewById(R.id.right_voice_card);
            leftVoicePlay = itemView.findViewById(R.id.left_voice_play);
            rightVoicePlay = itemView.findViewById(R.id.right_voice_play);
            leftVoiceSeek = itemView.findViewById(R.id.left_voice_seek);
            rightVoiceSeek = itemView.findViewById(R.id.right_voice_seek);
            leftVoiceTime = itemView.findViewById(R.id.left_voice_time);
            rightVoiceTime = itemView.findViewById(R.id.right_voice_time);
            leftVoiceSpeed = itemView.findViewById(R.id.left_voice_speed);
            rightVoiceSpeed = itemView.findViewById(R.id.right_voice_speed);
            leftChatReactions = itemView.findViewById(R.id.left_chat_reactions);
            rightChatReactions = itemView.findViewById(R.id.right_chat_reactions);
            leftChatTime = itemView.findViewById(R.id.left_chat_time);
            rightChatTime = itemView.findViewById(R.id.right_chat_time);
            leftChatEdited = itemView.findViewById(R.id.left_chat_edited);
            rightChatEdited = itemView.findViewById(R.id.right_chat_edited);
            rightChatStatus = itemView.findViewById(R.id.right_chat_status);
        }
    }
}
