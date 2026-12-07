/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;

import java.util.HashSet;
import java.util.Set;

/** Warnings, rain soon, and the temperature in the status bar. */
final class Notifier {
    private static final String CH_ALERTS = "alerts";
    private static final String CH_RAIN = "rain";
    private static final String CH_CURRENT = "current";
    private static final int ID_RAIN = 2;
    private static final int ID_CURRENT = 3;
    private static final int ID_ALERT_BASE = 100;
    private static final String NOTIFIED = "notified_alerts";
    private static final String RAIN_NOTIFIED = "rain_notified_until";

    private Notifier() {}

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean wanted(Context c) {
        return Prefs.notifyAlerts(c) || Prefs.notifyRain(c) || Prefs.ongoing(c);
    }

    private static NotificationManager nm(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel alerts = new NotificationChannel(CH_ALERTS,
                c.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH);
        NotificationChannel rain = new NotificationChannel(CH_RAIN,
                c.getString(R.string.channel_rain), NotificationManager.IMPORTANCE_DEFAULT);
        NotificationChannel current = new NotificationChannel(CH_CURRENT,
                c.getString(R.string.channel_current), NotificationManager.IMPORTANCE_LOW);
        current.setShowBadge(false);
        nm.createNotificationChannel(alerts);
        nm.createNotificationChannel(rain);
        nm.createNotificationChannel(current);
        return nm;
    }

    private static PendingIntent open(Context c, int request) {
        Intent i = new Intent(c, ForecastActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return PendingIntent.getActivity(c, request, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** After every update of the main location. */
    static void update(Context c, WeatherData w) {
        if (w == null) return;
        if (!allowed(c)) return;
        NotificationManager nm = nm(c);
        alerts(c, nm, w);
        rain(c, nm, w);
        current(c, nm, w);
    }

    /** Each warning once; gone when it is over. */
    private static void alerts(Context c, NotificationManager nm, WeatherData w) {
        SharedPreferences p = Prefs.get(c);
        Set<String> done = new HashSet<>(p.getStringSet(NOTIFIED, new HashSet<>()));
        Set<String> live = new HashSet<>();
        long now = System.currentTimeMillis();
        for (WeatherData.Alert a : w.alerts) {
            if (a.end != 0 && a.end < now) continue;
            live.add(a.id);
            if (done.contains(a.id) || !Prefs.notifyAlerts(c)) continue;
            Notification n = new Notification.Builder(c, CH_ALERTS)
                    .setSmallIcon(R.drawable.ic_stat_alert)
                    .setContentTitle(a.title + (w.city.isEmpty() ? "" : " · " + w.city))
                    .setContentText(firstLine(a.text))
                    .setStyle(new Notification.BigTextStyle().bigText(a.text))
                    .setColor(severityColor(a.severity))
                    .setContentIntent(open(c, 1))
                    .setAutoCancel(true)
                    .setCategory(Notification.CATEGORY_RECOMMENDATION)
                    .setTimeoutAfter(a.end > now ? a.end - now : 12 * 3600000L)
                    .build();
            nm.notify(a.id, ID_ALERT_BASE, n);
            done.add(a.id);
        }
        // forget the ones that are over, so the list doesn't grow
        done.retainAll(live);
        p.edit().putStringSet(NOTIFIED, done).apply();
    }

    private static String firstLine(String s) {
        int i = s.indexOf('\n');
        return i < 0 ? s : s.substring(0, i);
    }

    static int severityColor(String severity) {
        switch (severity) {
            case "extreme": return 0xFFC62828;
            case "severe": return 0xFFE65100;
            case "minor": return 0xFFF9A825;
            default: return 0xFFEF8F00;
        }
    }

    /** Once per shower: when it starts within 30 minutes. */
    private static void rain(Context c, NotificationManager nm, WeatherData w) {
        if (!Prefs.notifyRain(c)) {
            nm.cancel(ID_RAIN);
            return;
        }
        Nowcast.State s = Nowcast.state(w);
        long now = System.currentTimeMillis();
        SharedPreferences p = Prefs.get(c);
        if (s == null || s.wet || s.minutes > 30) return;
        if (p.getLong(RAIN_NOTIFIED, 0) > now) return;
        String text = Nowcast.text(c, w);
        Notification n = new Notification.Builder(c, CH_RAIN)
                .setSmallIcon(R.drawable.ic_umbrella)
                .setContentTitle(text)
                .setContentText(w.city)
                .setContentIntent(open(c, 2))
                .setAutoCancel(true)
                .setTimeoutAfter((s.minutes + 30) * 60000L)
                .build();
        nm.notify(ID_RAIN, n);
        // not again for this shower
        p.edit().putLong(RAIN_NOTIFIED, now + (s.minutes + 90) * 60000L).apply();
    }

    /** The temperature as the status bar icon, the forecast for today in the shade. */
    private static void current(Context c, NotificationManager nm, WeatherData w) {
        if (!Prefs.ongoing(c)) {
            nm.cancel(ID_CURRENT);
            return;
        }
        int px = Math.round(24 * c.getResources().getDisplayMetrics().density);
        String text = Icons.condition(c, w.symbol) + " · "
                + Format.temp(c, w.todayMin) + " / " + Format.temp(c, w.todayMax);
        if (Prefs.feelsLike(c) && !Double.isNaN(w.feelsLike)) {
            text += " · " + c.getString(R.string.feels_like, Format.temp(c, w.feelsLike));
        }
        Notification n = new Notification.Builder(c, CH_CURRENT)
                .setSmallIcon(Icon.createWithBitmap(tempIcon(Format.temp(c, w.temp), px)))
                .setLargeIcon(Icons.render(c, w.symbol, px * 2, false, Prefs.dayNight(c)))
                .setContentTitle(Format.tempWithUnit(c, w.temp)
                        + (w.city.isEmpty() ? "" : " · " + w.city))
                .setContentText(text)
                .setContentIntent(open(c, 3))
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_STATUS)
                .build();
        nm.notify(ID_CURRENT, n);
    }

    static void cancelCurrent(Context c) {
        c.getSystemService(NotificationManager.class).cancel(ID_CURRENT);
    }

    /** "-12°" drawn as large as fits: the system tints it like the other status icons. */
    private static Bitmap tempIcon(String t, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);
        float size = px;
        Rect r = new Rect();
        do {
            p.setTextSize(size);
            p.getTextBounds(t, 0, t.length(), r);
            size -= 1;
        } while ((r.width() > px || r.height() > px * 0.8f) && size > 4);
        cv.drawText(t, px / 2f, px / 2f - r.exactCenterY(), p);
        return b;
    }
}
