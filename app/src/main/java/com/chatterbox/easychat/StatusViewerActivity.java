package com.chatterbox.easychat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.chatterbox.easychat.ContactInfoActivity;
import com.chatterbox.easychat.model.ReplyTo;
import com.chatterbox.easychat.model.StatusItem;
import com.chatterbox.easychat.model.StatusReaction;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.StatusRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.ChatImageUrlResolver;
import com.chatterbox.easychat.utils.Motion;
import com.chatterbox.easychat.utils.MotionTokens;
import com.chatterbox.easychat.utils.TimeFormatUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import com.google.firebase.Timestamp;

/** Full-screen status viewer: image + text, segmented progress, tap/swipe navigation,
 * seen tracking, owner delete, and retry on transient failures. */
public class StatusViewerActivity extends BaseActivity {

    private static final String TAG = "StatusViewerActivity";
    private static final long DISPLAY_MS_PER_STATUS = 5000L;
    private static final long SEEN_DELAY_MS = 1000L;

    public static final String EXTRA_OWNER_ID = "ownerId";
    public static final String EXTRA_OWNER_NAME = "ownerName";
    public static final String EXTRA_OWNER_PIC = "ownerPic";
    public static final String EXTRA_CHATROOM_ID = "chatroomId";
    public static final String EXTRA_IS_MINE = "isMine";
    public static final String EXTRA_START_INDEX = "startIndex";

    private FrameLayout root;
    private LinearLayout progressRow;
    private AvatarView avatar;
    private TextView nameText;
    private TextView timeText;
    private ImageView imageView;
    private ImageView thumbView;
    private FrameLayout textContainer;
    private TextView statusText;
    private View scrim;
    private LinearLayout captionRow;
    private TextView captionText;
    private TextInputEditText replyInput;
    private TextInputEditText textReplyInput;
    private TextView counterText;
    private MaterialButton deleteButton;
    private FrameLayout retryOverlay;
    private MaterialButton retryButton;

    private StatusRepository repository;
    private final List<StatusItem> statuses = new ArrayList<>();
    private final List<View> progressViews = new ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private String ownerId;
    private String ownerName;
    private String ownerPic;
    private String chatroomId;
    private boolean isMine;
    private int currentIndex;
    private boolean paused;
    private ValueAnimator progressAnimator;
    private GestureDetector gestureDetector;
    private float downX;
    private float downY;
    private float swipeStartY;
    private boolean isSwipingDown;
    private long itemShownAt;
    private boolean seenMarked;
    private String pendingImageUrl;
    private String pendingThumbUrl;

    // Reaction fields
    private LinearLayout reactionsRow;
    private LinearLayout reactionsRowText;
    private ImageButton emojiThumbsUp;
    private ImageButton emojiHeart;
    private ImageButton emojiLaugh;
    private ImageButton emojiWow;
    private ImageButton emojiSad;
    private ImageButton emojiPray;
    private ImageButton emojiThumbsUpText;
    private ImageButton emojiHeartText;
    private ImageButton emojiLaughText;
    private ImageButton emojiWowText;
    private ImageButton emojiSadText;
    private ImageButton emojiPrayText;
    private String currentReaction = null;

    private static final String[] EMOJI_KEYS = {"thumbs_up", "heart", "laugh", "wow", "sad", "pray"};
    private static final float REACTION_ANIM_DURATION = 180f;

    private static final float SWIPE_THRESHOLD_PX = 200f;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_status_viewer);

        root = findViewById(R.id.status_root);
        progressRow = findViewById(R.id.status_progress_row);
        avatar = findViewById(R.id.status_viewer_avatar);
        nameText = findViewById(R.id.status_viewer_name);
        timeText = findViewById(R.id.status_viewer_time);
        imageView = findViewById(R.id.status_viewer_image);
        thumbView = findViewById(R.id.status_viewer_thumb);
        textContainer = findViewById(R.id.status_viewer_text_container);
        statusText = findViewById(R.id.status_viewer_text);
        scrim = findViewById(R.id.status_viewer_scrim);
        captionRow = findViewById(R.id.status_viewer_caption_row);
        captionText = findViewById(R.id.status_viewer_caption);
        replyInput = findViewById(R.id.status_viewer_reply_input);
        textReplyInput = findViewById(R.id.status_viewer_text_reply_input);
        counterText = findViewById(R.id.status_viewer_counter);
        deleteButton = findViewById(R.id.status_delete_button);
        retryOverlay = findViewById(R.id.status_viewer_retry_overlay);
        retryButton = findViewById(R.id.status_viewer_retry_button);
        ImageButton closeButton = findViewById(R.id.status_close_button);

        ownerId = getIntent().getStringExtra(EXTRA_OWNER_ID);
        if (ownerId == null) {
            finish();
            return;
        }
        ownerName = getIntent().getStringExtra(EXTRA_OWNER_NAME);
        ownerPic = getIntent().getStringExtra(EXTRA_OWNER_PIC);
        chatroomId = getIntent().getStringExtra(EXTRA_CHATROOM_ID);
        isMine = getIntent().getBooleanExtra(EXTRA_IS_MINE, false);

        repository = new StatusRepository();
        closeButton.setOnClickListener(v -> finishWithFade());
        replyInput.setOnEditorActionListener((v, actionId, event) -> {
            sendReply();
            return true;
        });
        textReplyInput.setOnEditorActionListener((v, actionId, event) -> {
            sendReply();
            return true;
        });
        deleteButton.setVisibility(isMine ? View.VISIBLE : View.GONE);
        deleteButton.setOnClickListener(v -> confirmDelete());

        // Initialize reaction buttons
        initReactionButtons();

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                downX = e.getX();
                downY = e.getY();
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                float width = getResources().getDisplayMetrics().widthPixels;
                if (e.getX() < width * 0.30f) {
                    previousStatus();
                } else if (e.getX() > width * 0.70f) {
                    nextStatus();
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                pausePlayback();
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (Math.abs(velocityY) > Math.abs(velocityX)) {
                    if (velocityY > 0) {
                        finishWithFade();
                        return true;
                    }
                    if (isMine && velocityY < -500) {
                        showViewerBottomSheet();
                        return true;
                    }
                    return false;
                }
                if (Math.abs(velocityX) > 100 && Math.abs(velocityX) > Math.abs(velocityY)) {
                    if (velocityX < 0) {
                        nextStatus();
                    } else {
                        previousStatus();
                    }
                    return true;
                }
                return false;
            }
        });

        retryButton.setOnClickListener(v -> {
            retryOverlay.setVisibility(View.GONE);
            loadStatuses();
        });

        loadStatuses();
    }

    private void initReactionButtons() {
        // Photo mode reactions row
        reactionsRow = findViewById(R.id.status_reactions_row);
        emojiThumbsUp = findViewById(R.id.emoji_thumbs_up);
        emojiHeart = findViewById(R.id.emoji_heart);
        emojiLaugh = findViewById(R.id.emoji_laugh);
        emojiWow = findViewById(R.id.emoji_wow);
        emojiSad = findViewById(R.id.emoji_sad);
        emojiPray = findViewById(R.id.emoji_pray);

        // Text mode reactions row
        reactionsRowText = findViewById(R.id.status_reactions_row_text);
        emojiThumbsUpText = findViewById(R.id.emoji_thumbs_up_text);
        emojiHeartText = findViewById(R.id.emoji_heart_text);
        emojiLaughText = findViewById(R.id.emoji_laugh_text);
        emojiWowText = findViewById(R.id.emoji_wow_text);
        emojiSadText = findViewById(R.id.emoji_sad_text);
        emojiPrayText = findViewById(R.id.emoji_pray_text);

        // Set up click listeners for all emoji buttons
        setupReactionButton(emojiThumbsUp, "thumbs_up");
        setupReactionButton(emojiHeart, "heart");
        setupReactionButton(emojiLaugh, "laugh");
        setupReactionButton(emojiWow, "wow");
        setupReactionButton(emojiSad, "sad");
        setupReactionButton(emojiPray, "pray");

        setupReactionButton(emojiThumbsUpText, "thumbs_up");
        setupReactionButton(emojiHeartText, "heart");
        setupReactionButton(emojiLaughText, "laugh");
        setupReactionButton(emojiWowText, "wow");
        setupReactionButton(emojiSadText, "sad");
        setupReactionButton(emojiPrayText, "pray");
    }

    private void setupReactionButton(ImageButton button, String emojiKey) {
        if (button == null) return;
        button.setOnClickListener(v -> toggleReaction(emojiKey));
        // Set the emoji as content description for accessibility
        int stringRes = getResources().getIdentifier("emoji_" + emojiKey, "string", getPackageName());
        if (stringRes != 0) {
            button.setContentDescription(getString(stringRes));
        }
    }

    private void toggleReaction(String emojiKey) {
        if (isMine) {
            AndroidUtil.showToast(this, getString(R.string.cannot_react_own_status));
            return;
        }
        if (!Motion.enabled(this)) {
            // Animations disabled; still apply the reaction
            applyReactionChange(emojiKey);
            return;
        }
        // Animate the button
        ImageButton btn = findEmojiButton(emojiKey);
        if (btn != null) {
            btn.animate()
                    .scaleX(1.2f)
                    .scaleY(1.2f)
                    .setDuration(100)
                    .withEndAction(() -> btn.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(100)
                            .start())
                    .start();
        }
        applyReactionChange(emojiKey);
    }

    private void applyReactionChange(String emojiKey) {
        if (statuses.isEmpty() || currentIndex < 0 || currentIndex >= statuses.size()) {
            return;
        }
        StatusItem item = statuses.get(currentIndex);
        if (emojiKey.equals(currentReaction)) {
            // Remove reaction
            currentReaction = null;
            repository.setReaction(ownerId, item.getStatusId(), null);
        } else {
            // Add/update reaction
            currentReaction = emojiKey;
            repository.setReaction(ownerId, item.getStatusId(), emojiKey);
        }
        updateReactionButtons();
    }

    private ImageButton findEmojiButton(String emojiKey) {
        if ("thumbs_up".equals(emojiKey)) {
            return emojiThumbsUp != null ? emojiThumbsUp : emojiThumbsUpText;
        } else if ("heart".equals(emojiKey)) {
            return emojiHeart != null ? emojiHeart : emojiHeartText;
        } else if ("laugh".equals(emojiKey)) {
            return emojiLaugh != null ? emojiLaugh : emojiLaughText;
        } else if ("wow".equals(emojiKey)) {
            return emojiWow != null ? emojiWow : emojiWowText;
        } else if ("sad".equals(emojiKey)) {
            return emojiSad != null ? emojiSad : emojiSadText;
        } else if ("pray".equals(emojiKey)) {
            return emojiPray != null ? emojiPray : emojiPrayText;
        }
        return null;
    }

    private void updateReactionButtons() {
        for (String key : EMOJI_KEYS) {
            ImageButton btn = findEmojiButton(key);
            if (btn != null) {
                boolean selected = key.equals(currentReaction);
                if (selected) {
                    btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            getColor(R.color.emoji_reaction_selected_bg)));
                    btn.setScaleX(1.1f);
                    btn.setScaleY(1.1f);
                } else {
                    btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            android.graphics.Color.TRANSPARENT));
                    btn.setScaleX(1f);
                    btn.setScaleY(1f);
                }
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                swipeStartY = event.getY();
                isSwipingDown = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dy = event.getY() - swipeStartY;
                if (dy > 20f && !isSwipingDown) {
                    isSwipingDown = true;
                    cancelProgress();
                }
                if (isSwipingDown && dy > 0f) {
                    root.setTranslationY(dy);
                    root.setAlpha(Math.max(0.3f, 1f - dy / 400f));
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (isSwipingDown) {
                    float finalY = root.getTranslationY();
                    if (finalY > SWIPE_THRESHOLD_PX) {
                        finishWithFade();
                    } else {
                        root.animate()
                                .translationY(0f)
                                .alpha(1f)
                                .setDuration(MotionTokens.DURATION_FAST)
                                .setInterpolator(MotionTokens.EASING_DECELERATE)
                                .start();
                        startProgress();
                    }
                    isSwipingDown = false;
                    return true;
                }
                break;
        }
        if (event.getAction() == MotionEvent.ACTION_UP && paused) {
            resumePlayback();
        }
        return gestureDetector != null && gestureDetector.onTouchEvent(event) || super.onTouchEvent(event);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(EXTRA_START_INDEX, currentIndex);
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        // Position is restored via EXTRA_START_INDEX on recreation.
    }

    private void loadStatuses() {
        repository.activeStatuses(ownerId, System.currentTimeMillis())
                .addOnSuccessListener(this::onStatusesLoaded)
                .addOnFailureListener(e -> {
                    boolean permissionDenied = e instanceof FirebaseFirestoreException
                            && ((FirebaseFirestoreException) e).getCode()
                            == FirebaseFirestoreException.Code.PERMISSION_DENIED;
                    if (!permissionDenied) {
                        Log.e(TAG, "Failed to load statuses: " + e.getMessage());
                        showRetry();
                    }
                    finish();
                });
    }

    private void showRetry() {
        retryOverlay.setVisibility(View.VISIBLE);
    }

    private void onStatusesLoaded(QuerySnapshot snapshot) {
        long now = System.currentTimeMillis();
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            StatusItem item = StatusItem.from(document);
            if (!item.isExpired(now)) {
                statuses.add(item);
            }
        }
        StatusItem.sortNewestFirst(statuses);
        if (statuses.isEmpty()) {
            AndroidUtil.showToast(this, R.string.status_empty);
            finish();
            return;
        }

        int requested = getIntent().getIntExtra(EXTRA_START_INDEX, 0);
        currentIndex = Math.max(0, Math.min(requested, statuses.size() - 1));
        buildProgress(statuses.size());
        avatar.setUser(ownerId, ownerName);
        nameText.setText(ownerName == null ? getString(R.string.status) : ownerName);
        timeText.setText(TimeFormatUtils.formatTime(statuses.get(currentIndex).getCreatedAt()));
        showStatus();
    }

    private void buildProgress(int count) {
        progressRow.removeAllViews();
        progressViews.clear();
        int height = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 3,
                getResources().getDisplayMetrics()));
        int margin = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 2,
                getResources().getDisplayMetrics()));
        for (int i = 0; i < count; i++) {
            View segment = new View(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, height, 1f);
            params.setMargins(margin, 0, margin, 0);
            segment.setLayoutParams(params);
            segment.setPivotX(0f);
            progressRow.addView(segment);
            progressViews.add(segment);
        }
    }

    private void showStatus() {
        cancelProgress();
        seenMarked = false;
        itemShownAt = System.currentTimeMillis();
        hideRetry();

        StatusItem item = statuses.get(currentIndex);
        timeText.setText(TimeFormatUtils.formatTime(item.getCreatedAt()));
        counterText.setText(getString(R.string.status_of, currentIndex + 1, statuses.size()));

        if (StatusItem.KIND_IMAGE.equals(item.getKind())) {
            showImageStatus(item);
        } else {
            showTextStatus(item);
        }

        // Load current reaction for this status
        loadCurrentReaction(item);

        startProgress();

        if (!isMine) {
            main.postDelayed(() -> markSeen(item), SEEN_DELAY_MS);
        }
    }

    private void loadCurrentReaction(StatusItem item) {
        currentReaction = null;
        updateReactionButtons();
        if (!isMine) {
            repository.getReaction(ownerId, item.getStatusId())
                    .addOnSuccessListener(reaction -> {
                        if (reaction != null && reaction.getReaction() != null) {
                            currentReaction = reaction.getReaction();
                            updateReactionButtons();
                            showReactionsRow();
                        } else {
                            hideReactionsRow();
                        }
                    });
        } else {
            // Owner can see all reactions via the viewers sheet
            hideReactionsRow();
        }
    }

    private void showReactionsRow() {
        if (reactionsRow != null) reactionsRow.setVisibility(View.VISIBLE);
        if (reactionsRowText != null) reactionsRowText.setVisibility(View.VISIBLE);
    }

    private void hideReactionsRow() {
        if (reactionsRow != null) reactionsRow.setVisibility(View.GONE);
        if (reactionsRowText != null) reactionsRowText.setVisibility(View.GONE);
    }

    private void showTextStatus(StatusItem item) {
        imageView.setVisibility(View.GONE);
        thumbView.setVisibility(View.GONE);
        textContainer.setVisibility(View.VISIBLE);
        scrim.setVisibility(View.GONE);
        captionRow.setVisibility(View.GONE);

        statusText.setText(item.getText());
        applyThemeToken(item.getBackgroundToken());

        textReplyInput.setVisibility(isMine ? View.GONE : View.VISIBLE);
        deleteButton.setVisibility(isMine ? View.VISIBLE : View.GONE);
        counterText.setVisibility(View.VISIBLE);
    }

    private void showImageStatus(StatusItem item) {
        imageView.setVisibility(View.GONE);
        thumbView.setVisibility(View.VISIBLE);
        textContainer.setVisibility(View.GONE);
        scrim.setVisibility(View.VISIBLE);
        captionRow.setVisibility(View.VISIBLE);

        statusText.setVisibility(View.GONE);
        textReplyInput.setVisibility(View.GONE);
        captionText.setText(item.getCaption() == null ? "" : item.getCaption());

        replyInput.setVisibility(isMine ? View.GONE : View.VISIBLE);
        deleteButton.setVisibility(isMine ? View.VISIBLE : View.GONE);
        counterText.setVisibility(View.VISIBLE);

        // Load thumb first (blurred), then full image with crossfade.
        pendingThumbUrl = null;
        pendingImageUrl = null;
        ChatImageUrlResolver.resolve(item.getThumbPath(), new ChatImageUrlResolver.Callback() {
            @Override
            public void onUrl(String url) {
                pendingThumbUrl = url;
                if (isCurrentItem(item)) {
                    Glide.with(StatusViewerActivity.this)
                            .load(url)
                            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                            .into(thumbView);
                }
            }

            @Override
            public void onError(Exception error) {
                Log.e(TAG, "Failed to resolve thumb URL", error);
                if (isCurrentItem(item)) {
                    showRetry();
                }
            }
        });

        ChatImageUrlResolver.resolve(item.getImagePath(), new ChatImageUrlResolver.Callback() {
            @Override
            public void onUrl(String url) {
                pendingImageUrl = url;
                if (isCurrentItem(item)) {
                    Glide.with(StatusViewerActivity.this)
                            .load(url)
                            .diskCacheStrategy(DiskCacheStrategy.NONE)
                            .skipMemoryCache(true)
                            .into(imageView);
                    imageView.setVisibility(View.VISIBLE);
                    thumbView.animate().alpha(0f).setDuration(MotionTokens.DURATION_NORMAL).start();
                }
            }

            @Override
            public void onError(Exception error) {
                Log.e(TAG, "Failed to resolve image URL", error);
                if (isCurrentItem(item)) {
                    showRetry();
                }
            }
        });

        preloadNext(item);
    }

    private boolean isCurrentItem(StatusItem item) {
        return !statuses.isEmpty()
                && currentIndex >= 0 && currentIndex < statuses.size()
                && statuses.get(currentIndex).getStatusId() != null
                && statuses.get(currentIndex).getStatusId().equals(item.getStatusId());
    }

    private void preloadNext(StatusItem current) {
        int next = currentIndex + 1;
        if (next < statuses.size()) {
            StatusItem nextItem = statuses.get(next);
            if (StatusItem.KIND_IMAGE.equals(nextItem.getKind())) {
                ChatImageUrlResolver.resolve(nextItem.getThumbPath(), new ChatImageUrlResolver.Callback() {
                    @Override
                    public void onUrl(String url) {
                        // Cached by resolver; no UI update needed.
                    }

                    @Override
                    public void onError(Exception error) {
                        // Ignore preload failures.
                    }
                });
            }
        }
    }

    private void applyThemeToken(String token) {
        int backgroundAttr;
        int foregroundAttr;
        if (StatusItem.BACKGROUND_PRIMARY_CONTAINER.equals(token)) {
            backgroundAttr = com.google.android.material.R.attr.colorPrimaryContainer;
            foregroundAttr = com.google.android.material.R.attr.colorOnPrimaryContainer;
        } else if (StatusItem.BACKGROUND_SECONDARY_CONTAINER.equals(token)) {
            backgroundAttr = com.google.android.material.R.attr.colorSecondaryContainer;
            foregroundAttr = com.google.android.material.R.attr.colorOnSecondaryContainer;
        } else {
            backgroundAttr = com.google.android.material.R.attr.colorSurfaceContainerHigh;
            foregroundAttr = com.google.android.material.R.attr.colorOnSurface;
        }
        int background = resolveThemeColor(backgroundAttr);
        int foreground = resolveThemeColor(foregroundAttr);
        root.setBackgroundColor(background);
        nameText.setTextColor(foreground);
        timeText.setTextColor(foreground);
        counterText.setTextColor(foreground);
        deleteButton.setTextColor(foreground);
    }

    private int resolveThemeColor(int attribute) {
        TypedValue value = new TypedValue();
        getTheme().resolveAttribute(attribute, value, true);
        return value.data;
    }

    private void updateProgress() {
        for (int i = 0; i < progressViews.size(); i++) {
            View segment = progressViews.get(i);
            if (i < currentIndex) {
                segment.setAlpha(1f);
                segment.setScaleX(1f);
            } else if (i == currentIndex) {
                segment.setAlpha(1f);
                segment.setScaleX(Math.max(0f, Math.min(1f, currentProgress)));
            } else {
                segment.setAlpha(0.25f);
                segment.setScaleX(1f);
            }
        }
    }

    private float currentProgress;

    private void startProgress() {
        cancelProgress();
        currentProgress = 0f;
        paused = false;
        progressAnimator = ValueAnimator.ofFloat(0f, 1f);
        progressAnimator.setDuration(DISPLAY_MS_PER_STATUS);
        progressAnimator.addUpdateListener(animation -> {
            currentProgress = (float) animation.getAnimatedValue();
            updateProgress();
        });
        progressAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (!paused) {
                    nextStatus();
                }
            }
        });
        progressAnimator.start();
    }

    private void cancelProgress() {
        if (progressAnimator != null) {
            progressAnimator.cancel();
            progressAnimator = null;
        }
    }

    private void pausePlayback() {
        paused = true;
        if (progressAnimator != null) {
            progressAnimator.pause();
        }
    }

    private void resumePlayback() {
        paused = false;
        if (progressAnimator != null) {
            progressAnimator.resume();
        }
    }

    private void nextStatus() {
        cancelProgress();
        if (currentIndex < statuses.size() - 1) {
            currentIndex++;
            showStatus();
        } else {
            finishWithFade();
        }
    }

    private void previousStatus() {
        cancelProgress();
        if (currentIndex > 0) {
            currentIndex--;
            showStatus();
        }
    }

    private void sendReply() {
        StatusItem item = statuses.get(currentIndex);
        String text;
        if (StatusItem.KIND_IMAGE.equals(item.getKind())) {
            text = replyInput.getText() == null ? "" : replyInput.getText().toString();
            if (text.trim().isEmpty()) {
                text = getString(R.string.status_reply_prefix, item.getCaption() == null
                        ? getString(R.string.status) : item.getCaption());
            }
        } else {
            text = textReplyInput.getText() == null ? "" : textReplyInput.getText().toString();
            if (text.trim().isEmpty()) {
                text = getString(R.string.status_reply_prefix, item.getText());
            }
        }

        UserModel other = new UserModel();
        other.setUserId(ownerId);
        other.setUsername(ownerName);
        Intent intent = new Intent(this, ChatActivity.class);
        AndroidUtil.passUserModelAsIntent(intent, other);
        intent.putExtra(ChatActivity.EXTRA_CHATROOM_ID, chatroomId);

        String preview = StatusItem.KIND_IMAGE.equals(item.getKind())
                && item.getCaption() != null ? item.getCaption() : item.getText();
        String type = StatusItem.KIND_IMAGE.equals(item.getKind()) ? "image" : "text";
        String thumbUrl = StatusItem.KIND_IMAGE.equals(item.getKind()) ? pendingThumbUrl : null;
        ReplyTo reply = new ReplyTo(UUID.randomUUID().toString(), ownerId, ownerName,
                preview, type, thumbUrl);
        Bundle replyBundle = new Bundle();
        replyBundle.putString("messageId", reply.getMessageId());
        replyBundle.putString("senderId", reply.getSenderId());
        replyBundle.putString("senderName", reply.getSenderName());
        replyBundle.putString("preview", reply.getPreview());
        replyBundle.putString("type", reply.getType());
        if (reply.getThumbUrl() != null) {
            replyBundle.putString("thumbUrl", reply.getThumbUrl());
        }
        intent.putExtra(ChatActivity.EXTRA_STATUS_REPLY, replyBundle);
        startActivity(intent);
        finishWithFade();
    }

    private void markSeen(StatusItem item) {
        if (isMine || seenMarked) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - itemShownAt < SEEN_DELAY_MS) {
            return;
        }
        seenMarked = true;
        repository.markViewed(ownerId, item.getStatusId())
                .addOnFailureListener(e -> Log.e(TAG, "Failed to mark status viewed: " + e.getMessage()));
    }

    private void confirmDelete() {
        StatusItem item = statuses.get(currentIndex);
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_chat_title)
                .setMessage(R.string.status_delete_confirm)
                .setPositiveButton(R.string.delete, (dialog, which) -> deleteItem(item))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void deleteItem(StatusItem item) {
        repository.deleteStatus(item.getStatusId())
                .addOnSuccessListener(v -> {
                    // Remove both Storage files.
                    String imagePath = item.getImagePath();
                    String thumbPath = item.getThumbPath();
                    if (imagePath != null) {
                        FirebaseStorage.getInstance().getReference(imagePath).delete();
                    }
                    if (thumbPath != null) {
                        FirebaseStorage.getInstance().getReference(thumbPath).delete();
                    }
                    statuses.remove(currentIndex);
                    AndroidUtil.showToast(this, R.string.status_deleted);
                    if (statuses.isEmpty()) {
                        finishWithFade();
                        return;
                    }
                    currentIndex = Math.min(currentIndex, statuses.size() - 1);
                    buildProgress(statuses.size());
                    showStatus();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to delete status: " + e.getMessage());
                    AndroidUtil.showToast(this, R.string.status_failed_delete);
                });
    }

    private void showViewerBottomSheet() {
        StatusItem item = statuses.get(currentIndex);
        View sheet = LayoutInflater.from(this)
                .inflate(R.layout.bottom_sheet_status_viewers, null, false);
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        dialog.getWindow().setWindowAnimations(R.style.DialogAnimation_EasyChat);
        dialog.setContentView(sheet);
        dialog.show();

        RecyclerView recyclerView = sheet.findViewById(R.id.viewers_recycler);
        TextView emptyText = sheet.findViewById(R.id.viewers_empty);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        repository.getViewersWithReactions(ownerId, item.getStatusId())
                .addOnSuccessListener(snapshot -> {
                    if (!dialog.isShowing()) return;
                    List<ViewModel> viewers = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String viewerId = doc.getId();
                        String reaction = doc.getString("reaction");
                        Timestamp reactedAt = doc.getTimestamp("reactedAt");
                        Timestamp seenAt = doc.getTimestamp("seenAt");
                        viewers.add(new ViewModel(viewerId, reaction, reactedAt, seenAt));
                    }
                    if (viewers.isEmpty()) {
                        emptyText.setVisibility(View.VISIBLE);
                    } else {
                        emptyText.setVisibility(View.GONE);
                    }
                    ViewerAdapter adapter = new ViewerAdapter(viewers, memberId -> openContactInfoForMember(memberId));
                    recyclerView.setAdapter(adapter);
                })
                .addOnFailureListener(e -> {
                    if (dialog.isShowing()) {
                        emptyText.setVisibility(View.VISIBLE);
                        emptyText.setText(R.string.failed_load_viewers);
                    }
                });
    }

    /** Simple view model for viewer in the sheet. */
    private static class ViewModel {
        final String viewerId;
        final String reaction;
        final Timestamp reactedAt;
        final Timestamp seenAt;

        ViewModel(String viewerId, String reaction, Timestamp reactedAt, Timestamp seenAt) {
            this.viewerId = viewerId;
            this.reaction = reaction;
            this.reactedAt = reactedAt;
            this.seenAt = seenAt;
        }
    }

    /** Adapter for viewers in the bottom sheet. */
    private static class ViewerAdapter extends RecyclerView.Adapter<ViewerAdapter.ViewHolder> {
        private final List<ViewModel> items;
        private final Consumer<String> onClick;

        ViewerAdapter(List<ViewModel> items, Consumer<String> onClick) {
            this.items = items;
            this.onClick = onClick;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(android.R.layout.simple_list_item_2, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            ViewModel vm = items.get(position);
            holder.bind(vm);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            ViewHolder(@NonNull View itemView) {
                super(itemView);
                itemView.setOnClickListener(v -> {
                    int pos = getBindingAdapterPosition();
                    if (pos != RecyclerView.NO_POSITION && onClick != null) {
                        onClick.accept(items.get(pos).viewerId);
                    }
                });
            }

            void bind(ViewModel vm) {
                ((TextView) itemView.findViewById(android.R.id.text1))
                        .setText(vm.viewerId);
                String sub = "";
                if (vm.reaction != null) {
                    int resId = getStringResIdForEmoji(vm.reaction);
                    if (resId != 0) {
                        sub = itemView.getContext().getString(resId) + "  ";
                    }
                }
                if (vm.reactedAt != null) {
                    sub += TimeFormatUtils.formatTime(vm.reactedAt);
                } else if (vm.seenAt != null) {
                    sub += itemView.getContext().getString(R.string.seen_at, TimeFormatUtils.formatTime(vm.seenAt));
                }
                ((TextView) itemView.findViewById(android.R.id.text2)).setText(sub);
            }

            private int getStringResIdForEmoji(String emojiKey) {
                if (emojiKey == null) return 0;
                return android.content.res.Resources.getSystem()
                        .getIdentifier("emoji_" + emojiKey, "string", "android");
            }
        }
    }

    private void openContactInfoForMember(String memberId) {
        // Status viewer only supports 1-to-1 statuses, so we always open the other user's info
        openContactInfo();
    }

    private void openContactInfo() {
        if (ownerId == null || ownerName == null) {
            return;
        }
        Intent intent = new Intent(this, ContactInfoActivity.class);
        intent.putExtra(ContactInfoActivity.EXTRA_USER_ID, ownerId);
        intent.putExtra(ContactInfoActivity.EXTRA_USERNAME, ownerName);
        intent.putExtra(ContactInfoActivity.EXTRA_CHATROOM_ID, chatroomId);
        startActivity(intent);
    }

    private void hideRetry() {
        retryOverlay.setVisibility(View.GONE);
    }

    private void finishWithFade() {
        root.animate().alpha(0f).setDuration(200)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        finish();
                    }
                }).start();
    }

    @Override
    protected void onDestroy() {
        cancelProgress();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
