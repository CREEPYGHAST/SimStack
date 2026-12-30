package io.github.creepyghast.simstack;

import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Narrow, read-only contract for the shipped HyperOS 4 SystemUI classes. */
final class UiBindings {
    private static final String BASE = "com.android.systemui.statusbar.";
    private static final String MOBILE = BASE + "pipeline.mobile.ui.view.";
    final Class<?> mobile;
    final Field subId, layoutFrom, ignoredSlots, iconState;
    final Method measure, visible, blocked, removed;
    private final ClassLoader loader;
    private final int[] normal = new int[5], voice = new int[5];
    private int noService;
    int group, signal, signalBox, single, type, height;
    final int[] badges = new int[8];
    static final int SATELLITE = 1 << 5;
    static final int SPECIAL = (1 << 1) | (1 << 6);
    boolean ready, builtIn;

    UiBindings(ClassLoader cl) throws ReflectiveOperationException {
        loader = cl;
        Class<?> host = cl.loadClass(BASE + "views.MiuiStatusIconContainer");
        mobile = cl.loadClass(MOBILE + "ModernStatusBarMobileView");
        Class<?> api = cl.loadClass(BASE + "StatusIconDisplayable");
        measure = host.getDeclaredMethod("onMeasure", int.class, int.class);
        layoutFrom = host.getField("_layoutFrom");
        ignoredSlots = host.getField("ignoredSlots");
        subId = mobile.getField("subId");
        iconState = mobile.getField("iconVisibleState");
        visible = api.getMethod("isIconVisible");
        blocked = api.getMethod("isIconBlocked");
        removed = api.getMethod("getRemoveFlag");
    }

    private static int required(Resources r, String type, String name) {
        int id = r.getIdentifier(name, type, StackRules.PACKAGE);
        if (id == 0) throw new IllegalStateException("Missing " + name);
        return id;
    }

    void loadResources(Resources r) {
        group = required(r, "id", "mobile_group");
        signal = required(r, "id", "mobile_signal");
        signalBox = required(r, "id", "mobile_signal_container");
        single = required(r, "id", "mobile_type_single");
        type = required(r, "id", "mobile_type");
        height = required(r, "dimen", "status_bar_icon_height");
        String[] names = {"mobile_roaming", "mobile_small_roam", "mobile_volte_no_service",
                "mobile_vowifi", "mobile_speech_hd", "mobile_satellite", "mobile_special_5G", "mobile_volte"};
        for (int i = 0; i < names.length; i++) badges[i] = required(r, "id", names[i]);
        noService = required(r, "drawable", "stat_sys_signal_null");
        for (int i = 0; i < 5; i++) {
            normal[i] = required(r, "drawable", "stat_sys_signal_" + i);
            voice[i] = required(r, "drawable", "stat_sys_signal_" + i + "_no_voice");
        }
        builtIn = r.getIdentifier("status_bar_stacked_mobile_signal_group", "layout", StackRules.PACKAGE) != 0;
        try {
            loader.loadClass(MOBILE + "ModernStatusBarStackedMobileView");
            builtIn = true;
        } catch (ClassNotFoundException absent) {
            // Expected on OS4.0.8.0.XPBCNXM.
        }
        ready = true;
    }

    boolean ignored(ViewGroup host) throws IllegalAccessException {
        return ((List<?>) ignoredSlots.get(host)).contains("mobile");
    }

    boolean active(ViewGroup root) throws ReflectiveOperationException {
        return (boolean) visible.invoke(root) && !(boolean) blocked.invoke(root)
                && !(boolean) removed.invoke(root);
    }

    int level(ImageView image) {
        Object tag = image.getTag();
        return tag instanceof Integer id ? StackRules.level(id, noService, normal, voice)
                : StackRules.UNKNOWN;
    }

    /** Cache direct view references, never retain a SystemUI activity globally. */
    final class Slot {
        final ViewGroup root, groupView, box;
        final ImageView bars, typeIcon;
        final TextView label;
        final ImageView[] indicators = new ImageView[badges.length];
        private CharSequence lastRaw;
        private String lastType = "";

        Slot(ViewGroup view) {
            root = view;
            groupView = view.requireViewById(group);
            bars = view.requireViewById(signal);
            box = view.requireViewById(signalBox);
            label = view.requireViewById(single);
            typeIcon = view.requireViewById(type);
            for (int i = 0; i < badges.length; i++) indicators[i] = view.findViewById(badges[i]);
            if (bars.getParent() != box || groupView.getParent() != root) {
                throw new IllegalStateException("Unexpected mobile view hierarchy");
            }
        }

        int sub() throws IllegalAccessException { return subId.getInt(root); }

        boolean showing() throws IllegalAccessException {
            return root.getVisibility() == View.VISIBLE && groupView.getVisibility() == View.VISIBLE
                    && bars.getVisibility() == View.VISIBLE && box.getVisibility() == View.VISIBLE
                    && iconState.getInt(root) == 0;
        }

        int flags() {
            int flags = 0;
            for (int i = 0; i < indicators.length; i++) {
                ImageView icon = indicators[i];
                if (icon != null && icon.getVisibility() == View.VISIBLE && icon.getDrawable() != null)
                    flags |= 1 << i;
            }
            return flags;
        }

        String network() {
            CharSequence raw = label.getText();
            if (raw != lastRaw || (raw != null && !(raw instanceof String) && !lastType.contentEquals(raw))) {
                lastType = StackRules.network(raw);
                lastRaw = raw;
            }
            return lastType;
        }
    }
}
