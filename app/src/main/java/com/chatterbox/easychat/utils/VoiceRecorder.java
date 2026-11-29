package com.chatterbox.easychat.utils;

import android.media.MediaRecorder;
import android.os.SystemClock;

import java.io.File;
import java.io.IOException;

/** Small MediaRecorder wrapper: mono AAC/m4a at 32 kbps, bounded to five minutes. */
public final class VoiceRecorder {

    public static final long MIN_DURATION_MS = 1_000;
    public static final long MAX_DURATION_MS = 5 * 60 * 1_000;

    private MediaRecorder recorder;
    private long startedAt;

    public void start(File output) throws IOException {
        abandon();
        MediaRecorder next = new MediaRecorder();
        try {
            next.setAudioSource(MediaRecorder.AudioSource.MIC);
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            next.setAudioChannels(1);
            next.setAudioEncodingBitRate(32_000);
            next.setAudioSamplingRate(44_100);
            next.setOutputFile(output.getAbsolutePath());
            next.prepare();
            next.start();
            recorder = next;
            startedAt = SystemClock.elapsedRealtime();
        } catch (IOException | RuntimeException error) {
            next.release();
            throw error;
        }
    }

    public boolean isRecording() {
        return recorder != null;
    }

    public long elapsedMs() {
        return recorder == null ? 0
                : Math.min(MAX_DURATION_MS, SystemClock.elapsedRealtime() - startedAt);
    }

    /** Stops and returns the elapsed length; lengths below the minimum mean "cancelled". */
    public long finish() {
        if (recorder == null) {
            return 0;
        }
        long duration = elapsedMs();
        try {
            recorder.stop();
        } catch (RuntimeException ignored) {
            // A too-short recording may never produce a valid file.
        }
        recorder.release();
        recorder = null;
        return duration;
    }

    public void abandon() {
        if (recorder == null) {
            return;
        }
        try {
            recorder.stop();
        } catch (RuntimeException ignored) {
            // Nothing was captured; the partial file is removed by the caller.
        }
        recorder.release();
        recorder = null;
    }
}
