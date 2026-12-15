package com.termux.shared.theme;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * A flat surface background with the Appearance corner treatment for non-Compose views.
 *
 * A negative or zero radius is a rectangle; Rounded draws arcs and Cut draws diagonals with the
 * same area-removing chamfer Compose uses. An opaque outline colour draws a stroke inside the
 * surface; a zero-alpha colour leaves the surface borderless.
 */
public final class TermuxCornerDrawable extends Drawable {

    private final float radiusPx;
    private final boolean cut;
    private final int fillColor;
    private final int outlineColor;
    private final float outlineWidthPx;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path fillPath = new Path();
    private final Path outlinePath = new Path();
    private final Rect bounds = new Rect();
    private final RectF outlineRect = new RectF();

    public TermuxCornerDrawable(
            float radiusPx,
            boolean cut,
            int fillColor,
            int outlineColor,
            float outlineWidthPx
    ) {
        this.radiusPx = Math.max(0f, radiusPx);
        this.cut = cut;
        this.fillColor = fillColor;
        this.outlineColor = outlineColor;
        this.outlineWidthPx = Color.alpha(outlineColor) > 0 ? Math.max(0f, outlineWidthPx) : 0f;

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(fillColor);

        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeWidth(this.outlineWidthPx);
        outlinePaint.setColor(outlineColor);
    }

    /** Creates the drawable from dp measurements and a display density. */
    public static TermuxCornerDrawable create(
            int fillColor,
            boolean cut,
            int radiusDp,
            int outlineColor,
            float density
    ) {
        return new TermuxCornerDrawable(
                Math.max(0, radiusDp) * density,
                cut,
                fillColor,
                outlineColor,
                density
        );
    }

    public boolean isCornerCut() {
        return cut;
    }

    public float getCornerRadiusPx() {
        return radiusPx;
    }

    public int getFillColor() {
        return fillColor;
    }

    public int getOutlineColor() {
        return outlineColor;
    }

    public float getOutlineWidthPx() {
        return outlineWidthPx;
    }

    @Override
    protected void onBoundsChange(@NonNull Rect bounds) {
        this.bounds.set(bounds);
        buildPath(fillPath, bounds.left, bounds.top, bounds.right, bounds.bottom);
        if (outlineWidthPx > 0f) {
            float inset = outlineWidthPx / 2f;
            outlineRect.set(bounds);
            outlineRect.inset(inset, inset);
            buildPath(
                    outlinePath,
                    outlineRect.left,
                    outlineRect.top,
                    outlineRect.right,
                    outlineRect.bottom
            );
        } else {
            outlinePath.reset();
        }
    }

    private void buildPath(Path path, float left, float top, float right, float bottom) {
        path.reset();
        float width = right - left;
        float height = bottom - top;
        if (width <= 0f || height <= 0f) return;

        if (cut) {
            float chamfer = TermuxCornerGeometry.chamferCutPx(radiusPx, Math.min(width, height));
            if (chamfer <= 0f) {
                path.addRect(left, top, right, bottom, Path.Direction.CW);
                return;
            }
            path.moveTo(left + chamfer, top);
            path.lineTo(right - chamfer, top);
            path.lineTo(right, top + chamfer);
            path.lineTo(right, bottom - chamfer);
            path.lineTo(right - chamfer, bottom);
            path.lineTo(left + chamfer, bottom);
            path.lineTo(left, bottom - chamfer);
            path.lineTo(left, top + chamfer);
            path.close();
            return;
        }

        float radius = Math.min(radiusPx, Math.min(width, height) / 2f);
        path.addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (bounds.isEmpty()) return;
        canvas.drawPath(fillPath, fillPaint);
        if (outlineWidthPx > 0f) {
            canvas.drawPath(outlinePath, outlinePaint);
        }
    }

    @Override
    public void getOutline(@NonNull Outline outline) {
        if (bounds.isEmpty()) {
            outline.setEmpty();
            return;
        }
        if (!cut) {
            float radius = Math.min(radiusPx, Math.min(bounds.width(), bounds.height()) / 2f);
            outline.setRoundRect(bounds, radius);
            return;
        }
        try {
            outline.setConvexPath(fillPath);
            if (!outline.canClip()) outline.setRect(bounds);
        } catch (IllegalArgumentException e) {
            outline.setRect(bounds);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        fillPaint.setAlpha(alpha);
        outlinePaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        outlinePaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
