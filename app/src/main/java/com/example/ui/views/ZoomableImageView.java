package com.example.ui.views;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;

/**
 * Smooth pinch-to-zoom, double-tap zoom, and pan ImageView for the built-in image viewer.
 */
public class ZoomableImageView extends AppCompatImageView {

    private static final float MIN_SCALE = 1f;
    private static final float MAX_SCALE = 6f;

    private final Matrix matrix = new Matrix();
    private final float[] matrixValues = new float[9];
    private final PointF lastPoint = new PointF();

    private float currentScale = 1f;
    private float fitScale = 1f;
    private boolean dragging = false;

    private ScaleGestureDetector scaleDetector;
    private GestureDetector gestureDetector;

    public ZoomableImageView(Context context) {
        super(context);
        init(context);
    }

    public ZoomableImageView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public ZoomableImageView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        setScaleType(ScaleType.MATRIX);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                float factor = detector.getScaleFactor();
                float targetScale = currentScale * factor;
                if (targetScale < MIN_SCALE) {
                    factor = MIN_SCALE / currentScale;
                    currentScale = MIN_SCALE;
                } else if (targetScale > MAX_SCALE) {
                    factor = MAX_SCALE / currentScale;
                    currentScale = MAX_SCALE;
                } else {
                    currentScale = targetScale;
                }
                matrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
                clampTranslation();
                setImageMatrix(matrix);
                return true;
            }
        });

        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (currentScale > 1.2f) {
                    resetZoom();
                } else {
                    float target = 2.5f;
                    float factor = target / currentScale;
                    currentScale = target;
                    matrix.postScale(factor, factor, e.getX(), e.getY());
                    clampTranslation();
                    setImageMatrix(matrix);
                }
                return true;
            }
        });
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        resetZoom();
    }

    @Override
    public void setImageDrawable(@Nullable Drawable drawable) {
        super.setImageDrawable(drawable);
        post(this::resetZoom);
    }

    public void resetZoom() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0 || getHeight() == 0) return;
        float dw = d.getIntrinsicWidth();
        float dh = d.getIntrinsicHeight();
        if (dw <= 0 || dh <= 0) return;

        float scaleX = getWidth() / dw;
        float scaleY = getHeight() / dh;
        fitScale = Math.min(scaleX, scaleY);
        currentScale = 1f;

        float tx = (getWidth() - dw * fitScale) / 2f;
        float ty = (getHeight() - dh * fitScale) / 2f;
        matrix.reset();
        matrix.postScale(fitScale, fitScale);
        matrix.postTranslate(tx, ty);
        setImageMatrix(matrix);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastPoint.set(event.getX(), event.getY());
                dragging = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (dragging && !scaleDetector.isInProgress() && currentScale > 1.01f) {
                    float dx = event.getX() - lastPoint.x;
                    float dy = event.getY() - lastPoint.y;
                    matrix.postTranslate(dx, dy);
                    clampTranslation();
                    setImageMatrix(matrix);
                    lastPoint.set(event.getX(), event.getY());
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
        }
        return true;
    }

    private void clampTranslation() {
        Drawable d = getDrawable();
        if (d == null) return;
        matrix.getValues(matrixValues);
        float transX = matrixValues[Matrix.MTRANS_X];
        float transY = matrixValues[Matrix.MTRANS_Y];
        float imgW = d.getIntrinsicWidth() * matrixValues[Matrix.MSCALE_X];
        float imgH = d.getIntrinsicHeight() * matrixValues[Matrix.MSCALE_Y];
        float viewW = getWidth();
        float viewH = getHeight();

        float dx = 0f;
        float dy = 0f;
        if (imgW <= viewW) {
            dx = (viewW - imgW) / 2f - transX;
        } else if (transX > 0) {
            dx = -transX;
        } else if (transX + imgW < viewW) {
            dx = viewW - (transX + imgW);
        }

        if (imgH <= viewH) {
            dy = (viewH - imgH) / 2f - transY;
        } else if (transY > 0) {
            dy = -transY;
        } else if (transY + imgH < viewH) {
            dy = viewH - (transY + imgH);
        }
        matrix.postTranslate(dx, dy);
    }
}
