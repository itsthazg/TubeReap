package com.tubereap.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Rounded grid tile with the TubeReap mark, used by the overview hero. */
public final class HeroTile extends View {
    private final Theme theme;
    private final Ui ui;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF bounds = new RectF();
    private final Drawable icon;

    public HeroTile(Context context, Ui ui) {
        super(context);
        this.ui = ui;
        this.theme = ui.t;
        this.icon = context.getResources().getDrawable(R.drawable.brand_mark);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec),
                MeasureSpec.getSize(heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float radius = ui.dp(10);
        bounds.set(0, 0, w, h);

        clip.reset();
        clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, ui.density()));
        paint.setColor(theme.heroGrid);
        float step = ui.dp(15);
        for (float x = step; x < w; x += step) {
            canvas.drawLine(x, 0, x, h, paint);
        }
        for (float y = step; y < h; y += step) {
            canvas.drawLine(0, y, w, y, paint);
        }
        canvas.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, ui.density()));
        paint.setColor(theme.heroOutline);
        float inset = ui.dp(6);
        canvas.drawRoundRect(new RectF(inset, inset, w - inset, h - inset),
                Math.max(0f, radius - inset), Math.max(0f, radius - inset), paint);

        float aspect = (float) icon.getIntrinsicWidth() / icon.getIntrinsicHeight();
        float drawW = w * 0.87f;
        float drawH = drawW / aspect;
        if (drawH > h * 0.86f) {
            drawH = h * 0.86f;
            drawW = drawH * aspect;
        }
        int left = Math.round((w - drawW) / 2f);
        int top = Math.round((h - drawH) / 2f);
        icon.setBounds(left, top, left + Math.round(drawW), top + Math.round(drawH));
        icon.draw(canvas);
    }
}
