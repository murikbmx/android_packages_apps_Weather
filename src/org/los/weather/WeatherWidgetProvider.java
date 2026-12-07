/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

public class WeatherWidgetProvider extends AppWidgetProvider {

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : m.getAppWidgetIds(new ComponentName(c, WeatherWidgetProvider.class))) {
            update(c, m, id);
        }
        for (int id : m.getAppWidgetIds(new ComponentName(c, WeatherWidgetSmall.class))) {
            updateCompact(c, m, id, false);
        }
        for (int id : m.getAppWidgetIds(new ComponentName(c, WeatherWidgetWide.class))) {
            updateCompact(c, m, id, true);
        }
    }

    static boolean hasWidgets(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (Class<?> k : new Class<?>[] {WeatherWidgetProvider.class, WeatherWidgetSmall.class,
                WeatherWidgetWide.class}) {
            if (m.getAppWidgetIds(new ComponentName(c, k)).length > 0) return true;
        }
        return false;
    }

    /** This provider's own layout */
    void render(Context c, AppWidgetManager m, int id) {
        update(c, m, id);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) render(c, m, id);
        WeatherRepository.schedule(c);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) {
        render(c, m, id);
    }

    @Override
    public void onEnabled(Context c) {
        WeatherRepository.schedule(c);
        WeatherRepository.updateAsync(c);
    }

    // no cancel in onDisabled: the lock screen and the notifications keep using the updates

    private static final int[] TEXTS = {R.id.city, R.id.temp, R.id.min, R.id.max,
            R.id.condition, R.id.wind, R.id.humidity, R.id.sunrise, R.id.sunset,
            R.id.attribution, R.id.empty};
    private static final int[] DETAIL_ICONS = {R.id.wind_icon, R.id.humidity_icon,
            R.id.sunrise_icon, R.id.sunset_icon};

    private static void size(RemoteViews v, int id, float sp, float scale) {
        v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp * scale);
    }

    /**
     * The background plate. With dynamic colors it is a dark tone of the wallpaper's palette,
     * resolved by the launcher, so it follows a new wallpaper without an update; else black.
     */
    private static void background(Context c, RemoteViews v, int opacity) {
        v.setViewVisibility(R.id.widget_bg, opacity > 0 ? View.VISIBLE : View.GONE);
        v.setInt(R.id.widget_bg, "setImageAlpha", Math.round(opacity * 2.55f));
        if (Prefs.dynamicColors(c)) {
            v.setColor(R.id.widget_bg, "setColorFilter", android.R.color.system_accent2_800);
        } else {
            v.setInt(R.id.widget_bg, "setColorFilter", 0xFF000000);
        }
    }

    private static PendingIntent openForecast(Context c) {
        Intent open = new Intent(c, ForecastActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** The 2x1 (icon, temperature, city) and 4x1 (also condition, min/max, feels-like) ones. */
    static void updateCompact(Context c, AppWidgetManager m, int id, boolean wide) {
        RemoteViews v = new RemoteViews(c.getPackageName(),
                wide ? R.layout.widget_wide : R.layout.widget_small);
        Colors col = Colors.widget(c);
        float scale = Prefs.fontScale(c) / 100f;
        v.setOnClickPendingIntent(R.id.widget_root, openForecast(c));
        int opacity = Prefs.bgOpacity(c);
        background(c, v, opacity);
        int[] texts = wide
                ? new int[] {R.id.temp, R.id.city, R.id.condition, R.id.minmax, R.id.empty}
                : new int[] {R.id.temp, R.id.city, R.id.empty};
        for (int t : texts) v.setTextColor(t, col.primary);
        if (wide) v.setTextColor(R.id.extra, col.accent);

        WeatherData w = WeatherRepository.load(c);
        boolean has = w != null;
        int[] content = wide ? new int[] {R.id.icon, R.id.temp, R.id.middle, R.id.right}
                : new int[] {R.id.icon, R.id.temp, R.id.city};
        for (int vid : content) v.setViewVisibility(vid, has ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.empty, has ? View.GONE : View.VISIBLE);
        if (!has) {
            String err = WeatherRepository.lastError(c);
            v.setTextViewText(R.id.empty, err != null ? err : c.getString(R.string.loading));
            m.updateAppWidget(id, v);
            return;
        }
        float iconDp = (wide ? 48 : 44) * scale;
        int iconPx = Math.round(iconDp * c.getResources().getDisplayMetrics().density);
        v.setImageViewBitmap(R.id.icon, Icons.render(c, w.symbol, iconPx, Prefs.iconShadow(c),
                Prefs.dayNight(c)));
        v.setViewLayoutWidth(R.id.icon, iconDp, TypedValue.COMPLEX_UNIT_DIP);
        v.setViewLayoutHeight(R.id.icon, iconDp, TypedValue.COMPLEX_UNIT_DIP);
        v.setTextViewText(R.id.temp, Format.tempWithUnit(c, w.temp));
        size(v, R.id.temp, wide ? 36 : 30, scale);
        boolean city = Prefs.showLocation(c) && !w.city.isEmpty();
        v.setTextViewText(R.id.city, w.city);
        size(v, R.id.city, wide ? 15 : 13, scale);
        if (!wide) {
            // without the city the 2x1 shows the condition instead
            v.setViewVisibility(R.id.city, View.VISIBLE);
            if (!city) v.setTextViewText(R.id.city, Icons.condition(c, w.symbol));
            m.updateAppWidget(id, v);
            return;
        }
        v.setViewVisibility(R.id.city, city ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.condition, Icons.condition(c, w.symbol));
        size(v, R.id.condition, 13, scale);
        boolean swap = Prefs.swapMinMax(c);
        v.setTextViewText(R.id.minmax, Format.temp(c, swap ? w.todayMax : w.todayMin) + "  "
                + Format.temp(c, swap ? w.todayMin : w.todayMax));
        v.setViewVisibility(R.id.minmax, Prefs.showMinMax(c) ? View.VISIBLE : View.GONE);
        size(v, R.id.minmax, 14, scale);
        // the rain soon, else the feels-like temperature
        String extra = Nowcast.text(c, w);
        if (extra == null && Prefs.feelsLike(c) && !Double.isNaN(w.feelsLike)) {
            extra = c.getString(R.string.feels_like, Format.temp(c, w.feelsLike));
        }
        v.setTextViewText(R.id.extra, extra == null ? "" : extra);
        v.setViewVisibility(R.id.extra, extra == null ? View.GONE : View.VISIBLE);
        size(v, R.id.extra, 12, scale);
        m.updateAppWidget(id, v);
    }

    static void update(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_weather);
        Colors col = Colors.widget(c);
        float scale = Prefs.fontScale(c) / 100f;

        v.setOnClickPendingIntent(R.id.widget_root, openForecast(c));

        int opacity = Prefs.bgOpacity(c);
        background(c, v, opacity);

        for (int t : TEXTS) v.setTextColor(t, col.primary);
        v.setTextColor(R.id.feels, col.accent);
        for (int i : DETAIL_ICONS) v.setInt(i, "setColorFilter", col.primary);

        WeatherData w = WeatherRepository.load(c);
        boolean has = w != null;
        v.setViewVisibility(R.id.empty, has ? View.GONE : View.VISIBLE);
        for (int vid : new int[] {R.id.left, R.id.right, R.id.minmax_row, R.id.details,
                R.id.attribution}) {
            v.setViewVisibility(vid, has ? View.VISIBLE : View.GONE);
        }
        if (!has) {
            String err = WeatherRepository.lastError(c);
            v.setTextViewText(R.id.empty, err != null ? err : c.getString(R.string.loading));
            m.updateAppWidget(id, v);
            return;
        }

        size(v, R.id.city, 16.5f, scale);
        size(v, R.id.temp, 50, scale);
        for (int t : new int[] {R.id.min, R.id.max, R.id.feels, R.id.condition}) {
            size(v, t, t == R.id.condition ? 14 : 13.5f, scale);
        }
        for (int t : new int[] {R.id.wind, R.id.humidity, R.id.sunrise, R.id.sunset}) {
            size(v, t, 10.5f, scale);
        }
        size(v, R.id.attribution, 7.5f, scale);

        v.setViewVisibility(R.id.city, Prefs.showLocation(c) ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.city, w.city);
        v.setTextViewText(R.id.temp, Format.tempWithUnit(c, w.temp));

        boolean minmax = Prefs.showMinMax(c);
        boolean swap = Prefs.swapMinMax(c);
        v.setViewVisibility(R.id.min, minmax ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.max, minmax ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.min, Format.temp(c, swap ? w.todayMax : w.todayMin));
        v.setTextViewText(R.id.max, Format.temp(c, swap ? w.todayMin : w.todayMax));
        boolean feels = Prefs.feelsLike(c) && !Double.isNaN(w.feelsLike);
        v.setViewVisibility(R.id.feels, feels ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.feels, c.getString(R.string.feels_like,
                Format.temp(c, w.feelsLike)));
        v.setViewLayoutMargin(R.id.feels, RemoteViews.MARGIN_START, minmax ? 12 : 0,
                TypedValue.COMPLEX_UNIT_DIP);

        v.setTextViewText(R.id.wind, Format.wind(c, w.windSpeed, w.windDir));
        v.setTextViewText(R.id.humidity, Format.percent(w.humidity));
        v.setTextViewText(R.id.sunrise, Format.time(c, w.sunrise));
        v.setTextViewText(R.id.sunset, Format.time(c, w.sunset));

        int iconPx = Math.round(60 * scale * c.getResources().getDisplayMetrics().density);
        v.setImageViewBitmap(R.id.icon, Icons.render(c, w.symbol, iconPx,
                Prefs.iconShadow(c), Prefs.dayNight(c)));
        v.setViewLayoutWidth(R.id.icon, 60 * scale, TypedValue.COMPLEX_UNIT_DIP);
        v.setViewLayoutHeight(R.id.icon, 60 * scale, TypedValue.COMPLEX_UNIT_DIP);
        v.setTextViewText(R.id.condition, Icons.condition(c, w.symbol));

        String attribution = WeatherRepository.attribution(c, w.provider);
        if (Prefs.showTime(c)) {
            attribution += " · " + Format.time(c, w.updated);
        }
        v.setTextViewText(R.id.attribution, attribution);

        m.updateAppWidget(id, v);
    }
}
