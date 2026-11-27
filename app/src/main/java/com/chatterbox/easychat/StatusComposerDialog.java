package com.chatterbox.easychat;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.chatterbox.easychat.model.StatusItem;
import com.chatterbox.easychat.repository.StatusRepository;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/** Text-only status composer. Colors are stored as theme-role tokens, never as hex. */
public class StatusComposerDialog extends BottomSheetDialogFragment {

    public interface OnStatusPostedListener {
        void onStatusPosted();
    }

    private OnStatusPostedListener listener;
    private TextInputLayout textLayout;
    private TextInputEditText textInput;
    private RadioGroup backgroundGroup;
    private StatusRepository statusRepository;

    public void setOnStatusPostedListener(OnStatusPostedListener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_status_composer, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        statusRepository = new StatusRepository();
        textLayout = view.findViewById(R.id.status_text_layout);
        textInput = view.findViewById(R.id.status_text_input);
        backgroundGroup = view.findViewById(R.id.status_background_group);

        MaterialButton cancel = view.findViewById(R.id.status_cancel_button);
        MaterialButton share = view.findViewById(R.id.status_share_button);
        cancel.setOnClickListener(v -> dismiss());
        share.setOnClickListener(v -> postStatus());
    }

    private void postStatus() {
        String text = textInput.getText() == null ? "" : textInput.getText().toString();
        if (!StatusItem.isValidText(text)) {
            textLayout.setError(getString(R.string.status_invalid));
            return;
        }
        textLayout.setError(null);
        statusRepository.postStatus(text, selectedBackground())
                .addOnSuccessListener(reference -> {
                    if (listener != null) {
                        listener.onStatusPosted();
                    }
                    dismiss();
                })
                .addOnFailureListener(e -> textLayout.setError(getString(R.string.status_failed_post)));
    }

    private String selectedBackground() {
        int checked = backgroundGroup.getCheckedRadioButtonId();
        if (checked == R.id.status_bg_primary) {
            return StatusItem.BACKGROUND_PRIMARY_CONTAINER;
        }
        if (checked == R.id.status_bg_secondary) {
            return StatusItem.BACKGROUND_SECONDARY_CONTAINER;
        }
        return StatusItem.BACKGROUND_SURFACE;
    }
}
