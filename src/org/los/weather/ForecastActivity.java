/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;

/** The forecast popup shown over the wallpaper; also shows the moon phases. */
public class ForecastActivity extends Activity {
    private boolean mMoon;
    private Colors mColors;

    private final BroadcastReceiver mUpdated = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            findViewById(R.id.f_refresh).animate().cancel();
            findViewById(R.id.f_refresh).setRotation(0);
            bind();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forecast);
        mColors = Colors.card(this);
        Insets.apply(this, false);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(mColors.card);
        bg.setCornerRadius(dp(32));
        findViewById(R.id.card).setBackground(bg);
        GradientDrawable inner = new GradientDrawable();
        inner.setColor(mColors.cardInner);
        inner.setCornerRadius(dp(26));
        findViewById(R.id.f_days).setBackground(inner);

        findViewById(R.id.outside).setOnClickListener(v -> finish());
        findViewById(R.id.f_done).setOnClickListener(v -> finish());
        findViewById(R.id.f_switch).setOnClickListener(v -> {
            mMoon = !mMoon;
            bind();
        });
        findViewById(R.id.f_settings).setOnClickListener(v -> openSettings());
        findViewById(R.id.f_refresh).setOnClickListener(v -> refresh());

        registerReceiver(mUpdated, new IntentFilter(WeatherRepository.ACTION_UPDATED),
                Context.RECEIVER_NOT_EXPORTED);

        if (!Prefs.manualLocation(this) && !Locator.hasPermission(this)) {
            requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
        } else {
            WeatherRepository.schedule(this);
            WeatherData w = WeatherRepository.load(this);
            if (w == null) refresh();
        }
        bind();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bind();
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(mUpdated);
        super.onDestroy();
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

    private void detail(LinearLayout row, int icon, String value, boolean first) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(mColors.primary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(16), dp(16));
        lp.setMarginStart(first ? 0 : dp(14));
        row.addView(iv, lp);
        TextView t = text(value, 15, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.setMarginStart(dp(5));
        row.addView(t, tp);
    }

    private void bind() {
        WeatherData w = WeatherRepository.load(this);
        TextView empty = findViewById(R.id.f_empty);
        int[] content = {R.id.f_temp, R.id.f_right, R.id.f_minmax, R.id.f_details,
                R.id.f_hours_scroll, R.id.f_days, R.id.f_attribution, R.id.f_switch};
        if (w == null) {
            for (int id : content) findViewById(id).setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
            String err = WeatherRepository.lastError(this);
            empty.setText(err != null ? err : getString(R.string.loading));
            ((TextView) findViewById(R.id.f_city)).setText(R.string.app_name);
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
        ((TextView) findViewById(R.id.f_attribution)).setText(
                WeatherRepository.attribution(this, w.provider));

        TextView temp = findViewById(R.id.f_temp);
        TextView cond = findViewById(R.id.f_condition);
        TextView minmax = findViewById(R.id.f_minmax);
        ImageView icon = findViewById(R.id.f_icon);
        LinearLayout details = findViewById(R.id.f_details);
        LinearLayout days = findViewById(R.id.f_days);
        details.removeAllViews();
        days.removeAllViews();
        int iconPx = dp(64);
        long now = System.currentTimeMillis();

        if (mMoon) {
            double phase = Astro.phase(now);
            temp.setText(Format.percent(Astro.illumination(now) * 100));
            icon.setImageBitmap(Icons.moon(iconPx, phase, shadow));
            cond.setText(getResources().getStringArray(R.array.moon_phases)[Astro.phaseIndex(phase)]);
            minmax.setVisibility(View.GONE);
            detail(details, R.drawable.ic_distance, Format.km(this, Astro.distanceKm(now)), true);
            detail(details, R.drawable.ic_angle, Format.degrees(Astro.angularDiameter(now)), false);
            detail(details, R.drawable.ic_sunrise, Format.time(this, w.moonrise), false);
            detail(details, R.drawable.ic_sunset, Format.time(this, w.moonset), false);
            findViewById(R.id.f_hours_scroll).setVisibility(View.GONE);
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 12);
            cal.set(Calendar.MINUTE, 0);
            for (int i = 1; i <= 7; i++) {
                cal.add(Calendar.DAY_OF_YEAR, 1);
                long t = cal.getTimeInMillis();
                addDay(days, Format.weekday(t), Format.percent(Astro.illumination(t) * 100),
                        Icons.moon(dp(36), Astro.phase(t), shadow));
            }
            return;
        }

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

        detail(details, R.drawable.ic_wind, Format.wind(this, w.windSpeed, w.windDir), true);
        detail(details, R.drawable.ic_humidity, Format.percent(w.humidity), false);
        detail(details, R.drawable.ic_sunrise, Format.time(this, w.sunrise), false);
        detail(details, R.drawable.ic_sunset, Format.time(this, w.sunset), false);
        if (!Double.isNaN(w.precipNext)) {
            detail(details, R.drawable.ic_umbrella, Format.precip(this, w.precipNext), false);
        }

        LinearLayout hours = findViewById(R.id.f_hours);
        hours.removeAllViews();
        for (WeatherData.Hour h : w.hours) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.addView(text(Format.temp(this, h.temp), 18, true));
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(Icons.render(this, h.symbol, dp(40), shadow, Prefs.dayNight(this)));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(40), dp(40));
            ip.topMargin = dp(8);
            col.addView(iv, ip);
            TextView p = text(h.precip > 0 ? Format.precip(this, h.precip) : "–", 12, true);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pp.topMargin = dp(8);
            col.addView(p, pp);
            TextView t = text(Format.hour(this, h.time), 15, true);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.topMargin = dp(6);
            col.addView(t, tp);
            hours.addView(col, new LinearLayout.LayoutParams(dp(56),
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        ((View) findViewById(R.id.f_hours_scroll)).setVisibility(
                w.hours.isEmpty() ? View.GONE : View.VISIBLE);

        for (WeatherData.Day d : w.days) {
            addDay(days, Format.weekday(d.date), Format.temp(this, d.min) + "  "
                    + Format.temp(this, d.max), Icons.render(this, d.symbol, dp(36), shadow, false));
        }
    }

    private void addDay(LinearLayout days, String name, String value, android.graphics.Bitmap bmp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(20), 0, dp(16), 0);
        TextView n = text(name, 16, true);
        row.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView v = text(value, 16, true);
        row.addView(v);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bmp);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(36), dp(36));
        ip.setMarginStart(dp(24));
        row.addView(iv, ip);
        days.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)));
    }
}
