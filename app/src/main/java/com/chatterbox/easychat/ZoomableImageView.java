package com.chatterbox.easychat;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;

/** Minimal pinch-to-zoom image view; no extra dependency. */
public class ZoomableImageView extends AppCompatImageView {

    private final Matrix matrix = new Matrix();
    private final ScaleGestureDetector scaleDetector;
    private float scale = 1f;
    private float minScale = 1f;
    private float maxScale = 4f;
    private float lastX;
    private float lastY;

    public ZoomableImageView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.MATRIX);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                float factor = detector.getScaleFactor();
                float next = Math.max(minScale, Math.min(maxScale, scale * factor));
                float applied = next / scale;
                matrix.postScale(applied, applied, detector.getFocusX(), detector.getFocusY());
                scale = next;
                setImageMatrix(matrix);
                return true;
            }
        });
        setOnTouchListener((v, event) -> {
            scaleDetector.onTouchEvent(event);
            if (!scaleDetector.isInProgress() && event.getPointerCount() == 1) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    lastX = event.getX();
                    lastY = event.getY();
                } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
                    matrix.postTranslate(event.getX() - lastX, event.getY() - lastY);
                    lastX = event.getX();
                    lastY = event.getY();
                    setImageMatrix(matrix);
                }
            }
            return true;
        });
    }

    @Override
    public void setImageDrawable(Drawable drawable) {
        super.setImageDrawable(drawable);
        post(this::fitToView);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        post(this::fitToView);
    }

    private void fitToView() {
        Drawable drawable = getDrawable();
        if (drawable == null || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        int drawableWidth = drawable.getIntrinsicWidth();
        int drawableHeight = drawable.getIntrinsicHeight();
        if (drawableWidth <= 0 || drawableHeight <= 0) {
            return;
        }
        minScale = Math.min((float) getWidth() / drawableWidth,
                (float) getHeight() / drawableHeight);
        maxScale = Math.max(minScale * 4f, 1f);
        scale = minScale;
        matrix.reset();
        matrix.setScale(scale, scale);
        matrix.postTranslate(
                (getWidth() - drawableWidth * scale) / 2f,
                (getHeight() - drawableHeight * scale) / 2f);
        setImageMatrix(matrix);
    }
}
