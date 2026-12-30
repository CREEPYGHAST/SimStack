package io.github.creepyghast.simstack;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Static examples only. The settings app does not request access to the user's SIMs. */
final class Preview extends View {
    private final StackGlyph glyph = new StackGlyph();
    private final boolean panel;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean stacked = true;
    private final int lit, dim;

    public Preview(Context context) {
        this(context, false, false);
    }

    Preview(Context context, boolean panel, boolean night) {
        super(context);
        this.panel = panel;
        lit = night ? 0xffb8f5e1 : 0xff125248;
        dim = night ? 0x55b8f5e1 : 0x48125248;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void showStack(boolean active) {
        stacked = active;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float side = Math.min(getHeight() * .72f, getWidth() / 3.5f);
        float y = (getHeight() - side) * .5f;
        if (stacked) {
            int width = glyph.measure(side, "5G", panel ? "4G" : "", panel);
            glyph.draw(canvas, (getWidth() - width) * .5f, y, width, 4, 2, lit, dim, false);
        } else {
            float x = (getWidth() - side * 2.1f) * .5f;
            for (int card = 0; card < 2; card++) {
                for (int i = 0; i < 4; i++) {
                    float left = x + (.1f + i * .215f + card * 1.1f) * side;
                    paint.setColor(i < (card == 0 ? 4 : 2) ? lit : dim);
                    canvas.drawRoundRect(left, y + (.60f - .14f * i) * side,
                            left + .135f * side, y + .82f * side, .064f * side, .064f * side, paint);
                }
            }
        }
    }
}
