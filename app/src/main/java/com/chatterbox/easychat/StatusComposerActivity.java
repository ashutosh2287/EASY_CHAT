package com.chatterbox.easychat;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import com.chatterbox.easychat.model.StatusItem;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.StatusRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.ChatImageCompressor;
import com.chatterbox.easychat.utils.ChatImageUploader;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full-screen status composer: photo (with caption) or text with background tokens. */
public class StatusComposerActivity extends BaseActivity {

    private static final String MODE_PHOTO = "photo";
    private static final String MODE_TEXT = "text";

    private final ExecutorService compressor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final StatusRepository repository = new StatusRepository();
    private final ChatImageUploader uploader = new ChatImageUploader();

    private ActivityResultLauncher<PickVisualMediaRequest> pickImageLauncher;

    private String mode = MODE_PHOTO;
    private String statusId;
    private Uri selectedImageUri;
    private ChatImageCompressor.Result compressionResult;
    private boolean uploading = false;

    private ImageView imagePreview;
    private View scrim;
    private TextInputLayout captionLayout;
    private TextInputEditText captionInput;
    private RadioGroup modeGroup;
    private RadioGroup backgroundGroup;
    private TextInputLayout textLayout;
    private TextInputEditText textInput;
    private ImageButton cancelButton;
    private MaterialButton sendButton;
    private ProgressBar uploadProgress;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_status_composer);

        imagePreview = findViewById(R.id.status_composer_image_preview);
        scrim = findViewById(R.id.status_composer_scrim);
        captionLayout = findViewById(R.id.status_composer_caption_layout);
        captionInput = findViewById(R.id.status_composer_caption_input);
        modeGroup = findViewById(R.id.status_composer_mode_group);
        backgroundGroup = findViewById(R.id.status_composer_background_group);
        textLayout = findViewById(R.id.status_composer_text_layout);
        textInput = findViewById(R.id.status_composer_text_input);
        cancelButton = findViewById(R.id.status_composer_cancel_button);
        sendButton = findViewById(R.id.status_composer_send_button);
        uploadProgress = findViewById(R.id.status_composer_upload_progress);

        pickImageLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null && !isDestroyed()) {
                        selectedImageUri = uri;
                        imagePreview.setImageURI(uri);
                        imagePreview.setVisibility(View.VISIBLE);
                        scrim.setVisibility(View.VISIBLE);
                        captionLayout.setVisibility(View.VISIBLE);
                    }
                });

        modeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.status_composer_mode_photo) {
                mode = MODE_PHOTO;
                showPhotoMode();
            } else {
                mode = MODE_TEXT;
                showTextMode();
            }
        });

        cancelButton.setOnClickListener(v -> {
            if (uploading) {
                uploader.cancel("statusMedia/" + authUserId() + "/" + statusId + ".jpg");
                setUploading(false);
            } else {
                finish();
            }
        });

        sendButton.setOnClickListener(v -> postStatus());

        showPhotoMode();
    }

    private void showPhotoMode() {
        imagePreview.setVisibility(View.VISIBLE);
        scrim.setVisibility(View.VISIBLE);
        captionLayout.setVisibility(View.VISIBLE);
        textLayout.setVisibility(View.GONE);
        backgroundGroup.setVisibility(View.GONE);
        if (selectedImageUri != null) {
            imagePreview.setImageURI(selectedImageUri);
        }
    }

    private void showTextMode() {
        imagePreview.setVisibility(View.GONE);
        scrim.setVisibility(View.GONE);
        captionLayout.setVisibility(View.GONE);
        textLayout.setVisibility(View.VISIBLE);
        backgroundGroup.setVisibility(View.VISIBLE);
    }

    private void postStatus() {
        if (uploading) {
            return;
        }
        String ownerId = authUserId();
        if (ownerId == null) {
            Toast.makeText(this, R.string.unable_open_chat, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        if (MODE_PHOTO.equals(mode)) {
            postPhotoStatus(ownerId);
        } else {
            postTextStatus(ownerId);
        }
    }

    private void postTextStatus(String ownerId) {
        String text = textInput.getText() == null ? "" : textInput.getText().toString();
        if (!StatusItem.isValidText(text)) {
            textLayout.setError(getString(R.string.status_invalid));
            return;
        }
        textLayout.setError(null);

        statusId = java.util.UUID.randomUUID().toString();
        setUploading(true);

        long now = System.currentTimeMillis();
        repository.postStatus(text, selectedBackgroundToken())
                .addOnSuccessListener(reference -> {
                    setUploading(false);
                    setResult(RESULT_OK);
                    finish();
                })
                .addOnFailureListener(e -> {
                    setUploading(false);
                    textLayout.setError(getString(R.string.status_failed_post));
                });
    }

    private void postPhotoStatus(String ownerId) {
        if (selectedImageUri == null) {
            Toast.makeText(this, R.string.status_pick_photo, Toast.LENGTH_SHORT).show();
            return;
        }

        statusId = java.util.UUID.randomUUID().toString();
        setUploading(true);

        compressor.execute(() -> {
            try {
                compressionResult = ChatImageCompressor.compress(this, selectedImageUri);
            } catch (Exception e) {
                main.post(() -> {
                    setUploading(false);
                    Toast.makeText(this, R.string.status_compress_failed, Toast.LENGTH_SHORT).show();
                });
                return;
            }

            String fullPath = "statusMedia/" + ownerId + "/" + statusId + ".jpg";
            String thumbPath = "statusMedia/" + ownerId + "/" + statusId + "_thumb.jpg";

            uploader.upload(fullPath, thumbPath,
                    compressionResult.full, compressionResult.thumbnail,
                    ownerId, "ownerId", new ChatImageUploader.Callback() {
                        @Override
                        public void onProgress(int percent) {
                            final int p = percent;
                            main.post(() -> {
                                sendButton.setText(String.format("%d%%", p));
                            });
                        }

                        @Override
                        public void onSuccess() {
                            main.post(() -> createFirestoreDoc(ownerId, fullPath, thumbPath));
                        }

                        @Override
                        public void onFailure(Exception error) {
                            main.post(() -> {
                                setUploading(false);
                                Toast.makeText(StatusComposerActivity.this,
                                        R.string.status_upload_failed, Toast.LENGTH_SHORT).show();
                            });
                        }
                    });
        });
    }

    private void createFirestoreDoc(String ownerId, String fullPath, String thumbPath) {
        String caption = captionInput.getText() == null ? null
                : captionInput.getText().toString().trim();
        if (caption.isEmpty()) {
            caption = null;
        }

        repository.postStatusImage(statusId, fullPath, thumbPath,
                compressionResult.width, compressionResult.height, caption)
                .addOnSuccessListener(reference -> {
                    setUploading(false);
                    setResult(RESULT_OK);
                    finish();
                })
                .addOnFailureListener(e -> {
                    // Rollback: delete the uploaded files so no orphan media remains.
                    StorageReference storage = FirebaseStorage.getInstance().getReference();
                    storage.child(fullPath).delete();
                    storage.child(thumbPath).delete();
                    main.post(() -> {
                        setUploading(false);
                        Toast.makeText(StatusComposerActivity.this,
                                R.string.status_failed_post, Toast.LENGTH_SHORT).show();
                    });
                });
    }

    private void setUploading(boolean uploading) {
        this.uploading = uploading;
        sendButton.setEnabled(!uploading);
        uploadProgress.setVisibility(uploading ? View.VISIBLE : View.GONE);
        sendButton.setText(uploading ? "0%" : getString(R.string.status_share));
        cancelButton.setEnabled(!uploading);
    }

    private String selectedBackgroundToken() {
        int checked = backgroundGroup.getCheckedRadioButtonId();
        if (checked == R.id.status_composer_bg_primary) {
            return StatusItem.BACKGROUND_PRIMARY_CONTAINER;
        }
        if (checked == R.id.status_composer_bg_secondary) {
            return StatusItem.BACKGROUND_SECONDARY_CONTAINER;
        }
        return StatusItem.BACKGROUND_SURFACE;
    }

    private String authUserId() {
        return new AuthRepository().currentUserId();
    }

    @Override
    protected void onDestroy() {
        compressor.shutdown();
        uploader.cancelAll();
        super.onDestroy();
    }
}
