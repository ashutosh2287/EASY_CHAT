package com.chatterbox.easychat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.chatterbox.easychat.utils.AvatarResolver;
import com.chatterbox.easychat.model.StatusItem;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.StatusRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.TimeFormatUtils;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.List;

/** Full-screen text status viewer with auto-advance, tap/swipe navigation and reply-in-chat. */
public class StatusViewerActivity extends BaseActivity {

    private static final String TAG = "StatusViewerActivity";
    private static final long DISPLAY_MS_PER_STATUS = 5000L;

    public static final String EXTRA_OWNER_ID = "ownerId";
    public static final String EXTRA_OWNER_NAME = "ownerName";
    public static final String EXTRA_OWNER_PIC = "ownerPic";
    public static final String EXTRA_CHATROOM_ID = "chatroomId";
    public static final String EXTRA_IS_MINE = "isMine";
    public static final String EXTRA_START_INDEX = "startIndex";

    private FrameLayout root;
    private LinearLayout progressRow;
    private ImageView avatar;
    private TextView nameText;
    private TextView timeText;
    private TextView statusText;
    private TextView counterText;
    private MaterialButton replyButton;
    private MaterialButton deleteButton;

    private StatusRepository repository;
    private final List<StatusItem> statuses = new ArrayList<>();
    private final List<View> progressViews = new ArrayList<>();
    private String ownerId;
    private String ownerName;
    private String ownerPic;
    private String chatroomId;
    private boolean isMine;
    private int currentIndex;
    private boolean paused;
    private ValueAnimator progressAnimator;
    private GestureDetector gestureDetector;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_status_viewer);

        root = findViewById(R.id.status_root);
        progressRow = findViewById(R.id.status_progress_row);
        avatar = findViewById(R.id.status_viewer_avatar);
        nameText = findViewById(R.id.status_viewer_name);
        timeText = findViewById(R.id.status_viewer_time);
        statusText = findViewById(R.id.status_viewer_text);
        counterText = findViewById(R.id.status_viewer_counter);
        replyButton = findViewById(R.id.status_reply_button);
        deleteButton = findViewById(R.id.status_delete_button);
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
        closeButton.setOnClickListener(v -> finish());
        replyButton.setVisibility(isMine ? View.GONE : View.VISIBLE);
        deleteButton.setVisibility(isMine ? View.VISIBLE : View.GONE);
        replyButton.setOnClickListener(v -> replyInChat());
        deleteButton.setOnClickListener(v -> confirmDelete());

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                float midpoint = getResources().getDisplayMetrics().widthPixels / 2f;
                if (e.getX() >= midpoint) {
                    nextStatus();
                } else {
                    previousStatus();
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                pausePlayback();
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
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

        loadStatuses();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP && paused) {
            resumePlayback();
        }
        return gestureDetector != null && gestureDetector.onTouchEvent(event) || super.onTouchEvent(event);
    }

    private void loadStatuses() {
        repository.activeStatuses(ownerId, System.currentTimeMillis())
                .addOnSuccessListener(this::onStatusesLoaded)
                .addOnFailureListener(e -> {
                    // Blocked viewers are denied by rules. No toast or label.
                    if (!(e instanceof com.google.firebase.firestore.FirebaseFirestoreException)
                            || ((com.google.firebase.firestore.FirebaseFirestoreException) e).getCode()
                               != com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        Log.e(TAG, "Failed to load statuses: " + e.getMessage());
                        AndroidUtil.showToast(this, R.string.status_failed_load);
                    }
                    finish();
                });
    }

    private void onStatusesLoaded(QuerySnapshot snapshot) {
        long now = System.currentTimeMillis();
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            StatusItem item = StatusItem.from(document);
            if (!item.isExpired(now) && StatusItem.KIND_TEXT.equals(item.getKind())) {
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
        AvatarResolver.load(avatar, ownerId, R.drawable.ic_person_placeholder);
        nameText.setText(ownerName == null ? getString(R.string.status) : ownerName);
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
        StatusItem item = statuses.get(currentIndex);
        applyThemeToken(item.getBackgroundToken());
        statusText.setText(item.getText());
        timeText.setText(TimeFormatUtils.formatTime(item.getCreatedAt()));
        counterText.setText(getString(R.string.status_of, currentIndex + 1, statuses.size()));
        updateProgress();
        startProgress();

        if (!isMine) {
            repository.markViewed(ownerId, item.getStatusId())
                    .addOnFailureListener(e -> Log.e(TAG, "Failed to mark status viewed: " + e.getMessage()));
        }
    }

    /** Background and foreground come from theme roles, never from stored hex values. */
    private void applyThemeToken(String token) {
        int backgroundAttr = com.google.android.material.R.attr.colorSurfaceContainerHigh;
        int foregroundAttr = com.google.android.material.R.attr.colorOnSurface;
        if (StatusItem.BACKGROUND_PRIMARY_CONTAINER.equals(token)) {
            backgroundAttr = com.google.android.material.R.attr.colorPrimaryContainer;
            foregroundAttr = com.google.android.material.R.attr.colorOnPrimaryContainer;
        } else if (StatusItem.BACKGROUND_SECONDARY_CONTAINER.equals(token)) {
            backgroundAttr = com.google.android.material.R.attr.colorSecondaryContainer;
            foregroundAttr = com.google.android.material.R.attr.colorOnSecondaryContainer;
        }
        int background = resolveThemeColor(backgroundAttr);
        int foreground = resolveThemeColor(foregroundAttr);
        root.setBackgroundColor(background);
        nameText.setTextColor(foreground);
        timeText.setTextColor(foreground);
        statusText.setTextColor(foreground);
        counterText.setTextColor(foreground);
        replyButton.setTextColor(foreground);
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
            segment.setBackgroundResource(R.drawable.status_progress_fill);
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
        if (currentIndex < statuses.size() - 1) {
            currentIndex++;
            showStatus();
        } else {
            finish();
        }
    }

    private void previousStatus() {
        if (currentIndex > 0) {
            currentIndex--;
            showStatus();
        }
    }

    private void replyInChat() {
        StatusItem item = statuses.get(currentIndex);
        UserModel other = new UserModel();
        other.setUserId(ownerId);
        other.setUsername(ownerName);
        Intent intent = new Intent(this, ChatActivity.class);
        AndroidUtil.passUserModelAsIntent(intent, other);
        intent.putExtra(ChatActivity.EXTRA_CHATROOM_ID, chatroomId);
        intent.putExtra(ChatActivity.EXTRA_STATUS_REPLY,
                getString(R.string.status_reply_prefix, item.getText()));
        startActivity(intent);
        finish();
    }

    private void confirmDelete() {
        StatusItem item = statuses.get(currentIndex);
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_chat_title)
                .setMessage(R.string.delete_message_message)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        repository.deleteStatus(item.getStatusId())
                                .addOnSuccessListener(v -> {
                                    statuses.remove(currentIndex);
                                    AndroidUtil.showToast(this, R.string.status_deleted);
                                    if (statuses.isEmpty()) {
                                        finish();
                                        return;
                                    }
                                    currentIndex = Math.min(currentIndex, statuses.size() - 1);
                                    buildProgress(statuses.size());
                                    showStatus();
                                })
                                .addOnFailureListener(e -> {
                                    Log.e(TAG, "Failed to delete status: " + e.getMessage());
                                    AndroidUtil.showToast(this, R.string.status_failed_delete);
                                }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    protected void onDestroy() {
        cancelProgress();
        super.onDestroy();
    }
}
