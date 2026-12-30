package io.github.creepyghast.simstack;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import io.github.libxposed.service.XposedService;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

public final class SettingsActivity extends Activity {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private StackApp app;
    private TextView status, help;
    private SharedPreferences prefs;
    private final Switch[] switches = new Switch[2];
    private final Preview[] examples = new Preview[2];
    private boolean night, loading, saving, inFront;
    private int text, hint, accent, paper, wash;
    private int generation;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        app = (StackApp) getApplication();
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        text = night ? 0xffeef5f4 : 0xff162320;
        hint = night ? 0xffb1c0be : 0xff566663;
        accent = night ? 0xff82decc : 0xff006d60;
        paper = night ? 0xff1f2627 : 0xffffffff;
        wash = night ? 0xff153832 : 0xffe4f3ef;

        ScrollView page = new ScrollView(this);
        page.setClipToPadding(false);
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            var i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int side = Math.max(dp(20), (v.getWidth() - dp(520)) / 2);
            v.setPadding(i.left + side, i.top, i.right + side, i.bottom + dp(24));
            return insets;
        });
        LinearLayout body = column();
        page.addView(body, new ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        TextView wordmark = label(getString(R.string.wordmark), 12, accent, 650);
        wordmark.setLetterSpacing(.1f);
        add(body, wordmark, 32);
        TextView title = label(getString(R.string.title), 30, text, 700);
        title.setAccessibilityHeading(true);
        add(body, title, 6);
        status = label(getString(R.string.connecting), 14, hint, 500);
        add(body, status, 7);

        add(body, card(0, getString(R.string.bar_title), getString(R.string.bar_desc)), 24);
        add(body, card(1, getString(R.string.panel_title), getString(R.string.panel_desc)), 14);

        help = label("", 14, hint, 400);
        add(body, help, 20);
        add(body, label(getString(R.string.footnote), 13, hint, 400), 10);
        setContentView(page);
    }

    private LinearLayout card(int index, String title, String subtitle) {
        LinearLayout card = column();
        card.setPadding(dp(18), dp(14), dp(18), dp(17));
        card.setBackground(round(paper, 22));
        Switch toggle = new Switch(this);
        switches[index] = toggle;
        toggle.setText(title);
        toggle.setTextSize(18);
        toggle.setTextColor(text);
        toggle.setTypeface(Typeface.create(Typeface.DEFAULT, 600, false));
        toggle.setMinHeight(dp(48));
        toggle.setGravity(Gravity.CENTER_VERTICAL);
        toggle.setChecked(true);
        toggle.setEnabled(false);
        toggle.setOnCheckedChangeListener((ignored, checked) -> {
            examples[index].showStack(checked);
            if (!loading && prefs != null) save(index, checked);
        });
        add(card, toggle, 0);
        add(card, label(subtitle, 14, hint, 400), 1);
        Preview example = new Preview(this, index == 1, night);
        examples[index] = example;
        example.setBackground(round(wash, 14));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(MATCH_PARENT, dp(78));
        size.topMargin = dp(14);
        card.addView(example, size);
        return card;
    }

    @Override protected void onStart() {
        super.onStart();
        inFront = true;
        app.listener = this::connect;
        connect();
    }

    @Override protected void onStop() {
        inFront = false;
        generation++;
        app.listener = null;
        super.onStop();
    }

    private void connect() {
        int check = ++generation;
        prefs = null;
        saving = false;
        enable(false);
        XposedService service = app.service;
        if (service == null) {
            status.setTextColor(hint);
            status.setText(getString(R.string.offline));
            help.setText(getString(R.string.activation));
            return;
        }
        IO.execute(() -> {
            try {
                SharedPreferences remote = service.getRemotePreferences(StackRules.GROUP);
                boolean scoped = service.getScope().contains(StackRules.PACKAGE);
                boolean bar = remote.getBoolean(StackRules.BAR, true);
                boolean panel = remote.getBoolean(StackRules.PANEL, true);
                runOnUiThread(() -> {
                    if (!inFront || generation != check) return;
                    prefs = remote;
                    loading = true;
                    switches[0].setChecked(bar);
                    switches[1].setChecked(panel);
                    loading = false;
                    enable(true);
                    status.setTextColor(scoped ? accent : hint);
                    status.setText(scoped ? getString(R.string.scoped) : getString(R.string.unscoped));
                    help.setText(scoped ? getString(R.string.initial)
                            : getString(R.string.add_scope));
                });
            } catch (Throwable failure) {
                runOnUiThread(() -> {
                    if (inFront && generation == check) error();
                });
            }
        });
    }

    private void save(int index, boolean value) {
        if (saving) return;
        saving = true;
        enable(false);
        int check = generation;
        SharedPreferences remote = prefs;
        IO.execute(() -> {
            boolean ok;
            try {
                ok = remote.edit().putBoolean(index == 0 ? StackRules.BAR : StackRules.PANEL, value).commit();
            } catch (Throwable e) { ok = false; }
            boolean success = ok;
            runOnUiThread(() -> {
                if (!inFront || check != generation) return;
                saving = false;
                if (success) enable(true);
                else {
                    loading = true;
                    switches[index].setChecked(!value);
                    loading = false;
                    error();
                }
            });
        });
    }

    private void error() {
        prefs = null;
        enable(false);
        status.setTextColor(night ? 0xffffbf9b : 0xff9b411a);
        status.setText(getString(R.string.sync_error));
        help.setText(getString(R.string.sync_help));
    }

    private void enable(boolean enabled) {
        for (Switch s : switches) s.setEnabled(enabled);
    }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    private TextView label(String s, int sp, int color, int weight) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        v.setLineSpacing(0, 1.16f);
        return v;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    private void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        lp.topMargin = dp(margin);
        parent.addView(child, lp);
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
}
