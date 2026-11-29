package com.chatterbox.easychat.utils;

import android.app.Activity;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import androidx.appcompat.app.AlertDialog;

import com.chatterbox.easychat.R;
import com.chatterbox.easychat.repository.BlockedUsersRepository;
import com.chatterbox.easychat.repository.ReportRepository;

/** Block/Unblock and Report confirmations shared by contact, group and chat UI. */
public final class SafetyDialogs {

    private SafetyDialogs() {
    }

    public static void showBlockDialog(Activity activity, BlockedUsersRepository blockedUsers,
                                       String userId, String name, Runnable onChanged) {
        if (userId == null || userId.isEmpty()) {
            return;
        }
        boolean blocked = blockedUsers.isBlocked(userId);
        new AlertDialog.Builder(activity)
                .setTitle(blocked ? R.string.unblock_title : R.string.block_title)
                .setMessage(activity.getString(blocked ? R.string.unblock_confirm
                        : R.string.block_confirm, name == null ? userId : name))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(blocked ? R.string.unblock : R.string.block, (dialog, which) -> {
                    var task = blocked ? blockedUsers.unblock(userId) : blockedUsers.block(userId);
                    task.addOnSuccessListener(ignored -> {
                        AndroidUtil.showToast(activity, blocked
                                ? R.string.user_unblocked : R.string.user_blocked);
                        if (onChanged != null) {
                            onChanged.run();
                        }
                    }).addOnFailureListener(error ->
                            AndroidUtil.showToast(activity, R.string.safety_action_failed));
                })
                .show();
    }

    /** Opens the report form; `messageId`/`messageText` are optional and never auto-filled. */
    public static void showReportDialog(Activity activity, ReportRepository reports,
                                        BlockedUsersRepository blockedUsers, String reportedUserId,
                                        String name, String chatroomId, String groupId,
                                        String messageId, String messageText) {
        if (reportedUserId == null || reportedUserId.isEmpty()) {
            return;
        }
        int padding = Math.round(16 * activity.getResources().getDisplayMetrics().density);
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(padding, padding / 2, padding, padding / 2);

        Spinner reason = new Spinner(activity);
        ArrayAdapter<String> reasonAdapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, ReportRepository.REASONS);
        reasonAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        reason.setAdapter(reasonAdapter);
        view.addView(reason);

        EditText note = new EditText(activity);
        note.setHint(R.string.report_note_hint);
        note.setMaxLines(3);
        note.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        view.addView(note);

        final CheckBox includeMessage = messageId != null ? new CheckBox(activity) : null;
        if (includeMessage != null) {
            includeMessage.setText(R.string.report_include_message);
            view.addView(includeMessage);
        }

        String safeName = name == null ? reportedUserId : name;
        new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.report_title, safeName))
                .setView(view)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.report_submit, (dialog, which) -> {
                    String reasonValue = ReportRepository.REASONS.get(reason.getSelectedItemPosition());
                    String noteValue = note.getText().toString().trim();
                    String copiedText = includeMessage != null && includeMessage.isChecked()
                            && messageText != null
                            ? messageText.trim() : null;
                    reports.submit(reportedUserId, reasonValue, noteValue,
                                    chatroomId, groupId, messageId, copiedText)
                            .addOnSuccessListener(ignored -> {
                                AndroidUtil.showToast(activity, R.string.report_sent);
                                offerBlock(activity, blockedUsers, reportedUserId, safeName);
                            })
                            .addOnFailureListener(error -> {
                                int message = error instanceof ReportRepository.AlreadyReportedException
                                        ? R.string.report_already_sent : R.string.report_failed;
                                AndroidUtil.showToast(activity, message);
                            });
                })
                .show();
    }

    private static void offerBlock(Activity activity, BlockedUsersRepository blockedUsers,
                                   String userId, String name) {
        if (blockedUsers.isBlocked(userId)) {
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.report_sent)
                .setMessage(activity.getString(R.string.report_also_block, name))
                .setNegativeButton(R.string.no, null)
                .setPositiveButton(R.string.block, (dialog, which) ->
                        showBlockDialog(activity, blockedUsers, userId, name, null))
                .show();
    }
}
