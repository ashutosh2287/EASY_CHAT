package com.chatterbox.easychat.utils;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.firebase.storage.FirebaseStorage;

/** One MediaPlayer for the whole chat: starting another clip stops the previous one. */
public final class VoicePlaybackController {

    private static final String TAG = "VoicePlayback";

    public interface Listener {
        void onState(String messageId, boolean playing, int positionMs, int durationMs);
    }

    private final Context context;
    private final AudioManager audioManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (player != null && player.isPlaying()) {
                emit(activeId, true, player.getCurrentPosition(), player.getDuration());
                handler.postDelayed(this, 250);
            }
        }
    };
    private final AudioManager.OnAudioFocusChangeListener focusListener = focus -> {
        if (focus != AudioManager.AUDIOFOCUS_GAIN) {
            stop();
        }
    };
    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context receivedContext, Intent intent) {
            stop();
        }
    };

    private MediaPlayer player;
    private String activeId;
    private float speed = 1f;
    private Listener listener;
    private boolean noisyRegistered;

    public VoicePlaybackController(Context context) {
        this.context = context.getApplicationContext();
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public boolean isPlaying(String messageId) {
        return activeId != null && activeId.equals(messageId)
                && player != null && player.isPlaying();
    }

    public boolean isActive(String messageId) {
        return activeId != null && activeId.equals(messageId) && player != null;
    }

    public int positionMs() {
        return player == null ? 0 : player.getCurrentPosition();
    }

    public int durationMs() {
        return player == null ? 0 : player.getDuration();
    }

    public float getSpeed() {
        return speed;
    }

    /** 1x -> 1.5x -> 2x -> 1x, applied live to the current clip. */
    public void cycleSpeed() {
        speed = speed == 1f ? 1.5f : speed == 1.5f ? 2f : 1f;
        if (player != null) {
            try {
                player.setPlaybackParams(new PlaybackParams().setSpeed(speed));
            } catch (IllegalStateException | IllegalArgumentException ignored) {
                // Some devices reject a speed before preparation; the next clip uses it.
            }
            emit(activeId, player.isPlaying(), player.getCurrentPosition(), player.getDuration());
        }
    }

    public void toggle(String messageId, String storagePath) {
        if (messageId == null || storagePath == null) {
            return;
        }
        if (isPlaying(messageId)) {
            pause();
            return;
        }
        if (isActive(messageId) && player != null) {
            player.start();
            registerNoisyReceiver();
            emit(activeId, true, player.getCurrentPosition(), player.getDuration());
            handler.post(ticker);
            return;
        }
        stop();
        activeId = messageId;
        FirebaseStorage.getInstance().getReference(storagePath).getDownloadUrl()
                .addOnSuccessListener(url -> start(url.toString()))
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Voice URL unavailable: " + error.getMessage());
                    if (messageId.equals(activeId)) {
                        stop();
                    }
                });
    }

    public void seekTo(int positionMs) {
        if (player != null) {
            player.seekTo(Math.max(0, positionMs));
        }
    }

    public void pause() {
        if (player == null) {
            return;
        }
        if (player.isPlaying()) {
            player.pause();
        }
        handler.removeCallbacks(ticker);
        emit(activeId, false, player.getCurrentPosition(), player.getDuration());
    }

    public void stop() {
        handler.removeCallbacks(ticker);
        unregisterNoisyReceiver();
        String id = activeId;
        if (player != null) {
            try {
                player.stop();
            } catch (IllegalStateException ignored) {
                // Already stopped.
            }
            player.release();
            player = null;
        }
        activeId = null;
        if (audioManager != null) {
            audioManager.abandonAudioFocus(focusListener);
        }
        if (id != null) {
            emit(id, false, 0, 0);
        }
    }

    public void release() {
        stop();
        listener = null;
    }

    private void start(String url) {
        MediaPlayer next = new MediaPlayer();
        try {
            next.setAudioStreamType(AudioManager.STREAM_MUSIC);
            next.setDataSource(url);
            if (audioManager != null) {
                audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            }
            next.setOnPreparedListener(prepared -> {
                if (player != next) {
                    prepared.release();
                    return;
                }
                applySpeed(prepared);
                prepared.start();
                registerNoisyReceiver();
                emit(activeId, true, prepared.getCurrentPosition(), prepared.getDuration());
                handler.post(ticker);
            });
            next.setOnCompletionListener(completed -> stop());
            next.setOnErrorListener((errorPlayer, what, extra) -> {
                stop();
                return true;
            });
            player = next;
            next.prepareAsync();
        } catch (Exception error) {
            next.release();
            stop();
        }
    }

    private void applySpeed(MediaPlayer prepared) {
        try {
            prepared.setPlaybackParams(new PlaybackParams().setSpeed(speed));
        } catch (IllegalStateException | IllegalArgumentException ignored) {
            // Keep the default speed when the device rejects the request.
        }
    }

    private void registerNoisyReceiver() {
        if (noisyRegistered) {
            return;
        }
        try {
            context.registerReceiver(noisyReceiver,
                    new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            noisyRegistered = true;
        } catch (IllegalArgumentException ignored) {
            // Already registered; nothing to do.
        }
    }

    private void unregisterNoisyReceiver() {
        if (!noisyRegistered) {
            return;
        }
        try {
            context.unregisterReceiver(noisyReceiver);
        } catch (IllegalArgumentException ignored) {
            // Already unregistered.
        }
        noisyRegistered = false;
    }

    private void emit(String id, boolean playing, int positionMs, int durationMs) {
        if (listener != null && id != null) {
            listener.onState(id, playing, positionMs, durationMs);
        }
    }
}
