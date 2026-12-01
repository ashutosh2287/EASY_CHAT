package com.chatterbox.easychat;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.chatterbox.easychat.model.PrivacySettings;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.repository.AuthRepository;
import com.chatterbox.easychat.repository.DeleteAccountRepository;
import com.chatterbox.easychat.repository.InviteRepository;
import com.chatterbox.easychat.repository.PrivacySettingsRepository;
import com.chatterbox.easychat.repository.StatusRepository;
import com.chatterbox.easychat.repository.UserRepository;
import com.chatterbox.easychat.ui.AvatarView;
import com.chatterbox.easychat.utils.AndroidUtil;
import com.chatterbox.easychat.utils.AvatarResolver;
import com.chatterbox.easychat.utils.DeleteAccountErrors;
import com.chatterbox.easychat.utils.InviteLink;
import com.chatterbox.easychat.utils.LegalDocuments;
import com.google.firebase.functions.FirebaseFunctionsException;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ProfileFragment extends Fragment {

    private static final String TAG = "ProfileFragment";

    public static final String ARG_SETTINGS_MODE = "settings_mode";

    AvatarView profilePic;
    View avatarEditBadge;
    TextView usernameDisplay;
    TextView phoneDisplay;
    EditText usernameInputEdit;
    EditText phoneInputEdit;
    Button updateProfileBtn;
    ProgressBar progressBar;
    View logoutBtn;
    View deleteAccountBtn;
    MaterialButton previewToggleBtn;
    MaterialButton linkPreviewToggleBtn;

    boolean notifyPreview = true;
    boolean generateLinkPreviews = true;
    UserModel currentUserModel;
    UserRepository userRepository;
    AuthRepository authRepository;
    DeleteAccountRepository deleteAccountRepository;
    private final PrivacySettingsRepository privacyRepository = new PrivacySettingsRepository();
    private final StatusRepository statusRepository = new StatusRepository();
    private final InviteRepository inviteRepository = new InviteRepository();

    private ActivityResultLauncher<Intent> imagePickerLauncher;

    public ProfileFragment() {
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);
        boolean settingsMode = getArguments() != null
                && getArguments().getBoolean(ARG_SETTINGS_MODE, false);
        View settingsButton = view.findViewById(R.id.settings_btn);
        view.findViewById(R.id.profile_header).setVisibility(settingsMode ? View.GONE : View.VISIBLE);
        settingsButton.setVisibility(settingsMode ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.profile_edit_section).setVisibility(settingsMode ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.settings_content).setVisibility(settingsMode ? View.VISIBLE : View.GONE);
        if (!settingsMode) {
            settingsButton.setOnClickListener(v ->
                    startActivity(new Intent(requireContext(), SettingsActivity.class)));
        }
        usernameDisplay = view.findViewById(R.id.profile_username);
        phoneDisplay = view.findViewById(R.id.profile_phone);
        profilePic = view.findViewById(R.id.profile_image_view);
        avatarEditBadge = view.findViewById(R.id.avatar_edit_badge);
        // Only look for editable fields if they exist (safety)
        // Remove any nonexistent ID lookups if they were added

        updateProfileBtn = view.findViewById(R.id.profile_update_btn);
        progressBar = view.findViewById(R.id.profile_progress_bar);
        logoutBtn = view.findViewById(R.id.logout_btn);
        deleteAccountBtn = view.findViewById(R.id.delete_account_btn);
        View notificationSettingsBtn = view.findViewById(R.id.notification_settings_btn);
        previewToggleBtn = view.findViewById(R.id.preview_toggle_btn);
        linkPreviewToggleBtn = view.findViewById(R.id.link_preview_toggle_btn);
        userRepository = new UserRepository();
        authRepository = new AuthRepository();
        deleteAccountRepository = new DeleteAccountRepository();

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
        deleteAccountBtn.setOnClickListener(v -> confirmDeleteAccount());
        view.findViewById(R.id.privacy_btn).setOnClickListener(
                v -> startActivity(new Intent(getContext(), PrivacyActivity.class)));
        view.findViewById(R.id.share_invite_btn).setOnClickListener(v -> shareInvite());
        view.findViewById(R.id.reset_invite_btn).setOnClickListener(v -> confirmResetInvite());
        view.findViewById(R.id.privacy_policy_btn).setOnClickListener(
                v -> openLegalDocument(LegalDocuments.PRIVACY));
        view.findViewById(R.id.terms_of_service_btn).setOnClickListener(
                v -> openLegalDocument(LegalDocuments.TERMS));
        notificationSettingsBtn.setOnClickListener(v -> openNotificationSettings());
        previewToggleBtn.setOnClickListener(v -> toggleNotifyPreview());
        linkPreviewToggleBtn.setOnClickListener(v -> toggleGenerateLinkPreviews());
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

    private void confirmDeleteAccount() {
        if (!authRepository.hasRecentLogin()) {
            new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.delete_account_title)
                    .setMessage(R.string.delete_account_recent_login)
                    .setPositiveButton(R.string.logout, (dialog, which) -> finishLogout())
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.delete_account_title)
                .setMessage(R.string.delete_account_message)
                .setPositiveButton(R.string.delete_account, (dialog, which) -> deleteAccount())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void deleteAccount() {
        setInProgress(true);
        deleteAccountRepository.delete().addOnCompleteListener(task -> {
            setInProgress(false);
            if (task.isSuccessful()) {
                AndroidUtil.showToast(getContext(), R.string.delete_account_success);
                finishLogout();
                return;
            }
            Exception error = task.getException();
            Log.e(TAG, "Account deletion failed", error);
            String code = error instanceof FirebaseFunctionsException
                    ? ((FirebaseFunctionsException) error).getCode().name() : null;
            AndroidUtil.showToast(getContext(), DeleteAccountErrors.forCode(code));
        });
    }

    private void shareInvite() {
        String uid = userRepository.getCurrentUserId();
        if (uid == null) {
            AndroidUtil.showToast(getContext(), R.string.not_signed_in);
            return;
        }
        inviteRepository.myCode().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null) {
                AndroidUtil.showToast(getContext(), R.string.invite_failed);
                return;
            }
            String link = InviteLink.build(uid, task.getResult());
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT, getString(R.string.invite_share_text, link));
            startActivity(Intent.createChooser(send, getString(R.string.invite_share)));
        });
    }

    private void confirmResetInvite() {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.invite_reset_title)
                .setMessage(R.string.invite_reset_message)
                .setPositiveButton(R.string.invite_reset, (dialog, which) -> resetInvite())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void resetInvite() {
        inviteRepository.resetMyCode().addOnCompleteListener(task -> {
            AndroidUtil.showToast(getContext(), task.isSuccessful()
                    ? R.string.invite_reset_done : R.string.invite_failed);
        });
    }

    private void openLegalDocument(String document) {
        Intent intent = new Intent(getContext(), LegalDocumentActivity.class);
        intent.putExtra(LegalDocuments.EXTRA_DOCUMENT, document);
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

    private void toggleGenerateLinkPreviews() {
        boolean next = !generateLinkPreviews;
        generateLinkPreviews = next;
        updatePreviewButton();
        userRepository.updateGenerateLinkPreviews(next, task -> {
            if (!task.isSuccessful()) {
                generateLinkPreviews = !next;
                updatePreviewButton();
                AndroidUtil.showToast(getContext(), R.string.link_preview_failed);
                return;
            }
            AndroidUtil.showToast(getContext(), R.string.link_preview_updated);
        });
    }

    private void updatePreviewButton() {
        if (previewToggleBtn != null) {
            previewToggleBtn.setText(notifyPreview ? R.string.link_preview_on : R.string.link_preview_off);
        }
        if (linkPreviewToggleBtn != null) {
            linkPreviewToggleBtn.setText(generateLinkPreviews
                    ? R.string.link_preview_on : R.string.link_preview_off);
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
            if (!task.isSuccessful()) {
                AndroidUtil.showToast(getContext(), R.string.image_upload_failed);
                setInProgress(false);
                return;
            }
            String path = "profilePics/" + currentUserModel.getUserId() + ".jpg";
            privacyRepository.getMine().addOnCompleteListener(privacyTask -> {
                PrivacySettings privacy = privacyTask.isSuccessful() && privacyTask.getResult() != null
                        ? privacyTask.getResult() : PrivacySettings.defaults();
                statusRepository.chatContacts().addOnCompleteListener(contactsTask -> {
                    List<String> allowed = new ArrayList<>();
                    if (contactsTask.isSuccessful() && contactsTask.getResult() != null) {
                        for (StatusRepository.Contact contact : contactsTask.getResult()) {
                            if (allowed.size() >= UserRepository.MAX_AVATAR_ALLOWED_UIDS) {
                                break;
                            }
                            allowed.add(contact.userId);
                        }
                    }
                    userRepository.updateProfilePic(path, privacy.getProfilePhoto(), allowed,
                            result -> {
                                setInProgress(false);
                                AvatarResolver.clear(currentUserModel.getUserId());
                                AndroidUtil.showToast(getContext(), result.isSuccessful()
                                        ? R.string.profile_pic_updated : R.string.failed_update_profile_pic);
                            });
                });
            });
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
            privacyRepository.getMine().addOnCompleteListener(privacyTask -> {
                PrivacySettings privacy = privacyTask.isSuccessful() && privacyTask.getResult() != null
                        ? privacyTask.getResult() : PrivacySettings.defaults();
                notifyPreview = privacy.isNotifyPreview();
                generateLinkPreviews = privacy.isLinkPreviews();
                updatePreviewButton();
            });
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

                profilePic.setUser(ownerUid, currentUserModel.getUsername());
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
        GridLayout container = view.findViewById(R.id.accent_swatches);
        if (container == null || getContext() == null) {
            return;
        }
        container.removeAllViews();

        String[] accents = ThemeManager.accents();
        int[] swatchColors = ThemeManager.swatchColors();
        int selected = ThemeManager.indexOf(ThemeManager.getAccent(requireContext()));
        float density = getResources().getDisplayMetrics().density;
        int size = Math.round(28 * density);
        int marginEnd = Math.round(4 * density);

        android.content.res.TypedArray onPrimaryAttrs = requireContext()
                .obtainStyledAttributes(new int[]{com.google.android.material.R.attr.colorOnPrimary});
        int onPrimary = onPrimaryAttrs.getColor(0, android.graphics.Color.WHITE);
        onPrimaryAttrs.recycle();
        int onSurface = ContextCompat.getColor(requireContext(), R.color.colorOnSurface);
        int outline = ContextCompat.getColor(requireContext(), R.color.colorOutlineVariant);

        for (int i = 0; i < accents.length; i++) {
            final int index = i;
            MaterialButton swatch = new MaterialButton(requireContext());
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(i / 3), GridLayout.spec(i % 3));
            params.width = size;
            params.height = size;
            params.setMarginEnd(marginEnd);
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

}
