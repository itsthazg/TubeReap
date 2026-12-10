package com.tubereap.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** 92x3 sliding accent bar used by the boot screen (DESIGN.md section 5.0). */
public final class BootProgress extends View {
    private final Ui ui;
    private final Theme theme;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF track = new RectF();
    private final RectF bar = new RectF();
    private ValueAnimator animator;
    private float progress;

    public BootProgress(Context context, Ui ui) {
        super(context);
        this.ui = ui;
        this.theme = ui.t;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(ui.dp(92), Math.max(ui.dp(3), 2));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(680);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                progress = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float radius = h / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.accentSoft);
        track.set(0, 0, w, h);
        canvas.drawRoundRect(track, radius, radius, paint);

        paint.setColor(theme.accent);
        float barWidth = w * 0.38f;
        float travel = w + barWidth;
        float left = -barWidth + travel * progress;
        bar.set(left, 0, left + barWidth, h);
        canvas.save();
        canvas.clipRect(0, 0, w, h);
        canvas.drawRoundRect(bar, radius, radius, paint);
        canvas.restore();
    }
}
