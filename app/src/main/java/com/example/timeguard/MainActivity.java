package com.example.timeguard;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.TimePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.widget.Toast;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class MainActivity extends Activity {
    private LinearLayout root;
    private ScrollView scroll;
    private Theme theme;
    private float d;
    private DialView dial;
    private TextView status, appsValue, fromValue, toValue;
    private View accessCard;
    private DotText today;
    private WeekView week;
    private TextView stats;
    private Overlay preview;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String builtFor;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            boolean access = hasUsageAccess();
            boolean on = Config.prefs(MainActivity.this).getBoolean("enabled", false);
            dial.set(WatchService.sessionMs / 1000, Config.sessionLimit(MainActivity.this));
            accessCard.setVisibility(access ? View.GONE : View.VISIBLE);
            if (access) {
                today.setText(Today.clock(Today.ms));
                week.set(Today.week(MainActivity.this));
                stats.setText("Заходов сегодня: " + Today.opens + "\nДней подряд в лимите: "
                        + Today.streak(MainActivity.this));
            }
            // The service keeps the total fresh; without it, count here now and then.
            if (access && !on && System.currentTimeMillis() % 10_000 < 500) Today.refresh(MainActivity.this);
            status.setText(!access ? "НУЖЕН ДОСТУП" : on ? "СЛЕЖУ" : "ВЫКЛЮЧЕНО");
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        WatchService.createChannels(this);
        d = getResources().getDisplayMetrics().density;
        build(true);
        if (Config.prefs(this).getBoolean("enabled", false) && hasUsageAccess()) {
            startForegroundService(new Intent(this, WatchService.class));
        }
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (hasUsageAccess()) Today.refresh(this);
        // The widget may have changed settings while the app was in the background.
        if (!settingsKey().equals(builtFor)) build(false);
        Widget.update(this);
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    @Override protected void onPause() {
        super.onPause();
        Widget.update(this);
        handler.removeCallbacks(refresh);
    }

    @SuppressWarnings("deprecation")
    private void build(boolean animate) {
        theme = Theme.get(this);
        builtFor = settingsKey();
        getWindow().setStatusBarColor(theme.bg);
        getWindow().setNavigationBarColor(theme.bg);
        getWindow().getDecorView().setSystemUiVisibility(theme.dark ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        root = new LinearLayout(this) {
            private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                if (!theme.grid) return;
                dot.setColor(theme.line);
                for (float y = 12 * d; y < getHeight(); y += 18 * d) {
                    for (float x = 12 * d; x < getWidth(); x += 18 * d) {
                        c.drawCircle(x, y, d, dot);
                    }
                }
            }
        };
        root.setWillNotDraw(false);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(20), px(24), px(20), px(32));
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(theme.bg);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);

        DotText title = new DotText(this, "TIMEGUARD", 4, theme.text);
        root.addView(title, new LinearLayout.LayoutParams(-2, -2));
        if (animate) title.animateIn(900);

        dial = new DialView(this, theme);
        root.addView(dial, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout power = row(card());
        status = text("", 18, theme.text);
        power.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        power.addView(new ToggleView(this, theme,
                Config.prefs(this).getBoolean("enabled", false), this::setEnabledState));

        LinearLayout access = card();
        accessCard = access;
        access.addView(text("Без доступа к статистике приложение не видит, где ты сидишь.", 14, theme.muted));
        pill(access, "Дать доступ", true,
                () -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));

        LinearLayout apps = card();
        apps.addView(text("ЗА ЧЕМ СЛЕДИТЬ", 12, theme.muted));
        appsValue = text("", 18, theme.text);
        apps.addView(appsValue);
        clickable(apps, this::pickApps);

        LinearLayout day = card();
        day.addView(text("СЕГОДНЯ, Ч:ММ", 12, theme.muted));
        today = new DotText(this, Today.clock(Today.ms), 7, theme.text);
        day.addView(today, new LinearLayout.LayoutParams(-2, -2));
        stats = text("", 14, theme.muted);
        day.addView(stats);

        LinearLayout weekCard = card();
        weekCard.addView(text("НЕДЕЛЯ", 12, theme.muted));
        week = new WeekView(this, theme);
        weekCard.addView(week, new LinearLayout.LayoutParams(-1, -2));

        option("СЧЁТЧИК ПОВЕРХ ПРИЛОЖЕНИЯ", "Таймер на экране, пока ты там. Его можно перетащить.",
                "counter", true);
        option("РЕЖИМ «ЖЁСТКАЧ»", "При переборе экран закрывается на 30 секунд.", "hard", true);
        pill(root, "Проверить жёсткач", false, () -> {
            if (!Settings.canDrawOverlays(this)) {
                askOverlay();
                return;
            }
            if (preview == null) preview = new Overlay(this);
            preview.showBlock("Это проверка.");
        });
        option("НОЧНОЙ РЕЖИМ", "С 23:00 до 07:00 лимит за заход короче.", "night", false);
        stepper("НОЧНОЙ ЛИМИТ, МИН", "nightLimit", Config.nightLimit(this), 1, 240);

        stepper("ЛИМИТ В ДЕНЬ, МИН", "daily", Config.daily(this), 5, 720);
        stepper("ЛИМИТ ЗА ЗАХОД, МИН", "limit", Config.limit(this), 1, 240);
        stepper("ПОВТОР КАЖДЫЕ, МИН", "repeat", Config.repeat(this), 1, 240);
        stepper("ПЕРЕРЫВ ДЛЯ СБРОСА, МИН", "pause", Config.pause(this), 1, 240);

        LinearLayout hours = card();
        hours.addView(text("ЧАСЫ РАБОТЫ (РАВНЫЕ = КРУГЛОСУТОЧНО)", 12, theme.muted));
        LinearLayout times = row(hours);
        fromValue = timeButton(times, "from");
        toValue = timeButton(times, "to");

        LinearLayout themes = card();
        themes.addView(text("ТЕМА", 12, theme.muted));
        for (int i = 0; i < Theme.ALL.length; i++) themeRow(themes, i);

        pill(root, "Добавить виджет на экран", false, () -> {
            AppWidgetManager widgets = AppWidgetManager.getInstance(this);
            if (widgets.isRequestPinAppWidgetSupported()) {
                widgets.requestPinAppWidget(new ComponentName(this, Widget.class), null, null);
            } else {
                Toast.makeText(this, "Добавь виджет через долгое нажатие на рабочем столе",
                        Toast.LENGTH_LONG).show();
            }
        });
        pill(root, "Проверить уведомление", true,
                () -> WatchService.alert(this, Config.limit(this)));
        pill(root, "Настройки в системе", false,
                () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()))));
        updateButtons();

        if (animate) {
            for (int i = 1; i < root.getChildCount(); i++) {
                View v = root.getChildAt(i);
                v.setAlpha(0);
                v.setTranslationY(px(40));
                v.animate().alpha(1).translationY(0).setStartDelay(i * 60L).setDuration(450)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        }
    }

    /** Rebuilds the screen and cross-fades from a snapshot of the old theme. */
    private void switchTheme(int index) {
        if (index == Theme.index(this)) return;
        Bitmap old = Bitmap.createBitmap(scroll.getWidth(), scroll.getHeight(), Bitmap.Config.ARGB_8888);
        // Draw the visible part only: background first, then the content shifted by the scroll.
        int y = scroll.getScrollY();
        Canvas c = new Canvas(old);
        c.drawColor(theme.bg);
        c.translate(scroll.getPaddingLeft(), scroll.getPaddingTop() - y);
        root.draw(c);
        Config.prefs(this).edit().putInt("theme", index).apply();
        build(false);
        scroll.post(() -> scroll.scrollTo(0, y));
        ImageView ghost = new ImageView(this);
        ghost.setImageBitmap(old);
        FrameLayout content = findViewById(android.R.id.content);
        content.addView(ghost);
        ghost.animate().alpha(0).setDuration(450).withEndAction(() -> content.removeView(ghost)).start();
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    private void option(String title, String hint, String key, boolean needsOverlay) {
        LinearLayout c = card();
        LinearLayout r = row(c);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 14, theme.text));
        texts.addView(text(hint, 12, theme.muted));
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        ToggleView toggle = new ToggleView(this, theme,
                Config.prefs(this).getBoolean(key, false), on -> {
            if (on && needsOverlay && !Settings.canDrawOverlays(this)) {
                askOverlay();
                return false;
            }
            Config.prefs(this).edit().putBoolean(key, on).apply();
            return true;
        });
        toggle.setContentDescription(title);
        r.addView(toggle);
    }

    private void askOverlay() {
        Toast.makeText(this, "Разреши TimeGuard показ поверх других приложений и включи ещё раз",
                Toast.LENGTH_LONG).show();
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    private boolean setEnabledState(boolean on) {
        if (on && !hasUsageAccess()) {
            ValueAnimator shake = ValueAnimator.ofFloat(0, 1).setDuration(400);
            shake.addUpdateListener(a -> {
                float t = (float) a.getAnimatedValue();
                accessCard.setTranslationX((float) Math.sin(t * Math.PI * 6) * px(10) * (1 - t));
            });
            shake.start();
            return false;
        }
        Config.prefs(this).edit().putBoolean("enabled", on).apply();
        Intent service = new Intent(this, WatchService.class);
        if (on) startForegroundService(service);
        else stopService(service);
        return true;
    }

    private String settingsKey() {
        return Theme.index(this) + " " + Config.limit(this) + " "
                + Config.prefs(this).getBoolean("enabled", false);
    }

    private int dialogStyle() {
        return theme.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    private int px(float dp) { return (int) (dp * d); }

    private GradientDrawable shape(int fill, int stroke, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setStroke(px(1), stroke);
        g.setCornerRadius(px(radius));
        return g;
    }

    private TextView text(String s, float size, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setTypeface(Typeface.MONOSPACE);
        v.setPadding(0, px(4), 0, px(4));
        return v;
    }

    private LinearLayout card() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(px(18), px(14), px(18), px(14));
        v.setBackground(shape(theme.card, theme.line, 24));
        add(root, v);
        return v;
    }

    private void add(ViewGroup parent, View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = px(12);
        parent.addView(v, lp);
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout v = new LinearLayout(this);
        v.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    /** Springy press animation plus haptics. */
    private void clickable(View v, Runnable action) {
        v.setOnClickListener(x -> {
            x.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                x.animate().scaleX(.95f).scaleY(.95f).setStartDelay(0).setDuration(90).start();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                x.animate().scaleX(1).scaleY(1).setStartDelay(0).setDuration(180).start();
            }
            return false;
        });
    }

    private TextView pill(ViewGroup parent, String label, boolean filled, Runnable action) {
        TextView v = text(label, 16, filled ? 0xFFFFFFFF : theme.text);
        v.setGravity(Gravity.CENTER);
        v.setPadding(px(16), px(14), px(16), px(14));
        v.setBackground(shape(filled ? theme.accent : theme.card, filled ? theme.accent : theme.line, 40));
        clickable(v, action);
        add(parent, v);
        return v;
    }

    private void stepper(String title, String key, int initial, int step, int max) {
        LinearLayout c = card();
        c.addView(text(title, 12, theme.muted));
        LinearLayout r = row(c);
        final int[] value = {initial};
        DotText number = new DotText(this, String.valueOf(initial), 5, theme.text);
        round(r, "−", () -> change(key, value, -step, step, max, number));
        FrameLayout middle = new FrameLayout(this);
        middle.addView(number, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        r.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));
        round(r, "+", () -> change(key, value, step, step, max, number));
    }

    private void change(String key, int[] value, int delta, int min, int max, DotText number) {
        value[0] = Math.max(min, Math.min(max, value[0] + delta));
        Config.prefs(this).edit().putInt(key, value[0]).apply();
        number.setText(String.valueOf(value[0]));
    }

    /** Round button; holding it repeats the step. */
    private void round(LinearLayout parent, String label, Runnable action) {
        TextView v = text(label, 24, theme.text);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, 0, 0, 0);
        v.setBackground(shape(theme.bg, theme.line, 28));
        clickable(v, action);
        v.setOnLongClickListener(x -> {
            handler.post(new Runnable() {
                @Override public void run() {
                    if (!x.isPressed()) return;
                    action.run();
                    handler.postDelayed(this, 80);
                }
            });
            return true;
        });
        parent.addView(v, new LinearLayout.LayoutParams(px(56), px(56)));
    }

    private TextView timeButton(LinearLayout parent, String key) {
        TextView v = text("", 20, theme.text);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, px(12), 0, px(12));
        v.setBackground(shape(theme.bg, theme.line, 40));
        clickable(v, () -> pickTime(key, key.equals("from") ? Config.from(this) : Config.to(this)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(px(4), px(8), px(4), 0);
        parent.addView(v, lp);
        return v;
    }

    private void themeRow(LinearLayout parent, int index) {
        Theme t = Theme.ALL[index];
        boolean selected = index == Theme.index(this);
        TextView v = text((selected ? "● " : "○ ") + t.name, 16, t.text);
        v.setPadding(px(16), px(12), px(16), px(12));
        v.setBackground(shape(t.bg, selected ? theme.accent : t.line, 16));
        clickable(v, () -> switchTheme(index));
        add(parent, v);
    }

    @SuppressWarnings("deprecation")
    private boolean hasUsageAccess() {
        AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private void pickApps() {
        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        // Sorted by name; the package is in the key so equal names do not collide.
        Map<String, String[]> found = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo r : pm.queryIntentActivities(launcher, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            String name = r.loadLabel(pm).toString();
            found.put(name + "\n" + pkg, new String[]{name, pkg});
        }
        List<String[]> apps = new ArrayList<>(found.values());
        Set<String> selected = Config.apps(this);
        CharSequence[] names = new CharSequence[apps.size()];
        boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            names[i] = apps.get(i)[0];
            checked[i] = selected.contains(apps.get(i)[1]);
        }
        new AlertDialog.Builder(this, dialogStyle())
                .setTitle("Выбери приложения")
                .setMultiChoiceItems(names, checked, (d, i, on) -> {
                    if (on) selected.add(apps.get(i)[1]);
                    else selected.remove(apps.get(i)[1]);
                })
                .setPositiveButton("Готово", (d, w) -> {
                    Config.prefs(this).edit().putStringSet("apps", selected).apply();
                    Today.forgetBackfill(this);
                    updateButtons();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void pickTime(String key, int current) {
        new TimePickerDialog(this, dialogStyle(), (view, h, m) -> {
            Config.prefs(this).edit().putInt(key, h * 60 + m).apply();
            updateButtons();
        }, current / 60, current % 60, true).show();
    }

    private void updateButtons() {
        List<String> names = new ArrayList<>();
        PackageManager pm = getPackageManager();
        for (String pkg : Config.apps(this)) {
            try {
                names.add(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString());
            } catch (PackageManager.NameNotFoundException e) {
                names.add(pkg);
            }
        }
        appsValue.setText(names.isEmpty() ? "Выбрать приложения  →" : String.join(", ", names) + "  →");
        fromValue.setText("с " + time(Config.from(this)));
        toValue.setText("до " + time(Config.to(this)));
    }

    private static String time(int minutes) {
        return String.format("%02d:%02d", minutes / 60, minutes % 60);
    }
}
