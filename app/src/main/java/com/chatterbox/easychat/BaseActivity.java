package com.chatterbox.easychat;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/** Activities extend this so appearance preferences are applied on every cold start. */
public abstract class BaseActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.applyNightMode(this);
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
    }

    /** Re-creates this activity after an appearance preference changes. */
    public void applyThemeChange() {
        recreate();
    }
}
