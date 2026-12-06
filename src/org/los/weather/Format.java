/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;
import android.text.format.DateFormat;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class Format {
    private Format() {}

    static double toUnit(Context c, double celsius) {
        return Prefs.metric(c) ? celsius : celsius * 9 / 5 + 32;
    }

    /** "-2°" */
    static String temp(Context c, double celsius) {
        return Math.round(toUnit(c, celsius)) + "°";
    }

    /** "0°C" (or "0°" without the unit symbol) */
    static String tempWithUnit(Context c, double celsius) {
        return temp(c, celsius) + (Prefs.tempSymbol(c) ? (Prefs.metric(c) ? "C" : "F") : "");
    }

    /** "В 22 км/ч": where the wind comes from, and its speed */
    static String wind(Context c, double speedMs, double fromDeg) {
        String unit = Prefs.windUnit(c);
        long v;
        int res;
        switch (unit) {
            case "ms": v = Math.round(speedMs); res = R.string.unit_ms; break;
            case "mph": v = Math.round(speedMs * 2.23694); res = R.string.unit_mph; break;
            default: v = Math.round(speedMs * 3.6); res = R.string.unit_kmh; break;
        }
        String[] dirs = c.getResources().getStringArray(R.array.wind_directions);
        String dir = dirs[(int) Math.round(((fromDeg % 360) + 360) % 360 / 45.0) % 8];
        return dir + " " + c.getString(res, v);
    }

    static String percent(double v) {
        return Math.round(v) + "%";
    }

    /** "0,6 мм" */
    static String precip(Context c, double mm) {
        NumberFormat f = NumberFormat.getNumberInstance();
        f.setMaximumFractionDigits(1);
        f.setMinimumFractionDigits(mm > 0 && mm < 10 ? 1 : 0);
        return c.getString(R.string.unit_mm, f.format(mm));
    }

    static String time(Context c, long millis) {
        if (millis == 0) return "–";
        return DateFormat.getTimeFormat(c).format(new Date(millis));
    }

    static String hour(Context c, long millis) {
        String pattern = DateFormat.is24HourFormat(c) ? "HH:mm" : "h a";
        return new SimpleDateFormat(pattern, Locale.getDefault()).format(new Date(millis));
    }

    /** "вс 15:46" */
    static String dayTime(Context c, long millis) {
        String day = new SimpleDateFormat("EE", Locale.getDefault()).format(new Date(millis));
        return day.toLowerCase(Locale.getDefault()) + " " + time(c, millis);
    }

    /** "понедельник" */
    static String weekday(long millis) {
        return new SimpleDateFormat("EEEE", Locale.getDefault()).format(new Date(millis))
                .toLowerCase(Locale.getDefault());
    }

    /** "395 944 км" */
    static String km(Context c, double km) {
        return c.getString(R.string.unit_km, NumberFormat.getIntegerInstance().format(Math.round(km)));
    }

    /** "1,93°" */
    static String degrees(double deg) {
        NumberFormat f = NumberFormat.getNumberInstance();
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return f.format(deg) + "°";
    }
}
