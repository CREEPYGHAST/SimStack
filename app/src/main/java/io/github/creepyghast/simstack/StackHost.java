package io.github.creepyghast.simstack;

import android.graphics.Matrix;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import static io.github.creepyghast.simstack.StackRules.*;
import io.github.creepyghast.simstack.UiBindings.Slot;

/** Per-container state. Do not add Views to MiuiStatusIconContainer, which casts every
 * child to StatusIconDisplayable. Keep both native bindings collecting their flows. */
final class StackHost implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
    private final ViewGroup host;
    private final StackModule owner;
    private final UiBindings ui;
    private final StackLayer layer;
    private final Matrix toHost = new Matrix();
    private final Cover upperCover = new Cover(), lowerCover = new Cover(), typeCover = new Cover();
    private ViewTreeObserver observer;
    private Slot a, b, measuredTop, top, bottom;
    private ViewGroup.LayoutParams narrow, wide;
    private int savedNarrow, savedWide;
    private int mode, measuredWidth, desiredWidth, size;
    private int topLevel, bottomLevel;
    private String upperText = "", lowerText = "";
    private boolean needsMeasure, painted;

    StackHost(ViewGroup host, StackModule owner, UiBindings ui) {
        this.host = host;
        this.owner = owner;
        this.ui = ui;
        layer = new StackLayer(owner);
        host.addOnAttachStateChangeListener(this);
    }

    void beforeMeasure(int requested) throws ReflectiveOperationException {
        needsMeasure = false;
        if (mode != requested) unpaint();
        mode = requested;
        ViewGroup first = null, second = null;
        int count = 0;
        if (mode != NATIVE && !owner.airplane && !ui.ignored(host)) {
            for (int i = 0; i < host.getChildCount(); i++) {
                View child = host.getChildAt(i);
                if (!ui.mobile.isInstance(child)) continue;
                count++;
                if (count == 1) first = (ViewGroup) child;
                else if (count == 2) second = (ViewGroup) child;
            }
        }
        if (count != 2 || !ui.active(first) || !ui.active(second)) {
            clearPair();
            return;
        }
        if (a == null || a.root != first || b.root != second) {
            clearPair();
            a = ui.new Slot(first);
            b = ui.new Slot(second);
            observer = host.getViewTreeObserver();
            observer.addOnPreDrawListener(this);
        }
        size = host.getResources().getDimensionPixelSize(ui.height);
        evaluate();
        if (top == null) unpaint();
        measuredTop = top;
        measuredWidth = desiredWidth;
        if (top == null) return;

        // measureChild consults these values synchronously. No setLayoutParams, no nested layout.
        ViewGroup.LayoutParams secondary = bottom.root.getLayoutParams();
        ViewGroup.LayoutParams primary = top.root.getLayoutParams();
        if (secondary == primary || primary == null || secondary == null)
            throw new IllegalStateException("Missing independent mobile LayoutParams");
        savedNarrow = secondary.width;
        narrow = secondary;
        // HyperOS caches blur radius changes even when a zero-width icon skips
        // the actual blur reset. Leave one physical pixel, fully clipped below.
        secondary.width = 1;
        if (mode == CONTROL) {
            savedWide = primary.width;
            wide = primary;
            primary.width = desiredWidth;
        }
    }

    void restoreWidths() {
        if (narrow != null) { narrow.width = savedNarrow; narrow = null; }
        if (wide != null) { wide.width = savedWide; wide = null; }
    }

    private void evaluate() throws IllegalAccessException {
        top = bottom = null;
        desiredWidth = 0;
        if (a == null || size <= 0 || a.root.getParent() != host || b.root.getParent() != host
                || !a.showing() || !b.showing()) return;
        int idA = a.sub(), idB = b.sub();
        int levelA = ui.level(a.bars), levelB = ui.level(b.bars);
        boolean reverse = secondFirst(idA, idB, owner.dataId);
        int flagsA = a.flags(), flagsB = b.flags();
        // The control center has no room for standalone roaming/voice badges next to both RATs.
        boolean special = mode == CONTROL ? (flagsA | flagsB) != 0
                : ((flagsA | flagsB) & UiBindings.SATELLITE) != 0
                || ((reverse ? flagsB : flagsA) & UiBindings.SPECIAL) != 0;
        if (!eligible(2, idA, idB, levelA, levelB, owner.airplane, special)) return;
        top = reverse ? b : a;
        bottom = reverse ? a : b;
        topLevel = reverse ? levelB : levelA;
        bottomLevel = reverse ? levelA : levelB;
        // Keep the system's policy for showing RAT text on the status bar, including Wi-Fi.
        upperText = mode == CONTROL || (top.typeIcon.getVisibility() == View.VISIBLE
                && top.typeIcon.getDrawable() != null) ? top.network() : "";
        lowerText = mode == CONTROL ? bottom.network() : "";
        desiredWidth = layer.measure(size, upperText, lowerText, mode == CONTROL);
    }

    @Override public boolean onPreDraw() {
        try {
            if (a == null || !host.isShown()) return true;
            // A strength/tint change often invalidates a drawable without a measure pass.
            // Only ask for another layout if the geometry actually changed.
            evaluate();
            if (top != measuredTop || desiredWidth != measuredWidth) {
                // During a valid handover, keep the last composed frame until the
                // new primary has been measured. Never expose the collapsed SIM.
                if (top == null) unpaint();
                if (!needsMeasure) {
                    needsMeasure = true;
                    host.requestLayout();
                }
                return true;
            }
            if (top == null) {
                unpaint();
                return true;
            }
            boolean cc = mode == CONTROL;
            ViewGroup anchor = cc ? top.root : top.box;
            View hidden = cc ? top.groupView : top.bars;
            int side = cc ? size : Math.min(top.bars.getWidth(), top.bars.getHeight());
            int w = cc ? desiredWidth : layer.measure(side, upperText, lowerText, false);
            if (side <= 0 || host.getWidth() <= 0 || host.getHeight() <= 0
                    || anchor.getWidth() <= 0 || anchor.getHeight() <= 0) {
                unpaint();
                return true;
            }
            boolean rtl = host.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            float x = cc ? (anchor.getWidth() - w) * .5f : top.bars.getX() - (rtl ? 0 : w - side);
            float y = cc ? (anchor.getHeight() - side) * .5f : top.bars.getY();
            int lit = top.label.getCurrentTextColor();
            if (top.bars.getImageTintList() != null) lit = top.bars.getImageTintList().getDefaultColor();

            // Both the SIM root and its inner signal box can receive MiSelfBlur.
            // Draw above both, following only their geometry and opacity. Walk
            // the short local chain so ancestor/window transforms aren't applied twice.
            toHost.reset();
            float alpha = hidden.getAlpha();
            for (View child = anchor; child != host; ) {
                if (!(child.getParent() instanceof ViewGroup parent)
                        || child.getVisibility() != View.VISIBLE) {
                    unpaint();
                    return true;
                }
                alpha *= child.getAlpha();
                Matrix local = child.getMatrix();
                if (!local.isIdentity()) toHost.postConcat(local);
                toHost.postTranslate(child.getLeft() - parent.getScrollX(),
                        child.getTop() - parent.getScrollY());
                child = parent;
            }
            layer.update(host.getWidth(), host.getHeight(), toHost, x, y, w, side,
                    topLevel, bottomLevel, upperText, lowerText, lit, rtl, cc, alpha);
            if (!painted) {
                host.getOverlay().add(layer);
                painted = true;
            }
            upperCover.cover(hidden);
            if (!cc && !upperText.isEmpty()) typeCover.cover(top.typeIcon);
            else typeCover.restore();
            lowerCover.cover(bottom.root);
        } catch (Throwable error) {
            owner.stop(error);
        }
        return true;
    }

    private void unpaint() {
        upperCover.restore();
        lowerCover.restore();
        typeCover.restore();
        if (painted) {
            host.getOverlay().remove(layer);
            painted = false;
        }
    }

    private void clearPair() {
        unpaint();
        if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this);
        observer = null;
        a = b = measuredTop = top = bottom = null;
    }

    void disable() {
        restoreWidths();
        clearPair();
        host.requestLayout();
    }

    @Override public void onViewDetachedFromWindow(View v) {
        try {
            restoreWidths();
            clearPair();
            host.removeOnAttachStateChangeListener(this);
            owner.detached(host);
        } catch (Throwable error) { owner.stop(error); }
    }
    @Override public void onViewAttachedToWindow(View v) {}

    /** Clip drawing without changing any visibility, alpha, tag or drawable that SystemUI owns. */
    private static final class Cover {
        final Rect empty = new Rect(), original = new Rect(), temp = new Rect();
        View view;
        boolean hadClip;

        void cover(View target) {
            if (view != target) {
                restore();
                view = target;
                hadClip = view.getClipBounds(original);
                view.setClipBounds(empty);
            } else if (!view.getClipBounds(temp) || !temp.equals(empty)) {
                hadClip = view.getClipBounds(original);
                view.setClipBounds(empty);
            }
        }

        void restore() {
            if (view != null && view.getClipBounds(temp) && temp.equals(empty))
                view.setClipBounds(hadClip ? original : null);
            view = null;
        }
    }
}
