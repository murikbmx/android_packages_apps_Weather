/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The forecast popup shown over the wallpaper: the main location and the added cities (swipe
 * between them), warnings, rain soon, details, the hourly chart, the days (tap one for its
 * hours) and the moon phases.
 */
public class ForecastActivity extends Activity {
    private boolean mMoon;
    private Colors mColors;
    /** 0: the main location, then the added cities */
    private int mPage;
    /** the day whose hours are shown, -1: none */
    private int mOpenDay = -1;
    private final List<Integer> mOpenAlerts = new ArrayList<>();
    private GestureDetector mSwipe;
    private boolean mSwipeBlocked;

    // pull to refresh
    private ImageView mPull;
    private ObjectAnimator mPullSpin;
    private int mTouchSlop;
    private float mPullX, mPullY;
    private boolean mPullCandidate, mPulling, mPullArmed, mPullRefreshing;
    private final Runnable mPullTimeout = this::hidePull;

    private final BroadcastReceiver mUpdated = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            findViewById(R.id.f_refresh).animate().cancel();
            findViewById(R.id.f_refresh).setRotation(0);
            if (mPullRefreshing) hidePull();
            bind();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forecast);
        mColors = Colors.card(this);
        Insets.apply(this, false);

        GradientDrawable inner = new GradientDrawable();
        inner.setColor(0x1FFFFFFF);
        inner.setCornerRadius(dp(26));
        findViewById(R.id.f_days).setBackground(inner);

        findViewById(R.id.f_done).setOnClickListener(v -> finish());
        findViewById(R.id.f_switch).setOnClickListener(v -> {
            mMoon = !mMoon;
            bind();
        });
        findViewById(R.id.f_settings).setOnClickListener(v -> openSettings());
        findViewById(R.id.f_refresh).setOnClickListener(v -> refresh());

        mTouchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        mPull = findViewById(R.id.f_pull);
        GradientDrawable pullBg = new GradientDrawable();
        pullBg.setShape(GradientDrawable.OVAL);
        pullBg.setColor(0xFFFFFFFF);
        mPull.setBackground(pullBg);
        mPull.setImageTintList(ColorStateList.valueOf(0xFF2766AD));
        mPull.setTranslationY(-dp(40));

        mSwipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || mSwipeBlocked) return false;
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dx) < dp(60) || Math.abs(vx) < Math.abs(vy) * 1.5f) return false;
                return showPage(mPage + (dx < 0 ? 1 : -1));
            }
        });

        registerReceiver(mUpdated, new IntentFilter(WeatherRepository.ACTION_UPDATED),
                Context.RECEIVER_NOT_EXPORTED);

        List<String> perms = new ArrayList<>();
        if (!Prefs.manualLocation(this) && !Locator.hasPermission(this)) {
            perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
            perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Notifier.wanted(this) && !Notifier.allowed(this)) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        WeatherRepository.schedule(this);
        if (!perms.isEmpty()) {
            requestPermissions(perms.toArray(new String[0]), 1);
        } else if (WeatherRepository.load(this) == null) {
            refresh();
        }
        bind();
        playScene(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        playScene(intent);
    }

    /**
     * The weather scene when the forecast opens. The "scene" extra (clear, partly, cloudy, rain,
     * thunder, snow, sleet, fog) with "night" and "intensity" plays one on demand.
     */
    /** The background of a scene played on demand, until the activity is recreated. */
    private int[] mSceneGradient;

    private void playScene(Intent intent) {
        WeatherAnimView v = findViewById(R.id.f_anim);
        String demo = intent != null ? intent.getStringExtra("scene") : null;
        if (demo != null) {
            int kind = java.util.Arrays.asList(WeatherAnimView.NAMES).indexOf(demo);
            if (kind >= 0) {
                boolean night = intent.getBooleanExtra("night", false);
                String[] symbols = {"clearsky", "partlycloudy", "cloudy", "rain",
                        "rainandthunder", "snow", "sleet", "fog"};
                mSceneGradient = Colors.weatherGradient(symbols[kind], night);
                bindCard(current());
                v.play(kind, night, intent.getFloatExtra("intensity", 1f));
            }
            return;
        }
        WeatherData w = current();
        if (w == null || !Prefs.weatherAnimation(this)) {
            v.fadeOut();
            return;
        }
        v.play(w.symbol, isNight(w));
    }

    private static boolean isNight(WeatherData w) {
        long now = System.currentTimeMillis();
        return Icons.night(w.symbol)
                || (w.sunrise != 0 && w.sunset != 0 && (now < w.sunrise || now > w.sunset));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (WeatherRepository.load(this) == null || Locator.hasPermission(this)) refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        WeatherRepository.updateIfStale(this);
        bind();
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(mUpdated);
        super.onDestroy();
    }

    /** Swipes between the cities, except over the scrolling hours. */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mSwipeBlocked = overHorizontalScroll(findViewById(R.id.card),
                    (int) ev.getRawX(), (int) ev.getRawY());
        }
        if (handlePull(ev)) return true;
        if (pageCount() > 1 && mSwipe.onTouchEvent(ev)) {
            MotionEvent cancel = MotionEvent.obtain(ev);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    /** Where the pull indicator rests while refreshing: below the status bar. */
    private float pullRest() {
        WindowInsets in = mPull.getRootWindowInsets();
        int top = in != null ? in.getInsets(WindowInsets.Type.statusBars()).top : 0;
        return top + dp(16);
    }

    /** Pull down at the top of the forecast to refresh it. */
    private boolean handlePull(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mPullCandidate = !mPullRefreshing
                        && !((ScrollView) findViewById(R.id.f_scroll)).canScrollVertically(-1);
                mPulling = false;
                mPullArmed = false;
                mPullX = ev.getRawX();
                mPullY = ev.getRawY();
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!mPullCandidate) return false;
                if (!mPulling) {
                    float dx = ev.getRawX() - mPullX, dy = ev.getRawY() - mPullY;
                    if (dy > mTouchSlop && dy > Math.abs(dx) * 1.5f) {
                        mPulling = true;
                        mPullY = ev.getRawY();
                        mPull.animate().cancel();
                        MotionEvent cancel = MotionEvent.obtain(ev);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                    } else if (Math.abs(dx) > mTouchSlop || dy < -mTouchSlop) {
                        mPullCandidate = false;
                    }
                    return mPulling;
                }
                setPull(Math.max(0f, ev.getRawY() - mPullY) * 0.5f);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!mPulling) return false;
                mPulling = false;
                mPullCandidate = false;
                if (mPullArmed && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                    startPullRefresh();
                } else {
                    hidePull();
                }
                return true;
            default:
                return mPulling;
        }
    }

    /** Follows the finger: d is how far the indicator came down, in px. */
    private void setPull(float d) {
        float size = mPull.getHeight();
        float target = pullRest() + size;
        float max = target + dp(40);
        // eases into the max, never stops dead
        float p = d < target ? d
                : target + (max - target) * (1f - (float) Math.exp(-(d - target) / dp(60)));
        mPull.setTranslationY(p - size);
        float f = Math.min(1f, p / target);
        mPull.setAlpha(f);
        mPull.setScaleX(0.6f + 0.4f * f);
        mPull.setScaleY(0.6f + 0.4f * f);
        mPull.setRotation(p * 1.2f);
        boolean armed = p >= target;
        if (armed != mPullArmed) {
            mPullArmed = armed;
            if (armed) mPull.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        }
    }

    private void startPullRefresh() {
        mPullRefreshing = true;
        mPull.animate().translationY(pullRest()).alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(180).start();
        mPullSpin = ObjectAnimator.ofFloat(mPull, View.ROTATION,
                mPull.getRotation(), mPull.getRotation() + 360f * 30);
        mPullSpin.setDuration(1000L * 30);
        mPullSpin.setInterpolator(new LinearInterpolator());
        mPullSpin.start();
        mPull.removeCallbacks(mPullTimeout);
        mPull.postDelayed(mPullTimeout, 20000);
        WeatherRepository.updateAsync(this);
    }

    private void hidePull() {
        mPullRefreshing = false;
        mPullArmed = false;
        mPull.removeCallbacks(mPullTimeout);
        if (mPullSpin != null) mPullSpin.cancel();
        mPull.animate().translationY(-mPull.getHeight()).alpha(0f).scaleX(0.6f).scaleY(0.6f)
                .setDuration(250).start();
    }

    private static boolean overHorizontalScroll(View v, int x, int y) {
        if (v.getVisibility() != View.VISIBLE) return false;
        Rect r = new Rect();
        if (!v.getGlobalVisibleRect(r) || !r.contains(x, y)) return false;
        if (v instanceof HorizontalScrollView) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (overHorizontalScroll(g.getChildAt(i), x, y)) return true;
            }
        }
        return false;
    }

    private int pageCount() {
        return 1 + Places.list(this).size();
    }

    private boolean showPage(int page) {
        if (page < 0 || page >= pageCount() || page == mPage) return false;
        View card = findViewById(R.id.card);
        float dir = page > mPage ? -1 : 1;
        mPage = page;
        mOpenDay = -1;
        mOpenAlerts.clear();
        mSceneGradient = null;
        card.animate().translationX(dir * dp(40)).alpha(0).setDuration(120).withEndAction(() -> {
            bind();
            playScene(null);
            findViewById(R.id.f_scroll).scrollTo(0, 0);
            card.setTranslationX(-dir * dp(40));
            card.animate().translationX(0).alpha(1).setDuration(160).start();
        }).start();
        return true;
    }

    /** Over the lock screen the settings need the device to be unlocked first. */
    private void openSettings() {
        android.app.KeyguardManager km = getSystemService(android.app.KeyguardManager.class);
        if (km != null && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new android.app.KeyguardManager.KeyguardDismissCallback() {
                @Override
                public void onDismissSucceeded() {
                    startActivity(new Intent(ForecastActivity.this, SettingsActivity.class));
                }
            });
        } else {
            startActivity(new Intent(this, SettingsActivity.class));
        }
    }

    private void refresh() {
        View r = findViewById(R.id.f_refresh);
        r.animate().rotationBy(360 * 20).setDuration(1000 * 20)
                .setInterpolator(new LinearInterpolator()).start();
        WeatherRepository.updateAsync(this);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    private TextView text(String s, float sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(mColors.primary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(android.graphics.Typeface.create(
                bold ? "sans-serif-medium" : "sans-serif", android.graphics.Typeface.NORMAL));
        t.setMaxLines(1);
        return t;
    }

    /** A row of icon + value pairs that wraps to a new row when full. */
    private final class DetailRows {
        private final LinearLayout mParent;
        private LinearLayout mRow;
        private int mUsed;
        private final int mWidth;

        DetailRows(LinearLayout parent) {
            mParent = parent;
            int screen = getResources().getDisplayMetrics().widthPixels;
            mWidth = screen - dp(48);
        }

        void add(int icon, String value) {
            if (value == null) return;
            TextView t = text(value, 15, true);
            t.measure(0, 0);
            int w = dp(16 + 5) + t.getMeasuredWidth() + (mRow == null ? 0 : dp(14));
            if (mRow == null || mUsed + w > mWidth) {
                mRow = new LinearLayout(ForecastActivity.this);
                mRow.setOrientation(LinearLayout.HORIZONTAL);
                mRow.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = mParent.getChildCount() == 0 ? 0 : dp(8);
                mParent.addView(mRow, lp);
                mUsed = 0;
                w -= 0;
            }
            ImageView iv = new ImageView(ForecastActivity.this);
            iv.setImageResource(icon);
            iv.setColorFilter(mColors.primary);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(16), dp(16));
            lp.setMarginStart(mUsed == 0 ? 0 : dp(14));
            mRow.addView(iv, lp);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.setMarginStart(dp(5));
            mRow.addView(t, tp);
            mUsed += w;
        }
    }

    private WeatherData current() {
        if (mPage == 0) return WeatherRepository.load(this);
        List<Places.City> cities = Places.list(this);
        if (mPage - 1 >= cities.size()) {
            mPage = 0;
            return WeatherRepository.load(this);
        }
        Places.City c = cities.get(mPage - 1);
        WeatherData w = WeatherRepository.loadCity(this, c.key());
        if (w != null) w.city = c.name;
        return w;
    }

    /** The whole window, behind the status and navigation bars too. */
    private void bindCard(WeatherData w) {
        GradientDrawable bg;
        if (mSceneGradient != null) {
            bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, mSceneGradient);
        } else if (w != null && Prefs.weatherBackground(this)) {
            boolean night = isNight(w);
            int[] g = mMoon ? new int[] {0xFF0F1833, 0xFF273661}
                    : Colors.weatherGradient(w.symbol, night);
            bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, g);
        } else {
            bg = new GradientDrawable();
            bg.setColor(Colors.card(this).card);
        }
        getWindow().setBackgroundDrawable(bg);
    }

    private void bindDots() {
        LinearLayout dots = findViewById(R.id.f_dots);
        dots.removeAllViews();
        int n = pageCount();
        dots.setVisibility(n > 1 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < n; i++) {
            View d = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(i == mPage ? 0xFFFFFFFF : 0x66FFFFFF);
            d.setBackground(g);
            int page = i;
            d.setOnClickListener(v -> showPage(page));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(7), dp(7));
            lp.setMargins(dp(4), dp(6), dp(4), dp(6));
            dots.addView(d, lp);
        }
    }

    private void bindAlerts(WeatherData w) {
        LinearLayout box = findViewById(R.id.f_alerts);
        box.removeAllViews();
        long now = System.currentTimeMillis();
        for (int i = 0; w != null && i < w.alerts.size(); i++) {
            WeatherData.Alert a = w.alerts.get(i);
            if (a.end != 0 && a.end < now) continue;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(dp(14), dp(10), dp(14), dp(10));
            GradientDrawable g = new GradientDrawable();
            g.setColor((Notifier.severityColor(a.severity) & 0x00FFFFFF) | 0xCC000000);
            g.setCornerRadius(dp(18));
            item.setBackground(g);
            LinearLayout head = new LinearLayout(this);
            head.setGravity(Gravity.CENTER_VERTICAL);
            ImageView iv = new ImageView(this);
            iv.setImageResource(R.drawable.ic_stat_alert);
            iv.setColorFilter(0xFFFFFFFF);
            head.addView(iv, new LinearLayout.LayoutParams(dp(18), dp(18)));
            TextView title = text(a.title, 15, true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            tp.setMarginStart(dp(8));
            head.addView(title, tp);
            TextView when = text(Format.timeRange(this, a.start == 0 ? now : a.start,
                    a.end == 0 ? now : a.end), 12, true);
            if (a.end != 0) head.addView(when);
            item.addView(head);
            boolean open = mOpenAlerts.contains(i);
            if (open && !a.text.isEmpty()) {
                TextView body = text(a.text, 13, false);
                body.setMaxLines(Integer.MAX_VALUE);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bp.topMargin = dp(6);
                item.addView(body, bp);
                TextView src = text(getString(a.official ? R.string.alert_official
                        : R.string.alert_forecast), 11, false);
                src.setAlpha(0.8f);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                sp.topMargin = dp(4);
                item.addView(src, sp);
            }
            int index = i;
            item.setOnClickListener(v -> {
                if (!mOpenAlerts.remove(Integer.valueOf(index))) mOpenAlerts.add(index);
                bindAlerts(w);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            box.addView(item, lp);
        }
        box.setVisibility(box.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private void bind() {
        WeatherData w = current();
        bindCard(w);
        bindDots();
        TextView empty = findViewById(R.id.f_empty);
        int[] content = {R.id.f_temp, R.id.f_right, R.id.f_minmax, R.id.f_details,
                R.id.f_hours_scroll, R.id.f_days, R.id.f_attribution, R.id.f_switch};
        if (w == null) {
            for (int id : content) findViewById(id).setVisibility(View.GONE);
            findViewById(R.id.f_nowcast).setVisibility(View.GONE);
            findViewById(R.id.f_alerts).setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
            String err = mPage == 0 ? WeatherRepository.lastError(this) : null;
            empty.setText(err != null ? err : getString(R.string.loading));
            ((TextView) findViewById(R.id.f_city)).setText(mPage == 0 ? getString(R.string.app_name)
                    : Places.list(this).get(mPage - 1).name);
            ((TextView) findViewById(R.id.f_updated)).setText("");
            return;
        }
        empty.setVisibility(View.GONE);
        for (int id : content) findViewById(id).setVisibility(View.VISIBLE);

        boolean shadow = Prefs.iconShadow(this);
        boolean moonOn = Prefs.showMoon(this);
        if (!moonOn) mMoon = false;
        findViewById(R.id.f_switch).setVisibility(moonOn ? View.VISIBLE : View.GONE);
        ((Button) findViewById(R.id.f_switch)).setText(mMoon ? R.string.forecast
                : R.string.moon_phases);

        ((TextView) findViewById(R.id.f_city)).setText(w.city);
        ((TextView) findViewById(R.id.f_updated)).setText(Format.dayTime(this, w.updated));
        String attribution = WeatherRepository.attribution(this,
                w.fallback ? OpenMeteoProvider.ID : w.provider);
        if (w.fallback) attribution = getString(R.string.fallback_used) + " · " + attribution;
        ((TextView) findViewById(R.id.f_attribution)).setText(attribution);

        TextView temp = findViewById(R.id.f_temp);
        TextView cond = findViewById(R.id.f_condition);
        TextView minmax = findViewById(R.id.f_minmax);
        ImageView icon = findViewById(R.id.f_icon);
        LinearLayout details = findViewById(R.id.f_details);
        LinearLayout days = findViewById(R.id.f_days);
        TextView nowcast = findViewById(R.id.f_nowcast);
        details.removeAllViews();
        days.removeAllViews();
        int iconPx = dp(64);
        long now = System.currentTimeMillis();
        DetailRows rows = new DetailRows(details);

        if (mMoon) {
            findViewById(R.id.f_alerts).setVisibility(View.GONE);
            nowcast.setVisibility(View.GONE);
            double phase = Astro.phase(now);
            temp.setText(Format.percent(Astro.illumination(now) * 100));
            icon.setImageBitmap(Icons.moon(iconPx, phase, shadow));
            cond.setText(getResources().getStringArray(R.array.moon_phases)[Astro.phaseIndex(phase)]);
            minmax.setVisibility(View.GONE);
            rows.add(R.drawable.ic_distance, Format.km(this, Astro.distanceKm(now)));
            rows.add(R.drawable.ic_angle, Format.degrees(Astro.angularDiameter(now)));
            rows.add(R.drawable.ic_sunrise, Format.time(this, w.moonrise));
            rows.add(R.drawable.ic_sunset, Format.time(this, w.moonset));
            findViewById(R.id.f_hours_scroll).setVisibility(View.GONE);
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 12);
            cal.set(Calendar.MINUTE, 0);
            for (int i = 1; i <= 7; i++) {
                cal.add(Calendar.DAY_OF_YEAR, 1);
                long t = cal.getTimeInMillis();
                addDay(days, Format.weekday(t), null, Format.percent(Astro.illumination(t) * 100),
                        Icons.moon(dp(36), Astro.phase(t), shadow), null);
            }
            return;
        }

        bindAlerts(w);
        temp.setText(Format.tempWithUnit(this, w.temp));
        icon.setImageBitmap(Icons.render(this, w.symbol, iconPx, shadow, Prefs.dayNight(this)));
        cond.setText(Icons.condition(this, w.symbol));
        StringBuilder mm = new StringBuilder();
        if (Prefs.showMinMax(this)) {
            boolean swap = Prefs.swapMinMax(this);
            mm.append(Format.temp(this, swap ? w.todayMax : w.todayMin)).append("  ")
                    .append(Format.temp(this, swap ? w.todayMin : w.todayMax));
        }
        if (Prefs.feelsLike(this) && !Double.isNaN(w.feelsLike)) {
            if (mm.length() > 0) mm.append("   ");
            mm.append(getString(R.string.feels_like, Format.temp(this, w.feelsLike)));
        }
        minmax.setText(mm);
        minmax.setVisibility(mm.length() > 0 ? View.VISIBLE : View.GONE);

        rows.add(R.drawable.ic_wind, Format.wind(this, w.windSpeed, w.windDir));
        if (!Double.isNaN(w.gust) && w.gust > w.windSpeed + 1) {
            rows.add(R.drawable.ic_gust, getString(R.string.gusts_short, Format.speed(this, w.gust)));
        }
        rows.add(R.drawable.ic_humidity, Format.percent(w.humidity));
        if (!Double.isNaN(w.precipNext)) {
            String p = Format.precip(this, w.precipNext);
            if (!Double.isNaN(w.todayPrecipProb)) p += " · " + Format.percent(w.todayPrecipProb);
            rows.add(R.drawable.ic_umbrella, p);
        }
        rows.add(R.drawable.ic_sunrise, Format.time(this, w.sunrise));
        rows.add(R.drawable.ic_sunset, Format.time(this, w.sunset));
        if (!Double.isNaN(w.pressure)) rows.add(R.drawable.ic_pressure, Format.pressure(this, w.pressure));
        if (!Double.isNaN(w.visibility)) {
            rows.add(R.drawable.ic_visibility, Format.visibility(this, w.visibility));
        }
        if (!Double.isNaN(w.dewPoint)) {
            rows.add(R.drawable.ic_dew, getString(R.string.dew_point_short, Format.temp(this, w.dewPoint)));
        }
        double uv = Double.isNaN(w.uv) ? w.uvMax : w.uv;
        if (!Double.isNaN(uv)) {
            String s = getString(R.string.uv_short, Math.round(uv), Format.uvLevel(this, uv));
            if (!Double.isNaN(w.uvMax) && Math.round(w.uvMax) > Math.round(uv)) {
                s += " · " + getString(R.string.uv_max, Math.round(w.uvMax));
            }
            rows.add(R.drawable.ic_uv, s);
        }
        if (!Double.isNaN(w.aqi)) {
            rows.add(R.drawable.ic_air, getString(R.string.aqi_short, Math.round(w.aqi),
                    Format.aqiLevel(this, w.aqi)));
        }

        String nc = Nowcast.text(this, w);
        nowcast.setText(nc);
        nowcast.setVisibility(nc == null ? View.GONE : View.VISIBLE);

        LinearLayout hours = findViewById(R.id.f_hours);
        List<WeatherData.Hour> next = w.next24();
        buildHours(hours, next, shadow);
        findViewById(R.id.f_hours_scroll).setVisibility(next.isEmpty() ? View.GONE : View.VISIBLE);

        for (int i = 0; i < w.days.size(); i++) {
            WeatherData.Day d = w.days.get(i);
            String sub = null;
            if (!Double.isNaN(d.precipProb) && d.precipProb >= 10) {
                sub = Format.percent(d.precipProb);
                if (!Double.isNaN(d.precip) && d.precip >= 0.1) {
                    sub += " · " + Format.precip(this, d.precip);
                }
            }
            int index = i;
            View row = addDay(days, Format.weekday(d.date), sub, Format.temp(this, d.min) + "  "
                    + Format.temp(this, d.max), Icons.render(this, d.symbol, dp(36), shadow, false),
                    v -> {
                        mOpenDay = mOpenDay == index ? -1 : index;
                        bind();
                    });
            List<WeatherData.Hour> dayHours = w.hoursOf(d.date);
            if (dayHours.isEmpty()) {
                row.setClickable(false);
                continue;
            }
            if (mOpenDay == i) {
                HorizontalScrollView sv = new HorizontalScrollView(this);
                sv.setHorizontalScrollBarEnabled(false);
                sv.setClipToPadding(false);
                sv.setPadding(dp(2), 0, dp(2), dp(6));
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                buildHours(col, dayHours, shadow);
                sv.addView(col);
                days.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
    }

    /** The chart and, under it, a column per entry: icon, precipitation, time. */
    private void buildHours(LinearLayout container, List<WeatherData.Hour> list, boolean shadow) {
        container.removeAllViews();
        int colW = dp(56);
        HourlyChart chart = new HourlyChart(this, colW, mColors.primary, 0xFF8EC5FF);
        chart.setHours(list);
        container.addView(chart);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (WeatherData.Hour h : list) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(Icons.render(this, h.symbol, dp(40), shadow, Prefs.dayNight(this)));
            col.addView(iv, new LinearLayout.LayoutParams(dp(40), dp(40)));
            TextView p = text(h.precip > 0.05 ? Format.precip(this, h.precip) : "–", 12, true);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pp.topMargin = dp(6);
            col.addView(p, pp);
            TextView t = text(Format.hour(this, h.time), 15, true);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.topMargin = dp(4);
            col.addView(t, tp);
            row.addView(col, new LinearLayout.LayoutParams(colW,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        container.addView(row);
    }

    private View addDay(LinearLayout days, String name, String sub, String value,
            android.graphics.Bitmap bmp, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(20), 0, dp(16), 0);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(text(name, 16, true));
        if (sub != null) {
            TextView s = text(sub, 12, true);
            s.setTextColor(0xFF8EC5FF);
            left.addView(s);
        }
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView v = text(value, 16, true);
        row.addView(v);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bmp);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(36), dp(36));
        ip.setMarginStart(dp(24));
        row.addView(iv, ip);
        if (click != null) {
            row.setOnClickListener(click);
            TypedValue tv = new TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            row.setBackgroundResource(tv.resourceId);
        }
        days.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(sub != null ? 52 : 44)));
        return row;
    }
}
