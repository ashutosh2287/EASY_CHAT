package com.chatterbox.easychat.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.chatterbox.easychat.R;
import com.chatterbox.easychat.utils.Motion;
import com.chatterbox.easychat.utils.MotionTokens;

/**
 * Lightweight status ring: draws {@link #arcCount} arcs around a circle with a small gap.
 * Unseen = accent color, seen = outline variant. One Paint, no allocations in onDraw.
 */
public class StatusRingView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int ringColor;
    private int outlineColor;
    private float strokeWidth;
    private float gapDegrees;
    private int arcCount;
    private boolean seen;
    private float sweepDegrees;
    private boolean hasAnimated;

    public StatusRingView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        TypedArray a = context.obtainStyledAttributes(new int[] {
                android.R.attr.colorPrimary
        });
        ringColor = a.getColor(0, 0xFF000000);
        a.recycle();

        outlineColor = ContextCompat.getColor(context, R.color.colorOutlineVariant);

        strokeWidth = getResources().getDisplayMetrics().density * 2f; // ~2dp
        gapDegrees = 6f; // small gap between arcs
        arcCount = 1;
        sweepDegrees = 0f;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(strokeWidth);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    /** Sweep each arc in once when the tray first loads. Skips on later refreshes. */
    public void sweepIn() {
        if (hasAnimated || !Motion.enabled(getContext())) {
            sweepDegrees = 360f;
            invalidate();
            return;
        }
        hasAnimated = true;
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 360f);
        animator.setDuration(MotionTokens.DURATION_SLOW);
        animator.addUpdateListener(animation -> {
            sweepDegrees = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    /** Set the number of status segments drawn around the ring. */
    public void setArcCount(int arcCount) {
        this.arcCount = Math.max(1, arcCount);
    }

    /** Set seen state; triggers a re-draw with outline vs accent color. */
    public void setSeen(boolean seen) {
        if (this.seen == seen) {
            return;
        }
        this.seen = seen;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        int centerX = width / 2;
        int centerY = height / 2;
        float radius = Math.min(centerX, centerY) - strokeWidth / 2f;
        if (radius <= 0f) {
            return;
        }

        float sweepPerArc = (360f - gapDegrees * arcCount) / arcCount;
        float sweep = sweepDegrees >= 360f ? sweepPerArc : sweepPerArc * (sweepDegrees / 360f);

        paint.setColor(seen ? outlineColor : ringColor);
        paint.setStyle(Paint.Style.STROKE);

        for (int i = 0; i < arcCount; i++) {
            float startAngle = i * (sweepPerArc + gapDegrees) - 90f;
            canvas.drawArc(centerX - radius, centerY - radius,
                    centerX + radius, centerY + radius,
                    startAngle, sweep, false, paint);
        }
    }
}
