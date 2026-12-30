package io.github.creepyghast.simstack;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/** The settings process uses only libxposed service, never the injected module API. */
public final class StackApp extends Application implements XposedServiceHelper.OnServiceListener {
    private final Handler main = new Handler(Looper.getMainLooper());
    XposedService service;
    Runnable listener;

    @Override public void onCreate() {
        super.onCreate();
        XposedServiceHelper.registerListener(this);
    }

    @Override public void onServiceBind(XposedService target) {
        main.post(() -> {
            service = target;
            if (listener != null) listener.run();
        });
    }

    @Override public void onServiceDied(XposedService target) {
        main.post(() -> {
            if (service != target) return;
            service = null;
            if (listener != null) listener.run();
        });
    }
}
