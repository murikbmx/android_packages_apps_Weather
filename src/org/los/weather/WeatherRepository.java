/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Cached weather, its updates and their schedule. */
public final class WeatherRepository {
    private static final String TAG = "Weather";
    static final String ACTION_UPDATED = "org.los.weather.UPDATED";
    private static final int JOB_PERIODIC = 1;
    private static final int JOB_NOW = 2;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private WeatherRepository() {}

    private static File cacheFile(Context c) {
        return new File(c.getFilesDir(), "weather.json");
    }

    public static WeatherData load(Context c) {
        File f = cacheFile(c);
        if (!f.exists()) return null;
        try {
            return WeatherData.fromJson(new JSONObject(
                    new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
        } catch (IOException | JSONException e) {
            Log.w(TAG, "bad cache", e);
            return null;
        }
    }

    private static void save(Context c, WeatherData w) throws IOException, JSONException {
        File tmp = new File(c.getFilesDir(), "weather.json.tmp");
        Files.write(tmp.toPath(), w.toJson().toString().getBytes(StandardCharsets.UTF_8));
        if (!tmp.renameTo(cacheFile(c))) throw new IOException("rename failed");
    }

    /** Last error shown in the forecast when there is no data yet. */
    static String lastError(Context c) {
        return Prefs.str(c, "last_error", null);
    }

    /** Blocking update; returns true on success. */
    static synchronized boolean update(Context c) {
        WeatherData previous = load(c);
        Locator.Place place = Locator.locate(c, previous);
        if (place == null) {
            setError(c, c.getString(Prefs.manualLocation(c)
                    ? R.string.error_no_city : R.string.error_no_location));
            return false;
        }
        try {
            WeatherData w = fetch(c, place.lat, place.lon);
            if (w == null) {
                setError(c, c.getString(R.string.error_no_key));
                return false;
            }
            w.city = place.name == null ? "" : place.name;
            addSunMoon(w);
            save(c, w);
            setError(c, null);
            Log.i(TAG, "updated " + w.provider + " " + w.city + " " + w.temp);
            return true;
        } catch (IOException | JSONException | RuntimeException e) {
            Log.w(TAG, "update failed", e);
            setError(c, c.getString(R.string.error_update));
            return false;
        } finally {
            notifyChanged(c);
        }
    }

    /** null when the chosen source needs an API key that isn't set. */
    private static WeatherData fetch(Context c, double lat, double lon) throws IOException {
        String provider = Prefs.provider(c);
        switch (provider) {
            case OpenMeteoProvider.ID:
                return OpenMeteoProvider.fetch(lat, lon);
            case WeatherApiProvider.ID:
            case OpenWeatherMapProvider.ID: {
                String key = Prefs.str(c, Prefs.apiKeyPref(provider), "").trim();
                if (key.isEmpty()) return null;
                return WeatherApiProvider.ID.equals(provider)
                        ? WeatherApiProvider.fetch(key, lat, lon)
                        : OpenWeatherMapProvider.fetch(key, lat, lon);
            }
            default:
                return MetNoProvider.fetch(lat, lon);
        }
    }

    /** The data source line under the widget and the forecast. */
    static String attribution(Context c, String provider) {
        switch (provider) {
            case OpenMeteoProvider.ID: return c.getString(R.string.attribution_openmeteo);
            case WeatherApiProvider.ID: return c.getString(R.string.attribution_weatherapi);
            case OpenWeatherMapProvider.ID: return c.getString(R.string.attribution_owm);
            default: return c.getString(R.string.attribution_metno);
        }
    }

    private static void setError(Context c, String error) {
        Prefs.get(c).edit().putString("last_error", error).apply();
    }

    static void notifyChanged(Context c) {
        WeatherWidgetProvider.updateAll(c);
        WeatherProvider.notifyChanged(c);
        c.sendBroadcast(new Intent(ACTION_UPDATED).setPackage(c.getPackageName()));
    }

    /** Sun (if the provider has none) and moon rise/set times from MET Norway Sunrise 3.0. */
    private static void addSunMoon(WeatherData w) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        String offset = ZonedDateTime.now(zone).getOffset().getId();
        if ("Z".equals(offset)) offset = "+00:00";
        String q = String.format(Locale.US, "?lat=%.4f&lon=%.4f&date=%s&offset=%s",
                w.lat, w.lon, today.format(DateTimeFormatter.ISO_LOCAL_DATE),
                offset.replace("+", "%2B"));
        try {
            if (w.sunrise == 0) {
                JSONObject p = Http.getJson("https://api.met.no/weatherapi/sunrise/3.0/sun" + q)
                        .getJSONObject("properties");
                w.sunrise = time(p, "sunrise");
                w.sunset = time(p, "sunset");
            }
            JSONObject m = Http.getJson("https://api.met.no/weatherapi/sunrise/3.0/moon" + q)
                    .getJSONObject("properties");
            w.moonrise = time(m, "moonrise");
            w.moonset = time(m, "moonset");
        } catch (IOException | JSONException e) {
            Log.w(TAG, "sun/moon failed", e);
        }
    }

    private static long time(JSONObject p, String key) {
        JSONObject o = p.optJSONObject(key);
        String t = o == null ? null : o.optString("time", null);
        if (t == null || t.isEmpty() || "null".equals(t)) return 0;
        return OffsetDateTime.parse(t).toInstant().toEpochMilli();
    }

    /** Update in the background now (refresh button, settings changes, widget added). */
    static void updateAsync(Context c) {
        Context app = c.getApplicationContext();
        EXECUTOR.execute(() -> update(app));
    }

    /** (Re)schedule the periodic update; also runs one soon if the cache is stale. */
    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        ComponentName svc = new ComponentName(c, UpdateJobService.class);
        int network = Prefs.wifiOnly(c) ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY;
        long interval = Prefs.intervalMinutes(c) * 60000L;
        js.schedule(new JobInfo.Builder(JOB_PERIODIC, svc)
                .setPeriodic(interval, Math.min(interval / 4, 30 * 60000L))
                .setRequiredNetworkType(network)
                .setPersisted(true)
                .build());
        WeatherData w = load(c);
        if (w == null || System.currentTimeMillis() - w.updated > interval) {
            js.schedule(new JobInfo.Builder(JOB_NOW, svc)
                    .setRequiredNetworkType(network)
                    .build());
        }
    }

    static void cancel(Context c) {
        c.getSystemService(JobScheduler.class).cancelAll();
    }
}
