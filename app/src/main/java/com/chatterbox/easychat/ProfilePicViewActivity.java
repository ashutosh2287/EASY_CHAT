package com.chatterbox.easychat;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.chatterbox.easychat.utils.AvatarResolver;
import com.chatterbox.easychat.utils.Motion;
import com.chatterbox.easychat.utils.MotionTokens;
import com.google.android.material.appbar.MaterialToolbar;

public class ProfilePicViewActivity extends BaseActivity {

    private ImageView fullProfilePic;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile_pic_view);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        fullProfilePic = findViewById(R.id.full_profile_pic);
        progressBar = findViewById(R.id.profile_pic_progress);

        if (Motion.enabled(this)) {
            fullProfilePic.setTransitionName("profilePic");
        }

        String uid = getIntent().getStringExtra("uid");
        String imageUrl = getIntent().getStringExtra("imgUrl");
        progressBar.setVisibility(View.VISIBLE);
        if (uid != null && !uid.isEmpty()) {
            AvatarResolver.load(fullProfilePic, uid, R.drawable.default_profile_pic, 1024);
            progressBar.setVisibility(View.GONE);
            return;
        }
        Glide.with(this)
                .load(imageUrl)
                .placeholder(R.drawable.default_profile_pic)
                .error(R.drawable.default_profile_pic)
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
                .into(fullProfilePic);
    }
}
