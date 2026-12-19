package com.example.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.data.FormatUtils;

/**
 * Ambient wallpaper-adaptive animated bars displayed while audio plays.
 */
public class EqualizerBarsView extends View {

    private static final int BAR_COUNT = 16;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean playing = false;
    private float phase = 0f;
    private final int colorPrimary;
    private final int colorTertiary;

    public EqualizerBarsView(Context context) {
        this(context, null);
    }

    public EqualizerBarsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        colorPrimary = FormatUtils.resolveThemeColor(context, com.google.android.material.R.attr.colorPrimary);
        colorTertiary = FormatUtils.resolveThemeColor(context, com.google.android.material.R.attr.colorTertiary);
    }

    public void setPlaying(boolean playing) {
        if (this.playing != playing) {
            this.playing = playing;
            if (playing) {
                postInvalidateOnAnimation();
            } else {
                invalidate();
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float gap = FormatUtils.dpToPx(getContext(), 4);
        float totalGap = gap * (BAR_COUNT - 1);
        float barW = Math.max(4f, (w - totalGap) / BAR_COUNT);
        float radius = barW / 2f;

        for (int i = 0; i < BAR_COUNT; i++) {
            float wave = playing
                    ? (float) (0.35 + 0.65 * Math.abs(Math.sin(phase + i * 0.55)))
                    : 0.16f + 0.08f * (float) Math.abs(Math.sin(i * 0.9));
            float barH = Math.max(barW, h * wave);
            float left = i * (barW + gap);
            float top = (h - barH) / 2f;
            paint.setColor(i % 3 == 0 ? colorTertiary : colorPrimary);
            paint.setAlpha(playing ? 230 : 110);
            rect.set(left, top, left + barW, top + barH);
            canvas.drawRoundRect(rect, radius, radius, paint);
        }

        if (playing) {
            phase += 0.14f;
            postInvalidateOnAnimation();
        }
    }
}
