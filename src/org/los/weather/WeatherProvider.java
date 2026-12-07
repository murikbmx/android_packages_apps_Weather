/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Binder;
import android.os.Process;

import java.io.ByteArrayOutputStream;

/**
 * The current weather for the lock screen (SystemUI): one row with the texts as shown on the
 * widget and the icon as a PNG. Only the system may read it.
 */
public class WeatherProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://org.los.weather.provider/current");
    private static final String[] COLUMNS = {"enabled", "show_city", "city", "temp",
            "condition", "icon", "updated", "astro", "moon_icon"};
    private static final int ICON_PX = 192;
    private static final long STALE_MS = 12 * 3600 * 1000L;

    @Override
    public boolean onCreate() {
        return true;
    }

    private boolean callerAllowed() {
        int uid = Binder.getCallingUid();
        if (uid == Process.SYSTEM_UID || uid == Process.myUid()) return true;
        String[] pkgs = getContext().getPackageManager().getPackagesForUid(uid);
        if (pkgs == null) return false;
        for (String p : pkgs) if ("com.android.systemui".equals(p)) return true;
        return false;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args,
            String sortOrder) {
        if (!callerAllowed()) return null;
        long token = Binder.clearCallingIdentity();
        try {
            Context c = getContext();
            MatrixCursor m = new MatrixCursor(COLUMNS, 1);
            WeatherData w = WeatherRepository.load(c);
            // hide data that is too old to be the weather outside
            boolean enabled = Prefs.bool(c, Prefs.LOCKSCREEN, true) && w != null
                    && System.currentTimeMillis() - w.updated < STALE_MS;
            if (!enabled) {
                m.addRow(new Object[] {0, 0, null, null, null, null, 0L, null, null});
                if (w == null || Prefs.bool(c, Prefs.LOCKSCREEN, true)) {
                    WeatherRepository.updateIfStale(c);
                }
                return m;
            }
            Bitmap icon = Icons.render(c, w.symbol, ICON_PX, Prefs.iconShadow(c),
                    Prefs.dayNight(c));
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            icon.compress(Bitmap.CompressFormat.PNG, 100, png);
            // sunrise, sunset and the moon on an extra line
            String astro = null;
            byte[] moon = null;
            if (Prefs.lockscreenAstro(c)) {
                long now = System.currentTimeMillis();
                StringBuilder a = new StringBuilder();
                if (w.sunrise != 0) a.append("↑ ").append(Format.time(c, w.sunrise));
                if (w.sunset != 0) {
                    if (a.length() > 0) a.append("   ");
                    a.append("↓ ").append(Format.time(c, w.sunset));
                }
                if (a.length() > 0) a.append("   ");
                a.append(Format.percent(Astro.illumination(now) * 100));
                astro = a.toString();
                ByteArrayOutputStream mp = new ByteArrayOutputStream();
                Icons.moon(ICON_PX / 2, Astro.phase(now), Prefs.iconShadow(c))
                        .compress(Bitmap.CompressFormat.PNG, 100, mp);
                moon = mp.toByteArray();
            }
            m.addRow(new Object[] {1, Prefs.bool(c, Prefs.LOCKSCREEN_CITY, true) ? 1 : 0,
                    w.city.isEmpty() ? null : w.city, Format.tempWithUnit(c, w.temp), Icons.condition(c, w.symbol),
                    png.toByteArray(), w.updated, astro, moon});
            WeatherRepository.updateIfStale(c);
            return m;
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    static void notifyChanged(Context c) {
        c.getContentResolver().notifyChange(URI, null);
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
