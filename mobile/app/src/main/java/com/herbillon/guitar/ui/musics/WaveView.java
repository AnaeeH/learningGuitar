package com.herbillon.guitar.ui.musics;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.core.content.ContextCompat;

import com.herbillon.guitar.R;

public class WaveView extends View {
    private static final int BAR_COUNT = 25;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ValueAnimator animator = ValueAnimator.ofFloat(0f, (float) (2 * Math.PI));
    private float phase;

    public WaveView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(ContextCompat.getColor(context, R.color.app_accent));
        paint.setStrokeCap(Paint.Cap.ROUND);

        animator.setDuration(900);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
    }

    public void start() {
        animator.start();
    }

    public void stop() {
        animator.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float barWidth = getWidth() / (BAR_COUNT * 2f - 1);
        paint.setStrokeWidth(barWidth);

        for (int i = 0; i < BAR_COUNT; i++) {
            float ratio = 0.3f + 0.7f * (float) Math.abs(Math.sin(phase + i * 0.9f));
            float height = (getHeight() - barWidth) * ratio;
            float x = barWidth / 2 + i * barWidth * 2;
            canvas.drawLine(x, (getHeight() - height) / 2, x, (getHeight() + height) / 2, paint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }
}