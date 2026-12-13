package com.chatterbox.easychat;

import android.content.ContentValues;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.MenuItem;
import android.view.View;
import android.widget.ProgressBar;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.FutureTarget;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.chatterbox.easychat.utils.ChatImageUrlResolver;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.google.android.material.appbar.MaterialToolbar;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full-screen image viewer with pinch zoom, MediaStore save, and system share. */
public class ImageViewerActivity extends BaseActivity {

    public static final String EXTRA_STORAGE_PATH = "storagePath";
    public static final String EXTRA_LOCAL_URI = "localUri";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private ZoomableImageView imageView;
    private ProgressBar progressBar;
    private String storagePath;
    private String localUri;
    private String resolvedUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_image_viewer);

        storagePath = getIntent().getStringExtra(EXTRA_STORAGE_PATH);
        localUri = getIntent().getStringExtra(EXTRA_LOCAL_URI);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(getString(R.string.chat_image));
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setOnMenuItemClickListener(this::onMenuClick);

        imageView = findViewById(R.id.full_chat_image);
        progressBar = findViewById(R.id.image_viewer_progress);
        progressBar.setVisibility(View.VISIBLE);

        if (localUri != null && !localUri.isEmpty()) {
            load(Uri.parse(localUri));
        } else if (storagePath != null && !storagePath.isEmpty()) {
            ChatImageUrlResolver.resolve(storagePath, new ChatImageUrlResolver.Callback() {
                @Override
                public void onUrl(String url) {
                    resolvedUrl = url;
                    load(url);
                }

                @Override
                public void onError(Exception error) {
                    progressBar.setVisibility(View.GONE);
                    AndroidUtil.showToast(ImageViewerActivity.this, R.string.failed_get_image_url);
                }
            });
        } else {
            progressBar.setVisibility(View.GONE);
        }
    }

    private void load(Object model) {
        Glide.with(this)
                .load(model)
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                               Target<Drawable> target, boolean isFirstResource) {
                        progressBar.setVisibility(View.GONE);
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(Drawable resource, Object model,
                                                   Target<Drawable> target, DataSource dataSource,
                                                   boolean isFirstResource) {
                        progressBar.setVisibility(View.GONE);
                        return false;
                    }
                })
                .error(R.drawable.ic_image_placeholder)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .skipMemoryCache(true)
                .into(imageView);
    }

    private boolean onMenuClick(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_share_image) {
            prepareImage(true);
            return true;
        }
        if (id == R.id.action_save_image) {
            prepareImage(false);
            return true;
        }
        return false;
    }

    private void prepareImage(boolean share) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            AndroidUtil.showToast(this, R.string.image_unsupported);
            return;
        }
        Object model = localUri != null && !localUri.isEmpty() ? Uri.parse(localUri) : resolvedUrl;
        if (model == null) {
            AndroidUtil.showToast(this, R.string.failed_get_image_url);
            return;
        }
        progressBar.setVisibility(View.VISIBLE);
        FutureTarget<byte[]> target = Glide.with(this).as(byte[].class).load(model).submit();
        executor.execute(() -> {
            try {
                byte[] bytes = target.get();
                Uri saved = saveToMediaStore(bytes);
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    if (share) {
                        share(saved);
                    } else {
                        AndroidUtil.showToast(this, R.string.image_saved);
                    }
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    AndroidUtil.showToast(this, R.string.image_prepare_failed);
                });
            } finally {
                runOnUiThread(() -> Glide.with(this).clear(target));
            }
        });
    }

    private Uri saveToMediaStore(byte[] bytes) throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName());
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/EasyChat");
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new IOException("MediaStore insert failed");
        }
        try (OutputStream output = getContentResolver().openOutputStream(uri)) {
            if (output == null) {
                throw new IOException("MediaStore output failed");
            }
            output.write(bytes);
        }
        values.clear();
        values.put(MediaStore.Images.Media.IS_PENDING, 0);
        getContentResolver().update(uri, values, null, null);
        return uri;
    }

    private void share(Uri uri) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("image/jpeg");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(android.content.ClipData.newUri(getContentResolver(), "Photo", uri));
        startActivity(Intent.createChooser(intent, getString(R.string.share_image)));
    }

    private String fileName() {
        String name = storagePath == null ? "" : storagePath;
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        if (!name.toLowerCase().endsWith(".jpg")) {
            name = "EasyChat.jpg";
        }
        return new File(name).getName();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
