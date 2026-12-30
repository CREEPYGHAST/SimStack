package io.github.creepyghast.simstack;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.Rect;

/** Draw on the host canvas. The preview uses exactly the same renderer. */
final class StackGlyph {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Rect bounds = new Rect();
    private final Label top = new Label(), bottom = new Label();
    private float unit, textSize, inset, statusCenter;
    private boolean panel;
    private static final Typeface PANEL_FACE = Typeface.create(Typeface.DEFAULT, 650, false);

    // Resolve the ROM font once. Xiaomi's MiSans variable font uses 700 for Heavy.
    private static final class StatusFont {
        static final Typeface FACE = load();
        private static Typeface load() {
            try {
                Typeface face = new Typeface.Builder("/system/fonts/MiSansVF.ttf")
                        .setFontVariationSettings("'wght' 700").build();
                if (face != null) return face;
            } catch (RuntimeException unavailable) {
                // Other builds may not provide the Xiaomi font.
            }
            return Typeface.create(Typeface.DEFAULT, 800, false);
        }
    }

    private final class Label {
        String text = "", base = "";
        int plus;
        float mainWidth, total, baseline, plusBaseline, plusSize, capHeight;

        void measure(String value) {
            text = value;
            plus = value.endsWith("++") ? 2 : value.endsWith("+") ? 1 : 0;
            base = value.substring(0, value.length() - plus);
            ink.setTextSize(textSize);
            mainWidth = ink.measureText(base);
            ink.getTextBounds("5G", 0, 2, bounds);
            baseline = -bounds.exactCenterY();
            capHeight = bounds.height();
            total = mainWidth;
            if (plus > 0) {
                plusSize = (plus == 1 ? 5f : 4.3f) * unit;
                ink.setTextSize(plusSize);
                ink.getTextBounds("+", 0, 1, bounds);
                plusBaseline = -bounds.exactCenterY();
                total += ink.measureText("+");
            }
        }

        void draw(Canvas c, float edge, float center, boolean rtl, int color) {
            if (text.isEmpty()) return;
            ink.setColor(color);
            float start = rtl ? edge : edge - total;
            ink.setTextSize(textSize);
            c.drawText(base, start, center + baseline, ink);
            if (plus == 0) return;
            ink.setTextSize(plusSize);
            float y = center + plusBaseline;
            float jump = plus == 2 ? 1.37f * unit : 0;
            c.drawText("+", start + mainWidth, y - jump, ink);
            if (plus == 2) c.drawText("+", start + mainWidth, y + jump, ink);
        }
    }

    int measure(float iconSize, String first, String second, boolean controlCenter) {
        float u = iconSize / 20f;
        if (unit != u || panel != controlCenter || !top.text.equals(first) || !bottom.text.equals(second)) {
            unit = u;
            panel = controlCenter;
            ink.setTypeface(panel ? PANEL_FACE : StatusFont.FACE);
            textSize = (panel ? 6f : 7.5f) * u;
            top.measure(first);
            bottom.measure(second);
            if (!panel) {
                // Fit variable length network names above the short bars. Stop before bar 3.
                float limit = 12.9f * u;
                if (top.total > limit && u > 0) {
                    float suffix = top.total - top.mainWidth;
                    textSize *= (limit - suffix) / top.mainWidth;
                    top.measure(first);
                }
                // A short label sits above the first bar. Wider labels use the space above
                // both short bars, with their lower ink edge kept clear of the second bar.
                if (top.total <= 11.4f * u && top.plus == 0) {
                    inset = Math.min(6.3f * u, top.total * .5f + u);
                    statusCenter = Math.min(5.75f * u, 8.85f * u - top.capHeight * .5f);
                } else {
                    inset = Math.min(9.6f * u, top.total * .5f + 2.15f * u);
                    statusCenter = Math.min(4.8f * u, 7.7f * u - top.capHeight * .5f);
                }
            }
        }
        if (!panel) return (int) Math.ceil(iconSize + Math.max(0f, top.total - inset));
        float text = Math.max(top.total, bottom.total);
        return (int) Math.ceil(iconSize + (text > 0 ? text + unit : 0));
    }

    void draw(Canvas c, float x, float y, float width, int primary, int secondary,
              int lit, int dim, boolean rtl) {
        float d = unit;
        if (d <= 0) return;
        float left = rtl ? x : x + width - 20 * d;
        if (panel) {
            float edge = rtl ? left + 20.8f * d : left - 0.8f * d;
            top.draw(c, edge, y + 6.35f * d, rtl, primary < 0 ? dim : lit);
            bottom.draw(c, edge, y + 13.75f * d, rtl, secondary < 0 ? dim : lit);
        } else if (primary != StackRules.NO_SERVICE) {
            float edge = left + (rtl ? 20 * d - inset : inset);
            top.draw(c, edge, y + statusCenter, rtl, lit);
        }

        // Four rounded bars and a second row of short, pill-shaped indicators.
        float radius = 1.22f * d;
        for (int i = 0; i < 4; i++) {
            float cx = left + (rtl ? 16.6f - 4.25f * i : 3.4f + 4.25f * i) * d;
            float h = switch (i) { case 0 -> 2.45f; case 1 -> 3.85f; case 2 -> 6.15f; default -> 8.45f; };
            ink.setColor(i < primary ? lit : dim);
            c.drawRoundRect(cx - radius, y + (12.32f - h) * d, cx + radius,
                    y + 12.32f * d, radius, radius, ink);
            ink.setColor(i < secondary ? lit : dim);
            c.drawRoundRect(cx - radius, y + 13.72f * d, cx + radius,
                    y + 16.13f * d, radius, radius, ink);
        }
        if (primary == StackRules.NO_SERVICE) {
            float mid = left + (rtl ? 15.45f : 4.55f) * d;
            float cy = y + 6.45f * d;
            ink.setColor(lit);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeWidth(1.16f * d);
            float r = 1.55f * d;
            c.drawLine(mid - r, cy - r, mid + r, cy + r, ink);
            c.drawLine(mid - r, cy + r, mid + r, cy - r, ink);
        }
    }
}
