package com.tubereap.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** 46x28 switch from DESIGN.md section 3. */
public final class SwitchView extends View {
    public interface OnCheckedChange {
        void onCheckedChanged(boolean checked);
    }

    private final Ui ui;
    private final Theme theme;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF track = new RectF();
    private final float density;

    private boolean checked;
    private float progress;
    private ValueAnimator animator;
    private OnCheckedChange listener;

    public SwitchView(Context context, Ui ui) {
        super(context);
        this.ui = ui;
        this.theme = ui.t;
        this.density = ui.density();
        setClickable(true);
        setFocusable(true);
        setContentDescription("Bật/tắt");
    }

    public void setOnCheckedChange(OnCheckedChange listener) {
        this.listener = listener;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value) {
        checked = value;
        progress = value ? 1f : 0f;
        invalidate();
    }

    private void animateTo(final boolean value) {
        if (animator != null) {
            animator.cancel();
        }
        animator = ValueAnimator.ofFloat(progress, value ? 1f : 0f);
        animator.setDuration(180);
        animator.setInterpolator(new DecelerateInterpolator());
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
    public boolean performClick() {
        checked = !checked;
        animateTo(checked);
        if (listener != null) {
            listener.onCheckedChanged(checked);
        }
        return super.performClick();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(ui.dp(46), ui.dp(28));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float stroke = Math.max(1f, density);

        int fill = blend(theme.field, theme.accent, progress);
        int border = blend(theme.fieldBorder, theme.accent, progress);
        int knobColor = blend(theme.muted, theme.onAccent, progress);

        track.set(stroke / 2f, stroke / 2f, w - stroke / 2f, h - stroke / 2f);
        float radius = (h - stroke) / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        canvas.drawRoundRect(track, radius, radius, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(border);
        canvas.drawRoundRect(track, radius, radius, paint);

        float knobRadius = Math.min(ui.dp(10), h / 2f - stroke);
        float start = ui.dp(4) + knobRadius;
        float travel = Math.max(0f, w - ui.dp(8) - knobRadius * 2f);
        float cx = start + travel * progress;
        float cy = h / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(knobColor);
        canvas.drawCircle(cx, cy, knobRadius, paint);
    }

    private static int blend(int from, int to, float amount) {
        float clamped = Math.max(0f, Math.min(1f, amount));
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * clamped);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * clamped);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * clamped);
        return Color.rgb(r, g, b);
    }
}
