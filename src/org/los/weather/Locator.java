/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.CancellationSignal;
import android.util.Log;

import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Where to show the weather for: the device location or the city picked by hand. */
final class Locator {
    private static final String TAG = "Weather";
    private static final long FRESH_MS = 30 * 60 * 1000L;

    private Locator() {}

    static final class Place {
        final double lat, lon;
        String name;

        Place(double lat, double lon, String name) {
            this.lat = lat;
            this.lon = lon;
            this.name = name;
        }
    }

    static boolean hasPermission(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Blocking: call off the main thread. Returns null when no location is known. */
    static Place locate(Context c, WeatherData previous) {
        if (Prefs.manualLocation(c)) {
            String name = Prefs.str(c, Prefs.CITY_NAME, null);
            String lat = Prefs.str(c, Prefs.CITY_LAT, null);
            String lon = Prefs.str(c, Prefs.CITY_LON, null);
            if (name == null || lat == null || lon == null) return null;
            return new Place(Double.parseDouble(lat), Double.parseDouble(lon), name);
        }
        Location loc = deviceLocation(c);
        if (loc == null) {
            return previous == null ? null : new Place(previous.lat, previous.lon, previous.city);
        }
        Place p = new Place(loc.getLatitude(), loc.getLongitude(), null);
        // keep the known name while the device stays in the same place
        if (previous != null && !previous.city.isEmpty()
                && distanceKm(previous.lat, previous.lon, p.lat, p.lon) < 3) {
            p.name = previous.city;
        } else {
            try {
                p.name = reverseGeocode(p.lat, p.lon);
            } catch (IOException e) {
                Log.w(TAG, "reverse geocoding failed", e);
                p.name = previous != null ? previous.city : "";
            }
        }
        return p;
    }

    private static Location deviceLocation(Context c) {
        if (!hasPermission(c)) return null;
        LocationManager lm = c.getSystemService(LocationManager.class);
        Location best = null;
        try {
            for (String provider : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            if (best != null && System.currentTimeMillis() - best.getTime() < FRESH_MS) {
                return best;
            }
            for (String provider : new String[] {
                    LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER,
                    LocationManager.GPS_PROVIDER}) {
                if (!lm.isProviderEnabled(provider)) continue;
                Location l = current(lm, provider);
                if (l != null) return l;
            }
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "location failed", e);
        }
        return best;
    }

    private static Location current(LocationManager lm, String provider) {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Location> result = new AtomicReference<>();
        CancellationSignal cancel = new CancellationSignal();
        lm.getCurrentLocation(provider, cancel, Runnable::run, l -> {
            result.set(l);
            done.countDown();
        });
        try {
            if (!done.await(30, TimeUnit.SECONDS)) cancel.cancel();
        } catch (InterruptedException e) {
            cancel.cancel();
        }
        return result.get();
    }

    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        float[] r = new float[1];
        Location.distanceBetween(lat1, lon1, lat2, lon2, r);
        return r[0] / 1000;
    }

    private static String lang() {
        return Locale.getDefault().getLanguage();
    }

    /** City (or town, village...) name from OpenStreetMap Nominatim. */
    static String reverseGeocode(double lat, double lon) throws IOException {
        JSONObject o = Http.getJson(String.format(Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=10"
                + "&lat=%.4f&lon=%.4f&accept-language=%s", lat, lon, lang()));
        JSONObject a = o.optJSONObject("address");
        if (a != null) {
            for (String k : new String[] {"city", "town", "village", "municipality",
                    "county", "state"}) {
                String v = a.optString(k, "");
                if (!v.isEmpty()) return v;
            }
        }
        return o.optString("name", "");
    }

    /** Places matching the name, from the Open-Meteo geocoding API. */
    static java.util.List<String[]> search(String name) throws IOException {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        JSONObject o = Http.getJson("https://geocoding-api.open-meteo.com/v1/search?count=15"
                + "&format=json&language=" + lang() + "&name="
                + URLEncoder.encode(name, StandardCharsets.UTF_8));
        org.json.JSONArray r = o.optJSONArray("results");
        for (int i = 0; r != null && i < r.length(); i++) {
            JSONObject x = r.optJSONObject(i);
            if (x == null) continue;
            String detail = String.join(", ", nonEmpty(x.optString("admin1", ""),
                    x.optString("country", "")));
            out.add(new String[] {x.optString("name"), detail,
                    String.valueOf(x.optDouble("latitude")),
                    String.valueOf(x.optDouble("longitude"))});
        }
        return out;
    }

    private static java.util.List<String> nonEmpty(String... s) {
        java.util.List<String> l = new java.util.ArrayList<>();
        for (String x : s) if (!x.isEmpty()) l.add(x);
        return l;
    }
}
