package io.github.creepyghast.simstack;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.SubscriptionManager;
import android.util.Log;
import android.view.Display;
import android.view.ViewGroup;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/** One hook, confined to the main SystemUI process. All view work stays on its UI thread. */
public final class StackModule extends XposedModule {
    private static final String TAG = "SimStack";
    private final WeakHashMap<ViewGroup, WeakReference<StackHost>> hosts = new WeakHashMap<>();
    private final SharedPreferences.OnSharedPreferenceChangeListener changed =
            (preferences, key) -> updateSettings(preferences);
    private String process;
    private Handler main;
    private boolean status = true, panel = true, stopped;
    private UiBindings ui;
    private SharedPreferences prefs;
    int dataId = -1;
    boolean airplane;

    @Override public void onModuleLoaded(ModuleLoadedParam param) {
        process = param.getProcessName();
    }

    @Override public void onPackageReady(PackageReadyParam param) {
        if (!StackRules.PACKAGE.equals(process) || !StackRules.PACKAGE.equals(param.getPackageName())
                || !param.isFirstPackage()) return;
        try {
            main = new Handler(Looper.getMainLooper());
            ui = new UiBindings(param.getClassLoader());
            prefs = getRemotePreferences(StackRules.GROUP);
            prefs.registerOnSharedPreferenceChangeListener(changed);
            readSettings(prefs);
            hook(ui.measure).intercept(this::measure);
            log(Log.INFO, TAG, "SystemUI ready, status=" + status + ", panel=" + panel);
        } catch (Throwable e) {
            stopped = true;
            log(Log.WARN, TAG, "Unsupported SystemUI or framework. Leaving icons untouched.", e);
        }
    }

    private void readSettings(SharedPreferences preferences) {
        status = preferences.getBoolean(StackRules.BAR, true);
        panel = preferences.getBoolean(StackRules.PANEL, true);
    }

    private void updateSettings(SharedPreferences preferences) {
        main.post(() -> {
            try {
                readSettings(preferences);
                relayout();
            } catch (Throwable error) {
                stop(error);
            }
        });
    }

    private void relayout() {
        for (ViewGroup view : hosts.keySet()) {
            if (view != null) view.requestLayout();
        }
    }

    private void readSubscriptions(Context context) {
        dataId = SubscriptionManager.getDefaultDataSubscriptionId();
        airplane = Settings.Global.getInt(context.getContentResolver(),
                Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
    }

    private void initialize(Context context) {
        ui.loadResources(context.getResources());
        readSubscriptions(context);
        IntentFilter filter = new IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        filter.addAction("android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED");
        filter.addAction(SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED);
        // The telephony process sends these broadcasts. Never trust an ID supplied in extras.
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context ignored, Intent intent) {
                if (stopped) return;
                try {
                    readSubscriptions(context);
                    relayout();
                } catch (Throwable error) {
                    stop(error);
                }
            }
        }, filter, Context.RECEIVER_EXPORTED);
        log(Log.INFO, TAG, "Signal resources ready, built-in stacking=" + ui.builtIn);
    }

    private Object measure(XposedInterface.Chain chain) throws Throwable {
        if (stopped || Looper.myLooper() != Looper.getMainLooper()) return chain.proceed();
        StackHost controller = null;
        try {
            ViewGroup view = (ViewGroup) chain.getThisObject();
            if (view != null && view.isAttachedToWindow() && view.getDisplay() != null
                    && view.getDisplay().getDisplayId() == Display.DEFAULT_DISPLAY) {
                if (!ui.ready) initialize(view.getContext().getApplicationContext());
                WeakReference<StackHost> ref = hosts.get(view);
                controller = ref == null ? null : ref.get();
                int mode = StackRules.mode(ui.layoutFrom.getInt(view), status, panel, ui.builtIn);
                if (controller == null) {
                    controller = new StackHost(view, this, ui);
                    hosts.put(view, new WeakReference<>(controller));
                }
                controller.beforeMeasure(mode);
            }
        } catch (Throwable error) {
            if (controller != null) controller.restoreWidths();
            stop(error);
        }
        try {
            // Exactly one invocation of the OEM measurement, even when a hook cannot run.
            return chain.proceed();
        } finally {
            if (controller != null) controller.restoreWidths();
        }
    }

    void detached(ViewGroup host) { hosts.remove(host); }

    void stop(Throwable error) {
        if (stopped) return;
        stopped = true;
        for (WeakReference<StackHost> item : hosts.values()) {
            StackHost host = item.get();
            if (host != null) {
                try { host.disable(); } catch (Throwable ignored) {}
            }
        }
        log(Log.WARN, TAG, "Restored native icons for this process after an unexpected layout.", error);
    }
}
