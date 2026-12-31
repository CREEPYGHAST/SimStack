package io.github.creepyghast.simstack;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** The only added drawing surface. No background timer, bitmap or frame ticker. */
final class StackLayer extends Drawable {
    private final StackModule owner;
    private final StackGlyph glyph = new StackGlyph();
    private final StackGlyph measuring = new StackGlyph();
    private final Matrix transform = new Matrix();
    private float x, y;
    private int side, width, first, second, lit, dim;
    private String upper = "", lower = "";
    private boolean rtl, panel;

    StackLayer(StackModule owner) { this.owner = owner; }

    int measure(int side, String first, String second, boolean panel) {
        return measuring.measure(side, first, second, panel);
    }

    void update(int parentW, int parentH, Matrix toHost, float x, float y, int width, int side, int first,
                int second, String upper, String lower, int color, boolean rtl, boolean panel, float alpha) {
        int opacity = Math.round(Color.alpha(color) * Math.max(0f, Math.min(1f, alpha)));
        int lit = (color & 0x00ffffff) | (opacity << 24);
        if (getBounds().width() == parentW && getBounds().height() == parentH
                && transform.equals(toHost) && x == this.x && y == this.y && width == this.width && side == this.side
                && first == this.first && second == this.second && rtl == this.rtl && panel == this.panel
                && lit == this.lit && upper.equals(this.upper) && lower.equals(this.lower)) return;
        setBounds(0, 0, parentW, parentH);
        transform.set(toHost);
        this.x = x;
        this.y = y;
        this.width = width;
        this.side = side;
        this.first = first;
        this.second = second;
        this.lit = lit;
        this.dim = (lit & 0x00ffffff) | (Math.round(opacity * .4f) << 24);
        this.upper = upper;
        this.lower = lower;
        this.rtl = rtl;
        this.panel = panel;
        glyph.measure(side, upper, lower, panel);
        invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
        int save = canvas.save();
        try {
            canvas.concat(transform);
            glyph.draw(canvas, x, y, width, first, second, lit, dim, rtl);
        } catch (Throwable error) {
            owner.stop(error);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    @Override public void setAlpha(int value) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @SuppressWarnings("deprecation")
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
