package com.chatterbox.easychat;

import android.os.Bundle;

import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.appbar.MaterialToolbar;

/** Dedicated settings screen; reuses ProfileFragment so callbacks and keys stay unchanged. */
public class SettingsActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        if (savedInstanceState == null) {
            ProfileFragment fragment = new ProfileFragment();
            Bundle args = new Bundle();
            args.putBoolean(ProfileFragment.ARG_SETTINGS_MODE, true);
            fragment.setArguments(args);
            FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
            transaction.replace(R.id.settings_frame_layout, fragment);
            transaction.commit();
        }
    }
}
