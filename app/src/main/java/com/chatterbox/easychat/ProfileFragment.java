package com.chatterbox.easychat;

import android.app.Activity;
import android.content.Intent;
import android.util.Log;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;
import java.util.Objects;

public class ProfileFragment extends Fragment {

    private static final String TAG = "ProfileFragment";

    ImageView profilePic;
    View avatarEditBadge;
    TextView usernameDisplay;
    TextView phoneDisplay;
    EditText usernameInputEdit;
    EditText phoneInputEdit;
    Button updateProfileBtn;
    ProgressBar progressBar;
    View logoutBtn;
    MaterialButton previewToggleBtn;

    boolean notifyPreview = true;
    UserModel currentUserModel;
    UserRepository userRepository;
    AuthRepository authRepository;

    private ActivityResultLauncher<Intent> imagePickerLauncher;

    public ProfileFragment() {
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);
        usernameDisplay = view.findViewById(R.id.profile_username);
        phoneDisplay = view.findViewById(R.id.profile_phone);
        profilePic = view.findViewById(R.id.profile_image_view);
        avatarEditBadge = view.findViewById(R.id.avatar_edit_badge);
        // Only look for editable fields if they exist (safety)
        // Remove any nonexistent ID lookups if they were added

        updateProfileBtn = view.findViewById(R.id.profile_update_btn);
        progressBar = view.findViewById(R.id.profile_progress_bar);
        logoutBtn = view.findViewById(R.id.logout_btn);
        View notificationSettingsBtn = view.findViewById(R.id.notification_settings_btn);
        previewToggleBtn = view.findViewById(R.id.preview_toggle_btn);
        userRepository = new UserRepository();
        authRepository = new AuthRepository();

        getUserData();

        updateProfileBtn.setOnClickListener((v -> {
            updateBtnClick();
        }));

        logoutBtn.setOnClickListener((v) -> {
            if (userRepository.getCurrentUserId() == null) {
                finishLogout();
                return;
            }
            // Clear the push token while still authenticated, then sign out.
            userRepository.clearFcmToken(task -> finishLogout());
        });
        notificationSettingsBtn.setOnClickListener(v -> openNotificationSettings());
        previewToggleBtn.setOnClickListener(v -> toggleNotifyPreview());
        updatePreviewButton();

        // Theme toggle: cycle system -> light -> dark
        MaterialButton themeToggleBtn = view.findViewById(R.id.theme_toggle_btn);
        themeToggleBtn.setOnClickListener(v -> setNextTheme());
        updateThemeButtonText(view);
        setupAccentSwatches(view);

        // Initialize image picker launcher
        imagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri selectedImageUri = result.getData().getData();
                        if (selectedImageUri != null) {
                            uploadProfilePicToFirebase(selectedImageUri);
                        }
                    }
                });

        View.OnClickListener pickImage = v -> openImagePicker();
        profilePic.setOnClickListener(pickImage);
        avatarEditBadge.setOnClickListener(pickImage);

        return view;
    }

    private void finishLogout() {
        authRepository.logout();
        Intent intent = new Intent(getContext(), SplashActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }

    private void openNotificationSettings() {
        if (getContext() == null) {
            return;
        }
        Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().getPackageName());
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException ignored) {
            Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + requireContext().getPackageName()));
            startActivity(details);
        }
    }

    private void toggleNotifyPreview() {
        boolean next = !notifyPreview;
        notifyPreview = next;
        updatePreviewButton();
        userRepository.updateNotifyPreview(next, task -> {
            if (!task.isSuccessful()) {
                notifyPreview = !next;
                updatePreviewButton();
                AndroidUtil.showToast(getContext(), R.string.preview_failed);
                return;
            }
            AndroidUtil.showToast(getContext(), R.string.preview_updated);
        });
    }

    private void updatePreviewButton() {
        if (previewToggleBtn != null) {
            previewToggleBtn.setText(notifyPreview ? R.string.preview_on : R.string.preview_off);
        }
    }

    private void openImagePicker() {
        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("image/*");
        imagePickerLauncher.launch(intent);
    }

    private void uploadProfilePicToFirebase(Uri imageUri) {
        if (currentUserModel == null || currentUserModel.getUserId() == null) {
            AndroidUtil.showToast(getContext(), R.string.profile_not_loaded);
            return;
        }
        setInProgress(true);

        // Get a reference to Firebase Storage
        StorageReference storageReference = FirebaseStorage.getInstance().getReference();
        StorageReference profilePicRef = storageReference.child("profilePics/" + currentUserModel.getUserId() + ".jpg");

        // Upload the image
        profilePicRef.putFile(imageUri).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                profilePicRef.getDownloadUrl().addOnCompleteListener(downloadUrlTask -> {
                    if (downloadUrlTask.isSuccessful() && downloadUrlTask.getResult() != null) {
                        String imageUrl = downloadUrlTask.getResult().toString();
                        updateProfilePictureInFirestore(imageUrl);
                    } else {
                        AndroidUtil.showToast(getContext(), R.string.failed_get_image_url);
                        setInProgress(false);
                    }
                });
            } else {
                AndroidUtil.showToast(getContext(), R.string.image_upload_failed);
                setInProgress(false);
            }
        });
    }

    private void updateProfilePictureInFirestore(String imageUrl) {
        currentUserModel.setProfilePic(imageUrl);
        currentUserModel.updateProfilePictureInFirestore(getContext(), imageUrl, userRepository, task -> {
            setInProgress(false);
            if (task.isSuccessful()) {
                AndroidUtil.showToast(getContext(), R.string.profile_pic_updated);
            } else {
                AndroidUtil.showToast(getContext(), R.string.failed_update_profile_pic);
            }
        });
    }

    void updateBtnClick() {
        if (currentUserModel == null) {
            AndroidUtil.showToast(getContext(), R.string.profile_not_loaded);
            return;
        }
        String newUsername = usernameInputEdit != null ? usernameInputEdit.getText().toString().trim() : 
                            (usernameDisplay != null ? usernameDisplay.getText().toString().trim() : "");
        if (newUsername.isEmpty() || newUsername.length() < 3) {
            if (usernameInputEdit != null) {
                usernameInputEdit.setError(getString(R.string.username_min_length));
            }
            return;
        }
        currentUserModel.setUsername(newUsername);
        setInProgress(true);
        updateToFirestore();
    }

    void updateToFirestore() {
        // Legacy accounts still carry a public `phone` field. The repository moves
        // that value to the owner-only subdocument in the same batch as the username
        // write, otherwise the rules reject the whole update.
        String legacyPublicPhone = currentUserModel != null ? currentUserModel.getPhone() : null;
        String newUsername = currentUserModel.getUsername();
        userRepository.updateUsername(newUsername, legacyPublicPhone, task -> {
            setInProgress(false);
            if (task.isSuccessful()) {
                currentUserModel.setPhone(null);
                if (usernameDisplay != null) {
                    usernameDisplay.setText(newUsername);
                }
                AndroidUtil.showToast(getContext(), R.string.updated_successfully);
            } else {
                showUpdateFailure(task.getException());
            }
        });
    }

    private void showUpdateFailure(Exception exception) {
        UserRepository.UpdateFailureKind kind = UserRepository.classifyFailure(exception);
        int messageId;
        switch (kind) {
            case PERMISSION_DENIED:
                messageId = R.string.update_failed_permission;
                break;
            case UNAUTHENTICATED:
                messageId = R.string.session_expired;
                break;
            case UNAVAILABLE:
                messageId = R.string.update_failed_network;
                break;
            default:
                messageId = R.string.update_failed;
                break;
        }
        Log.e(TAG, "Username update failed: " + UserRepository.describeFailure(exception), exception);
        AndroidUtil.showToast(getContext(), messageId);
    }

    void getUserData() {
        setInProgress(true);
        if (userRepository.getCurrentUserDetails() == null) {
            setInProgress(false);
            return;
        }
        userRepository.getCurrentUserDetails().get().addOnCompleteListener(task -> {
            setInProgress(false);
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                AndroidUtil.showToast(getContext(), R.string.failed_load_user_data);
                return;
            }
            DocumentSnapshot snapshot = task.getResult();
            currentUserModel = snapshot.toObject(UserModel.class);
            notifyPreview = !Boolean.FALSE.equals(snapshot.getBoolean("notifyPreview"));
            updatePreviewButton();
            if (currentUserModel == null) {
                AndroidUtil.showToast(getContext(), R.string.failed_load_user_data);
                return;
            }
            if (currentUserModel != null) {
                if (usernameDisplay != null) {
                    usernameDisplay.setText(currentUserModel.getUsername());
                }
                if (phoneDisplay != null) {
                    phoneDisplay.setText(currentUserModel.getPhone());
                }
                // Fetch the owner-only phone number (users/{uid}/private_data/phone)
                String ownerUid = currentUserModel.getUserId();
                if (ownerUid != null) {
                    userRepository.getOwnerPhone(ownerUid, phoneTask -> {
                        if (phoneTask.isSuccessful() && phoneTask.getResult() != null
                                && phoneTask.getResult().exists() && phoneDisplay != null) {
                            String phone = phoneTask.getResult().getString("phone");
                            if (phone != null) {
                                phoneDisplay.setText(phone);
                            }
                        }
                    });
                }
                if (usernameInputEdit != null) {
                    usernameInputEdit.setText(currentUserModel.getUsername());
                }
                if (phoneInputEdit != null) {
                    phoneInputEdit.setText(currentUserModel.getPhone());
                    phoneInputEdit.setEnabled(false);
                }

                // Load profile picture from Firestore or use default
                String profilePicUrl = currentUserModel.getProfilePic();
                if (profilePicUrl != null && !profilePicUrl.isEmpty() && getContext() != null) {
                    Glide.with(getContext())
                            .load(profilePicUrl)
                            .placeholder(R.drawable.ic_person_placeholder)
                            .error(R.drawable.ic_person_placeholder)
                            .into(profilePic);
                } else if (getContext() != null) {
                    profilePic.setImageResource(R.drawable.ic_person_placeholder);
                }
            }
        });
    }

    void setInProgress(boolean inProgress) {
        if (inProgress) {
            progressBar.setVisibility(View.VISIBLE);
            updateProfileBtn.setVisibility(View.GONE);
        } else {
            progressBar.setVisibility(View.GONE);
            updateProfileBtn.setVisibility(View.VISIBLE);
        }
    }

    // ---------------- Appearance ----------------

    /** Cycles the theme: system -> light -> dark -> system. */
    void setNextTheme() {
        if (getContext() == null) {
            return;
        }
        String current = ThemeManager.getThemeMode(requireContext());
        String next;
        if (ThemeManager.THEME_SYSTEM.equals(current)) {
            next = ThemeManager.THEME_LIGHT;
        } else if (ThemeManager.THEME_LIGHT.equals(current)) {
            next = ThemeManager.THEME_DARK;
        } else {
            next = ThemeManager.THEME_SYSTEM;
        }
        ThemeManager.setThemeMode(requireContext(), next);
        updateThemeButtonText(getView());
        if (getActivity() != null) {
            getActivity().recreate();
        }
    }

    void updateThemeButtonText(View view) {
        if (view == null || getContext() == null) {
            return;
        }
        MaterialButton btn = view.findViewById(R.id.theme_toggle_btn);
        if (btn == null) {
            return;
        }
        String mode = ThemeManager.getThemeMode(requireContext());
        int textId = R.string.theme_system;
        if (ThemeManager.THEME_LIGHT.equals(mode)) {
            textId = R.string.theme_light;
        } else if (ThemeManager.THEME_DARK.equals(mode)) {
            textId = R.string.theme_dark;
        }
        btn.setText(textId);
    }

    /** Builds the six in-app accent swatches from ThemeManager's palette table. */
    private void setupAccentSwatches(View view) {
        LinearLayout container = view.findViewById(R.id.accent_swatches);
        if (container == null || getContext() == null) {
            return;
        }
        container.removeAllViews();

        String[] accents = ThemeManager.accents();
        int[] swatchColors = ThemeManager.swatchColors();
        int selected = ThemeManager.indexOf(ThemeManager.getAccent(requireContext()));
        float density = getResources().getDisplayMetrics().density;
        int size = Math.round(32 * density);
        int marginEnd = Math.round(6 * density);

        android.content.res.TypedArray onPrimaryAttrs = requireContext()
                .obtainStyledAttributes(new int[]{com.google.android.material.R.attr.colorOnPrimary});
        int onPrimary = onPrimaryAttrs.getColor(0, android.graphics.Color.WHITE);
        onPrimaryAttrs.recycle();
        int onSurface = ContextCompat.getColor(requireContext(), R.color.colorOnSurface);
        int outline = ContextCompat.getColor(requireContext(), R.color.colorOutlineVariant);

        for (int i = 0; i < accents.length; i++) {
            final int index = i;
            MaterialButton swatch = new MaterialButton(requireContext());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.setMargins(0, 0, marginEnd, 0);
            swatch.setLayoutParams(params);
            swatch.setCornerRadius(size / 2);
            swatch.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), swatchColors[i])));
            swatch.setStrokeWidth(Math.round((i == selected ? 3 : 1) * density));
            swatch.setStrokeColor(ColorStateList.valueOf(i == selected ? onSurface : outline));
            swatch.setMinimumWidth(0);
            swatch.setMinWidth(0);
            swatch.setMinimumHeight(0);
            swatch.setMinHeight(0);
            swatch.setPadding(0, 0, 0, 0);
            swatch.setContentDescription(getString(ThemeManager.labelFor(i)));
            swatch.setTooltipText(getString(ThemeManager.labelFor(i)));
            if (i == selected) {
                swatch.setIconResource(R.drawable.ic_check);
                swatch.setIconTint(ColorStateList.valueOf(onPrimary));
                swatch.setIconSize(Math.round(18 * density));
            }
            swatch.setOnClickListener(v -> {
                ThemeManager.setAccent(requireContext(), accents[index]);
                if (getActivity() != null) {
                    getActivity().recreate();
                }
            });
            container.addView(swatch);
        }
    }

    public void loadOtherUserProfile(String userId) {
        // Fetch user details from Firestore using the user's ID
        userRepository.getUserReference(userId)
                .get()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful() && task.getResult() != null) {
                        UserModel user = task.getResult().toObject(UserModel.class);
                        if (user != null) {
                            // Get the profile picture URL
                            String profilePicUrl = user.getProfilePic();

                            // Load it using Glide into the ImageView
                            Glide.with(requireContext())
                                    .load(profilePicUrl)  // URL of the profile pic
                                    .placeholder(R.drawable.ic_person_placeholder)
                                    .error(R.drawable.ic_person_placeholder)
                                    .into(profilePic);  // ImageView where you want to display the profile pic
                        }
                    } else {
                        AndroidUtil.showToast(getContext(), R.string.failed_load_user_data);
                    }
                });
    }
}
