package com.chatterbox.easychat;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.chatterbox.easychat.model.PrivacySettings;
import com.chatterbox.easychat.repository.PrivacySettingsRepository;
import com.chatterbox.easychat.repository.StatusRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AppLockState;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Compact privacy settings screen; every change is written straight to Firestore. */
public class PrivacyActivity extends BaseActivity {

    private final PrivacySettingsRepository repository = new PrivacySettingsRepository();
    private PrivacySettings settings = PrivacySettings.defaults();
    private boolean rendering = true;

    private TextView lastSeenValue;
    private TextView photoValue;
    private TextView statusValue;
    private TextView addToGroupsValue;
    private TextView usernameValue;
    private Switch readReceiptsSwitch;
    private Switch notifyPreviewSwitch;
    private Switch linkPreviewsSwitch;
    private Switch appLockSwitch;
    private Switch screenPrivacySwitch;
    private TextView appLockDelayValue;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_privacy);
        setTitle(R.string.privacy);

        lastSeenValue = findViewById(R.id.last_seen_value);
        photoValue = findViewById(R.id.profile_photo_value);
        statusValue = findViewById(R.id.status_value);
        addToGroupsValue = findViewById(R.id.add_to_groups_value);
        usernameValue = findViewById(R.id.find_by_username_value);
        readReceiptsSwitch = findViewById(R.id.read_receipts_switch);
        notifyPreviewSwitch = findViewById(R.id.notify_preview_switch);
        linkPreviewsSwitch = findViewById(R.id.link_previews_switch);
        appLockSwitch = findViewById(R.id.app_lock_switch);
        screenPrivacySwitch = findViewById(R.id.app_lock_screen_privacy_switch);
        appLockDelayValue = findViewById(R.id.app_lock_delay_value);
        progress = findViewById(R.id.privacy_progress);

        findViewById(R.id.last_seen_row).setOnClickListener(v ->
                showPicker(R.string.privacy_last_seen, audienceValues(), audienceLabels(),
                        settings.getLastSeen(), value -> {
                            settings.setLastSeen(value);
                            save();
                        }));
        findViewById(R.id.profile_photo_row).setOnClickListener(v ->
                showPicker(R.string.privacy_profile_photo, audienceValues(), audienceLabels(),
                        settings.getProfilePhoto(), value -> {
                            settings.setProfilePhoto(value);
                            save();
                        }));
        findViewById(R.id.status_row).setOnClickListener(v ->
                showPicker(R.string.privacy_status,
                        new String[]{PrivacySettings.CONTACTS, PrivacySettings.SELECTED,
                                PrivacySettings.EXCEPT},
                        new String[]{label(PrivacySettings.CONTACTS), label(PrivacySettings.SELECTED),
                                label(PrivacySettings.EXCEPT)},
                        settings.getStatus(), value -> {
                            settings.setStatus(value);
                            if (PrivacySettings.SELECTED.equals(value)
                                    || PrivacySettings.EXCEPT.equals(value)) {
                                showUidEditor();
                            } else {
                                save();
                            }
                        }));
        findViewById(R.id.add_to_groups_row).setOnClickListener(v ->
                showPicker(R.string.privacy_add_to_groups,
                        new String[]{PrivacySettings.EVERYONE, PrivacySettings.CONTACTS},
                        new String[]{label(PrivacySettings.EVERYONE), label(PrivacySettings.CONTACTS)},
                        settings.getAddToGroups(), value -> {
                            settings.setAddToGroups(value);
                            save();
                        }));
        findViewById(R.id.find_by_username_row).setOnClickListener(v ->
                showPicker(R.string.privacy_find_by_username,
                        new String[]{PrivacySettings.EVERYONE, PrivacySettings.NOBODY},
                        new String[]{label(PrivacySettings.EVERYONE), label(PrivacySettings.NOBODY)},
                        settings.getFindByUsername(), value -> {
                            settings.setFindByUsername(value);
                            save();
                        }));

        readReceiptsSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) {
                settings.setReadReceipts(checked);
                save();
            }
        });
        notifyPreviewSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) {
                settings.setNotifyPreview(checked);
                save();
            }
        });
        linkPreviewsSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) {
                settings.setLinkPreviews(checked);
                save();
            }
        });

        appLockSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (rendering) {
                return;
            }
            if (checked && !deviceHasScreenLock()) {
                appLockSwitch.setChecked(false);
                showScreenLockRequired();
                return;
            }
            AppLockState.setEnabled(this, checked);
            renderLock();
        });
        screenPrivacySwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) {
                AppLockState.setScreenPrivacy(this, checked);
            }
        });
        findViewById(R.id.app_lock_delay_row).setOnClickListener(v -> {
            if (!AppLockState.isEnabled(this)) {
                return;
            }
            String[] values = {String.valueOf(AppLockState.IMMEDIATE),
                    String.valueOf(AppLockState.ONE_MINUTE),
                    String.valueOf(AppLockState.FIVE_MINUTES)};
            String[] labels = {getString(R.string.app_lock_immediately),
                    getString(R.string.app_lock_one_minute),
                    getString(R.string.app_lock_five_minutes)};
            showPicker(R.string.app_lock_delay, values, labels,
                    String.valueOf(AppLockState.delayMs(this)),
                    value -> {
                        AppLockState.setDelayMs(this, Long.parseLong(value));
                        renderLock();
                    });
        });

        render();
        renderLock();
        repository.getMine().addOnSuccessListener(loaded -> {
            settings = loaded;
            render();
        });
    }

    private String[] audienceValues() {
        return new String[]{PrivacySettings.EVERYONE, PrivacySettings.CONTACTS, PrivacySettings.NOBODY};
    }

    private String[] audienceLabels() {
        return new String[]{label(PrivacySettings.EVERYONE), label(PrivacySettings.CONTACTS),
                label(PrivacySettings.NOBODY)};
    }

    private String label(String value) {
        switch (value) {
            case PrivacySettings.EVERYONE: return getString(R.string.privacy_value_everyone);
            case PrivacySettings.CONTACTS: return getString(R.string.privacy_value_contacts);
            case PrivacySettings.NOBODY: return getString(R.string.privacy_value_nobody);
            case PrivacySettings.SELECTED: return getString(R.string.privacy_value_selected);
            case PrivacySettings.EXCEPT: return getString(R.string.privacy_value_except);
            default: return value;
        }
    }

    private void render() {
        rendering = true;
        lastSeenValue.setText(label(settings.getLastSeen()));
        photoValue.setText(label(settings.getProfilePhoto()));
        statusValue.setText(label(settings.getStatus()));
        addToGroupsValue.setText(label(settings.getAddToGroups()));
        usernameValue.setText(label(settings.getFindByUsername()));
        readReceiptsSwitch.setChecked(settings.isReadReceipts());
        notifyPreviewSwitch.setChecked(settings.isNotifyPreview());
        linkPreviewsSwitch.setChecked(settings.isLinkPreviews());
        rendering = false;
    }

    private void renderLock() {
        rendering = true;
        boolean enabled = AppLockState.isEnabled(this);
        appLockSwitch.setChecked(enabled);
        screenPrivacySwitch.setChecked(AppLockState.isScreenPrivacy(this));
        findViewById(R.id.app_lock_delay_row).setVisibility(enabled ? View.VISIBLE : View.GONE);
        appLockDelayValue.setText(delayLabel(AppLockState.delayMs(this)));
        rendering = false;
    }

    private String delayLabel(long delayMs) {
        if (delayMs == AppLockState.IMMEDIATE) {
            return getString(R.string.app_lock_immediately);
        }
        if (delayMs == AppLockState.FIVE_MINUTES) {
            return getString(R.string.app_lock_five_minutes);
        }
        return getString(R.string.app_lock_one_minute);
    }

    private boolean deviceHasScreenLock() {
        KeyguardManager keyguard = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        return keyguard != null && keyguard.isDeviceSecure();
    }

    private void showScreenLockRequired() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.app_lock_no_screen_lock_title)
                .setMessage(R.string.app_lock_no_screen_lock_message)
                .setPositiveButton(R.string.app_lock_open_settings,
                        (dialog, which) -> startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void save() {
        progress.setVisibility(View.VISIBLE);
        repository.saveMine(settings).addOnCompleteListener(task -> {
            progress.setVisibility(View.GONE);
            if (task.isSuccessful()) {
                syncPublicFlags();
            }
            Toast.makeText(this, task.isSuccessful() ? R.string.privacy_saved : R.string.privacy_failed,
                    Toast.LENGTH_SHORT).show();
        });
    }

    /** Keeps search discoverability and avatar access in step with the settings doc. */
    private void syncPublicFlags() {
        String uid = repository.currentUserId();
        if (uid == null) {
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("users").document(uid)
                .update("usernameDiscoverable", settings.isUsernameDiscoverable());
        new StatusRepository().chatContacts().addOnCompleteListener(task -> {
            List<String> allowed = new ArrayList<>();
            if (task.isSuccessful() && task.getResult() != null) {
                for (StatusRepository.Contact contact : task.getResult()) {
                    if (allowed.size() >= UserRepository.MAX_AVATAR_ALLOWED_UIDS) {
                        break;
                    }
                    allowed.add(contact.userId);
                }
            }
            Map<String, Object> access = new HashMap<>();
            access.put("audience", settings.getProfilePhoto());
            access.put("allowedUids", allowed);
            access.put("updatedAt", FieldValue.serverTimestamp());
            db.collection("avatarAccess").document(uid + ".jpg").update(access);
        });
    }

    private interface PickerCallback {
        void onPick(String value);
    }

    private void showPicker(int titleRes, String[] values, String[] labels, String current,
                            PickerCallback callback) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        dialog.getWindow().setWindowAnimations(R.style.DialogAnimation_EasyChat);
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_single_choice, labels));
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                checked = i;
                break;
            }
        }
        list.setItemChecked(checked, true);
        list.setOnItemClickListener((parent, view, position, id) -> {
            callback.onPick(values[position]);
            dialog.dismiss();
        });
        dialog.setTitle(titleRes);
        dialog.setContentView(list);
        dialog.show();
    }

    private void showUidEditor() {
        EditText input = new EditText(this);
        input.setHint(R.string.privacy_selected_hint);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = getResources().getDimensionPixelSize(R.dimen.spacing_4);
        content.setPadding(padding, padding, padding, padding);
        content.addView(input);
        new AlertDialog.Builder(this)
                .setTitle(R.string.privacy_selected_title)
                .setMessage(getString(R.string.privacy_selected_count, settings.getStatusUids().size()))
                .setView(content)
                .setPositiveButton(R.string.privacy_selected_add, (dialog, which) -> {
                    String uid = input.getText().toString().trim();
                    if (!uid.isEmpty() && settings.getStatusUids().size() < PrivacySettings.MAX_STATUS_UIDS) {
                        List<String> next = new ArrayList<>(settings.getStatusUids());
                        if (!next.contains(uid)) {
                            next.add(uid);
                            settings.setStatusUids(next);
                        }
                    }
                    save();
                })
                .setNeutralButton(R.string.clear, (dialog, which) -> {
                    settings.setStatusUids(new ArrayList<>());
                    save();
                })
                .setNegativeButton(R.string.cancel, (dialog, which) -> save())
                .show();
    }
}
