package com.example.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.data.FormatUtils;

import java.util.Locale;

/**
 * Interactive multi-touch stress-test canvas that draws dynamic wallpaper-themed
 * crosshairs, pressure rings, pointer IDs, and reports peak simultaneous touches.
 */
public class MultiTouchCanvasView extends View {

    public interface TouchMetricsListener {
        void onMetricsUpdated(int activeCount, int peakCount, float maxPressure, float maxSize);
    }

    private static final int MAX_TRACKED_POINTERS = 20;

    private final boolean[] active = new boolean[MAX_TRACKED_POINTERS];
    private final float[] pointerX = new float[MAX_TRACKED_POINTERS];
    private final float[] pointerY = new float[MAX_TRACKED_POINTERS];
    private final float[] pointerPressure = new float[MAX_TRACKED_POINTERS];
    private final float[] pointerSize = new float[MAX_TRACKED_POINTERS];
    private final int[] pointerId = new int[MAX_TRACKED_POINTERS];

    private int activeCount = 0;
    private int peakCount = 0;
    private float maxPressure = 0f;
    private float maxSize = 0f;

    private TouchMetricsListener listener;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private int colorPrimary;
    private int colorSecondary;
    private int colorTertiary;
    private int colorOnSurface;
    private int colorOutlineVariant;
    private int[] ringColors;

    public MultiTouchCanvasView(Context context) {
        super(context);
        init(context);
    }

    public MultiTouchCanvasView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public MultiTouchCanvasView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        setContentDescription(context.getString(com.example.R.string.cd_touch_pad));
        colorPrimary = FormatUtils.resolveThemeColor(context, com.google.android.material.R.attr.colorPrimary);
        colorSecondary = FormatUtils.resolveThemeColor(context, com.google.android.material.R.attr.colorSecondary);
        colorTertiary = FormatUtils.resolveThemeColor(context, com.google.android.material.R.attr.colorTertiary);
        colorOnSurface = FormatUtils.resolveThemeColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant);
        colorOutlineVariant = FormatUtils.resolveThemeColor(context, com.google.android.material.R.attr.colorOutlineVariant);

        ringColors = new int[]{colorPrimary, colorTertiary, colorSecondary};

        gridPaint.setColor(colorOutlineVariant);
        gridPaint.setAlpha(70);
        gridPaint.setStrokeWidth(FormatUtils.dpToPx(context, 1));

        linePaint.setStrokeWidth(FormatUtils.dpToPx(context, 1.25f));
        linePaint.setAlpha(130);

        fillPaint.setStyle(Paint.Style.FILL);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(FormatUtils.dpToPx(context, 3));

        textPaint.setColor(FormatUtils.resolveThemeColor(context, com.google.android.material.R.attr.colorOnSurface));
        textPaint.setTextSize(FormatUtils.dpToPx(context, 11));
        textPaint.setFakeBoldText(true);

        hintPaint.setColor(colorOnSurface);
        hintPaint.setTextSize(FormatUtils.dpToPx(context, 13));
        hintPaint.setTextAlign(Paint.Align.CENTER);
        hintPaint.setAlpha(185);
    }

    public void setTouchMetricsListener(TouchMetricsListener listener) {
        this.listener = listener;
    }

    public void resetPeak() {
        peakCount = activeCount;
        maxPressure = 0f;
        maxSize = 0f;
        notifyListener();
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(
                    event.getActionMasked() != MotionEvent.ACTION_UP
                            && event.getActionMasked() != MotionEvent.ACTION_CANCEL);
        }

        for (int i = 0; i < MAX_TRACKED_POINTERS; i++) {
            active[i] = false;
        }

        int action = event.getActionMasked();
        int count = (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                ? 0 : event.getPointerCount();
        int upIndex = (action == MotionEvent.ACTION_POINTER_UP) ? event.getActionIndex() : -1;

        int tracked = 0;
        for (int i = 0; i < count; i++) {
            if (i == upIndex) continue;
            if (tracked >= MAX_TRACKED_POINTERS) break;
            active[tracked] = true;
            pointerX[tracked] = event.getX(i);
            pointerY[tracked] = event.getY(i);
            pointerPressure[tracked] = event.getPressure(i);
            pointerSize[tracked] = event.getSize(i);
            pointerId[tracked] = event.getPointerId(i);
            if (pointerPressure[tracked] > maxPressure) {
                maxPressure = pointerPressure[tracked];
            }
            if (pointerSize[tracked] > maxSize) {
                maxSize = pointerSize[tracked];
            }
            tracked++;
        }

        activeCount = tracked;
        if (activeCount > peakCount) {
            peakCount = activeCount;
        }

        notifyListener();
        invalidate();
        return true;
    }

    private void notifyListener() {
        if (listener != null) {
            listener.onMetricsUpdated(activeCount, peakCount, maxPressure, maxSize);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float step = FormatUtils.dpToPx(getContext(), 28);

        // Precision caliper grid background
        for (float x = step; x < w; x += step) {
            canvas.drawLine(x, 0, x, h, gridPaint);
        }
        for (float y = step; y < h; y += step) {
            canvas.drawLine(0, y, w, y, gridPaint);
        }

        if (activeCount == 0) {
            canvas.drawText(
                    getContext().getString(com.example.R.string.inputs_touch_hint),
                    w / 2f, h / 2f, hintPaint);
            return;
        }

        float baseRadius = FormatUtils.dpToPx(getContext(), 30);
        for (int i = 0; i < activeCount; i++) {
            if (!active[i]) continue;
            int color = ringColors[pointerId[i] % ringColors.length];
            float x = pointerX[i];
            float y = pointerY[i];
            float pressure = Math.max(0.15f, Math.min(2.0f, pointerPressure[i]));
            float r = baseRadius * (0.75f + 0.55f * pressure);

            // Crosshairs
            linePaint.setColor(color);
            linePaint.setAlpha(120);
            canvas.drawLine(0, y, w, y, linePaint);
            canvas.drawLine(x, 0, x, h, linePaint);

            // Translucent fill + bold ring
            fillPaint.setColor(color);
            fillPaint.setAlpha(55);
            canvas.drawCircle(x, y, r, fillPaint);

            ringPaint.setColor(color);
            ringPaint.setAlpha(240);
            oval.set(x - r, y - r, x + r, y + r);
            canvas.drawOval(oval, ringPaint);

            // Coordinates & ID badge
            String label = String.format(Locale.US, "P%d  %.0f,%.0f  p=%.2f",
                    pointerId[i], x, y, pointerPressure[i]);
            float tx = Math.max(16f, Math.min(w - 220f, x - r));
            float ty = (y - r - 18f > 28f) ? y - r - 14f : y + r + 32f;
            canvas.drawText(label, tx, ty, textPaint);
        }
    }
}
