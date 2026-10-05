package com.chatterbox.easychat;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;

import com.google.firebase.auth.PhoneAuthProvider;

public class LoginOtpViewModel extends ViewModel {

    private String phoneNumber;
    private String verificationCode;
    private PhoneAuthProvider.ForceResendingToken resendingToken;
    private long timeoutSeconds = 60L;
    private boolean inProgress = false;
    private boolean verificationSent = false;

    private Handler timerHandler;
    private Runnable timerRunnable;
    private TimerListener timerListener;

    public interface TimerListener {
        void onTick(long secondsRemaining);
        void onExpired();
    }

    public void init(String phoneNumber) {
        this.phoneNumber = phoneNumber;
        this.timerHandler = new Handler(Looper.getMainLooper());
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getVerificationCode() {
        return verificationCode;
    }

    public void setVerificationCode(String verificationCode) {
        this.verificationCode = verificationCode;
    }

    public PhoneAuthProvider.ForceResendingToken getResendingToken() {
        return resendingToken;
    }

    public void setResendingToken(PhoneAuthProvider.ForceResendingToken resendingToken) {
        this.resendingToken = resendingToken;
    }

    public long getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public boolean isInProgress() {
        return inProgress;
    }

    public void setInProgress(boolean inProgress) {
        this.inProgress = inProgress;
    }

    public boolean isVerificationSent() {
        return verificationSent;
    }

    public void setVerificationSent(boolean verificationSent) {
        this.verificationSent = verificationSent;
    }

    public void setTimerListener(TimerListener listener) {
        this.timerListener = listener;
    }

    public void startTimer() {
        stopTimer();
        timeoutSeconds = 60L;
        if (timerRunnable == null) {
            timerRunnable = new Runnable() {
                @Override
                public void run() {
                    timeoutSeconds--;
                    if (timerListener != null) {
                        timerListener.onTick(timeoutSeconds);
                    }
                    if (timeoutSeconds <= 0) {
                        timeoutSeconds = 60L;
                        if (timerListener != null) {
                            timerListener.onExpired();
                        }
                        return;
                    }
                    timerHandler.postDelayed(this, 1000);
                }
            };
        }
        timerHandler.postDelayed(timerRunnable, 1000);
    }

    public void stopTimer() {
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
            timerRunnable = null;
        }
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        stopTimer();
        if (timerHandler != null) {
            timerHandler = null;
        }
        timerListener = null;
    }
}
