/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What every source gets from Open-Meteo on top (no key needed): precipitation in 15 minute
 * steps, UV, gusts, probability of precipitation, pressure, visibility, dew point, air quality,
 * and warnings worked out from the forecast. Plus MET Norway's official warnings in Norway.
 */
final class Extras {
    private static final String TAG = "Weather";

    private Extras() {}

    /** Everything; failures only leave the fields unknown. */
    static void add(Context c, WeatherData w, boolean withAlerts) {
        sWarnHours.clear();
        try {
            forecast(w);
        } catch (IOException | JSONException | RuntimeException e) {
            Log.w(TAG, "extras failed", e);
        }
        try {
            air(w);
        } catch (IOException | JSONException | RuntimeException e) {
            Log.w(TAG, "air quality failed", e);
        }
        if (!withAlerts) return;
        // official ones the source already brought (WeatherAPI) stay
        List<WeatherData.Alert> alerts = new ArrayList<>();
        for (WeatherData.Alert a : w.alerts) if (a.official) alerts.add(a);
        try {
            alerts.addAll(metAlerts(w.lat, w.lon));
        } catch (IOException | JSONException | RuntimeException e) {
            Log.w(TAG, "metalerts failed", e);
        }
        alerts.addAll(fromForecast(c, w));
        w.alerts.clear();
        w.alerts.addAll(alerts);
    }

    /** Only the 15 minute precipitation, for the rain notification between updates. */
    static boolean minutely(WeatherData w) {
        try {
            JSONObject root = Http.getJson(String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                    + "&minutely_15=precipitation,snowfall&forecast_minutely_15=12"
                    + "&timezone=auto&timeformat=unixtime", w.lat, w.lon));
            parseMinutely(root, w);
            return true;
        } catch (IOException | JSONException | RuntimeException e) {
            Log.w(TAG, "minutely failed", e);
            return false;
        }
    }

    private static void parseMinutely(JSONObject root, WeatherData w) throws JSONException {
        JSONObject m = root.optJSONObject("minutely_15");
        if (m == null) return;
        JSONArray t = m.getJSONArray("time");
        JSONArray p = m.getJSONArray("precipitation");
        JSONArray s = m.optJSONArray("snowfall");
        long now = System.currentTimeMillis();
        w.minutely.clear();
        for (int i = 0; i < t.length(); i++) {
            long time = t.getLong(i) * 1000;
            if (time + 15 * 60000L <= now) continue;
            WeatherData.Minute mn = new WeatherData.Minute();
            mn.time = time;
            mn.precip = p.optDouble(i, 0);
            mn.snow = s == null ? 0 : s.optDouble(i, 0);
            w.minutely.add(mn);
        }
        w.minutelyUpdated = now;
    }

    private static void forecast(WeatherData w) throws IOException, JSONException {
        JSONObject root = Http.getJson(String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                + "&current=uv_index,wind_gusts_10m,pressure_msl,dew_point_2m,visibility"
                + "&minutely_15=precipitation,snowfall&forecast_minutely_15=12"
                + "&hourly=uv_index,wind_gusts_10m,precipitation_probability,weather_code,"
                + "precipitation,snowfall,temperature_2m"
                + "&daily=uv_index_max,precipitation_probability_max,precipitation_sum"
                + "&forecast_days=8&wind_speed_unit=ms&timezone=auto&timeformat=unixtime",
                w.lat, w.lon));
        parseMinutely(root, w);

        JSONObject cur = root.optJSONObject("current");
        if (cur != null) {
            // the source's own values first
            if (Double.isNaN(w.uv)) w.uv = cur.optDouble("uv_index", Double.NaN);
            if (Double.isNaN(w.gust)) w.gust = cur.optDouble("wind_gusts_10m", Double.NaN);
            if (Double.isNaN(w.pressure)) w.pressure = cur.optDouble("pressure_msl", Double.NaN);
            if (Double.isNaN(w.dewPoint)) w.dewPoint = cur.optDouble("dew_point_2m", Double.NaN);
            if (Double.isNaN(w.visibility)) w.visibility = cur.optDouble("visibility", Double.NaN);
        }

        JSONObject h = root.getJSONObject("hourly");
        JSONArray ht = h.getJSONArray("time");
        Map<Long, Integer> index = new HashMap<>();
        for (int i = 0; i < ht.length(); i++) index.put(ht.getLong(i) * 1000, i);
        JSONArray uv = h.getJSONArray("uv_index");
        JSONArray gust = h.getJSONArray("wind_gusts_10m");
        JSONArray prob = h.getJSONArray("precipitation_probability");
        JSONArray code = h.getJSONArray("weather_code");
        JSONArray snow = h.getJSONArray("snowfall");
        for (WeatherData.Hour hr : w.hours) {
            Integer i = index.get(hr.time);
            if (i == null) continue;
            if (Double.isNaN(hr.uv)) hr.uv = num(uv, i);
            if (Double.isNaN(hr.gust)) {
                // the strongest gust over the entry's hours
                double g = Double.NaN;
                for (int k = 0; k < hr.step && i + k < gust.length(); k++) {
                    double v = num(gust, i + k);
                    if (!Double.isNaN(v) && (Double.isNaN(g) || v > g)) g = v;
                }
                hr.gust = g;
            }
            if (Double.isNaN(hr.precipProb)) {
                double p = Double.NaN;
                for (int k = 0; k < hr.step && i + k < prob.length(); k++) {
                    double v = num(prob, i + k);
                    if (!Double.isNaN(v) && (Double.isNaN(p) || v > p)) p = v;
                }
                hr.precipProb = p;
            }
            if (hr.code < 0) hr.code = code.optInt(i, -1);
            if (Double.isNaN(hr.snow)) {
                double s = 0;
                for (int k = 0; k < hr.step && i + k < snow.length(); k++) {
                    double v = num(snow, i + k);
                    if (!Double.isNaN(v)) s += v;
                }
                hr.snow = s;
            }
        }
        // the hourly data for the warnings, from now on, whatever the source's steps are
        long now = System.currentTimeMillis();
        sWarnHours.clear();
        JSONArray temp = h.getJSONArray("temperature_2m");
        JSONArray precip = h.getJSONArray("precipitation");
        for (int i = 0; i < ht.length(); i++) {
            long t = ht.getLong(i) * 1000;
            if (t + 3600000L <= now || t > now + 24 * 3600000L) continue;
            WeatherData.Hour x = new WeatherData.Hour();
            x.time = t;
            x.temp = num(temp, i);
            x.precip = num(precip, i);
            x.gust = num(gust, i);
            x.code = code.optInt(i, -1);
            x.snow = num(snow, i);
            sWarnHours.add(x);
        }

        JSONObject d = root.getJSONObject("daily");
        JSONArray dt = d.getJSONArray("time");
        JSONArray uvMax = d.getJSONArray("uv_index_max");
        JSONArray pMax = d.getJSONArray("precipitation_probability_max");
        JSONArray pSum = d.getJSONArray("precipitation_sum");
        Map<String, Integer> byDay = new HashMap<>();
        SimpleDateFormat key = new SimpleDateFormat("yyyyMMdd", Locale.US);
        for (int i = 0; i < dt.length(); i++) byDay.put(key.format(new Date(dt.getLong(i) * 1000)), i);
        Integer today = byDay.get(key.format(new Date()));
        if (today != null) {
            if (Double.isNaN(w.uvMax)) w.uvMax = num(uvMax, today);
            w.todayPrecipProb = num(pMax, today);
        }
        for (WeatherData.Day day : w.days) {
            Integer i = byDay.get(key.format(new Date(day.date)));
            if (i == null) continue;
            if (Double.isNaN(day.uvMax)) day.uvMax = num(uvMax, i);
            if (Double.isNaN(day.precipProb)) day.precipProb = num(pMax, i);
            if (Double.isNaN(day.precip)) day.precip = num(pSum, i);
        }
    }

    /** Open-Meteo's hourly data of the last forecast() call, for the warnings. */
    private static final List<WeatherData.Hour> sWarnHours = new ArrayList<>();

    private static double num(JSONArray a, int i) {
        return a.isNull(i) ? Double.NaN : a.optDouble(i, Double.NaN);
    }

    private static void air(WeatherData w) throws IOException, JSONException {
        JSONObject root = Http.getJson(String.format(Locale.US,
                "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f"
                + "&longitude=%.4f&current=european_aqi,pm2_5,pm10&timezone=auto",
                w.lat, w.lon));
        JSONObject cur = root.getJSONObject("current");
        w.aqi = cur.isNull("european_aqi") ? Double.NaN : cur.optDouble("european_aqi");
        w.pm25 = cur.isNull("pm2_5") ? Double.NaN : cur.optDouble("pm2_5");
        w.pm10 = cur.isNull("pm10") ? Double.NaN : cur.optDouble("pm10");
    }

    /** MET Norway MetAlerts: official warnings, Norway (and its waters) only. */
    private static List<WeatherData.Alert> metAlerts(double lat, double lon)
            throws IOException, JSONException {
        List<WeatherData.Alert> out = new ArrayList<>();
        if (lat < 57 || lat > 82 || lon < 3 || lon > 33) return out;
        JSONObject root = Http.getJson(String.format(Locale.US,
                "https://api.met.no/weatherapi/metalerts/2.0/current.json?lat=%.4f&lon=%.4f"
                + "&lang=%s", lat, lon, "no".equals(Locale.getDefault().getLanguage())
                        ? "no" : "en"));
        JSONArray f = root.optJSONArray("features");
        for (int i = 0; f != null && i < f.length(); i++) {
            JSONObject p = f.getJSONObject(i).optJSONObject("properties");
            if (p == null) continue;
            WeatherData.Alert a = new WeatherData.Alert();
            a.title = p.optString("eventAwarenessName", p.optString("title", ""));
            if (a.title.isEmpty()) continue;
            a.text = (p.optString("description", "") + "\n" + p.optString("instruction", ""))
                    .trim();
            String sev = p.optString("severity", "").toLowerCase(Locale.ROOT);
            a.severity = sev.isEmpty() ? "moderate" : sev;
            JSONObject when = f.getJSONObject(i).optJSONObject("when");
            JSONArray iv = when == null ? null : when.optJSONArray("interval");
            if (iv != null && iv.length() == 2) {
                a.start = parse(iv.optString(0));
                a.end = parse(iv.optString(1));
            }
            a.official = true;
            a.id = "metno:" + p.optString("id", a.title + a.start);
            out.add(a);
        }
        return out;
    }

    private static long parse(String s) {
        try {
            return java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /**
     * Warnings worked out from the next 24 hours of the forecast: thunderstorms, freezing rain,
     * downpours, heavy rain or snow, strong wind, heat and frost.
     */
    static List<WeatherData.Alert> fromForecast(Context c, WeatherData w) {
        List<WeatherData.Alert> out = new ArrayList<>();
        List<WeatherData.Hour> hs = new ArrayList<>(sWarnHours);
        if (hs.isEmpty()) return out;
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.US);

        Rule[] rules = {
            new Rule("hail", "severe", R.string.warn_hail, h -> h.code == 96 || h.code == 99),
            new Rule("thunder", "moderate", R.string.warn_thunder, h -> h.code == 95),
            new Rule("freezing", "severe", R.string.warn_freezing_rain,
                    h -> h.code == 66 || h.code == 67 || h.code == 56 || h.code == 57),
            new Rule("downpour", "severe", R.string.warn_downpour, h -> h.precip >= 10),
            new Rule("storm", "severe", R.string.warn_storm, h -> h.gust >= 25),
            new Rule("wind", "moderate", R.string.warn_wind, h -> h.gust >= 18 && h.gust < 25),
            new Rule("heat", "moderate", R.string.warn_heat, h -> h.temp >= 35),
            new Rule("frost", "moderate", R.string.warn_frost, h -> h.temp <= -25),
        };
        for (Rule r : rules) {
            WeatherData.Alert a = null;
            double peak = Double.NaN;
            for (WeatherData.Hour h : hs) {
                if (!r.test.matches(h)) continue;
                if (a == null) {
                    a = new WeatherData.Alert();
                    a.start = h.time;
                }
                a.end = h.time + 3600000L;
                double v = "storm".equals(r.type) || "wind".equals(r.type) ? h.gust
                        : "downpour".equals(r.type) ? h.precip
                        : "heat".equals(r.type) ? h.temp
                        : "frost".equals(r.type) ? -h.temp : Double.NaN;
                if (!Double.isNaN(v) && (Double.isNaN(peak) || v > peak)) peak = v;
            }
            if (a == null) continue;
            if ("wind".equals(r.type) && hasType(out, "storm")) continue;
            if ("thunder".equals(r.type) && hasType(out, "hail")) continue;
            a.title = c.getString(r.title);
            a.severity = r.severity;
            a.id = "fc:" + r.type + ":" + day.format(new Date(a.start));
            a.text = detail(c, r.type, peak, a.start, a.end);
            out.add(a);
        }

        // a lot of rain or snow over 12 hours, without a downpour
        double rain = 0, snow = 0;
        long rainStart = 0, snowStart = 0;
        for (int i = 0; i < hs.size() && i < 12; i++) {
            WeatherData.Hour h = hs.get(i);
            double s = Double.isNaN(h.snow) ? 0 : h.snow;
            double p = Double.isNaN(h.precip) ? 0 : h.precip;
            if (s > 0) {
                snow += s;
                if (snowStart == 0) snowStart = h.time;
            } else if (p > 0) {
                rain += p;
                if (rainStart == 0) rainStart = h.time;
            }
        }
        long end12 = hs.get(Math.min(11, hs.size() - 1)).time + 3600000L;
        if (rain >= 25 && !hasType(out, "downpour")) {
            out.add(simple(c, "rain", R.string.warn_heavy_rain,
                    c.getString(R.string.warn_amount_rain, Format.precip(c, rain)),
                    rainStart, end12, day));
        }
        if (snow >= 6) {
            out.add(simple(c, "snow", R.string.warn_heavy_snow,
                    c.getString(R.string.warn_amount_snow, Math.round(snow)),
                    snowStart, end12, day));
        }
        return out;
    }

    private static boolean hasType(List<WeatherData.Alert> l, String type) {
        for (WeatherData.Alert a : l) if (a.id.startsWith("fc:" + type + ":")) return true;
        return false;
    }

    private static WeatherData.Alert simple(Context c, String type, int title, String text,
            long start, long end, SimpleDateFormat day) {
        WeatherData.Alert a = new WeatherData.Alert();
        a.title = c.getString(title);
        a.severity = "moderate";
        a.start = start;
        a.end = end;
        a.text = text + "\n" + Format.timeRange(c, start, end);
        a.id = "fc:" + type + ":" + day.format(new Date(start));
        return a;
    }

    private static String detail(Context c, String type, double peak, long start, long end) {
        String when = Format.timeRange(c, start, end);
        if (Double.isNaN(peak)) return when;
        switch (type) {
            case "storm":
            case "wind":
                return c.getString(R.string.warn_gusts, Format.speed(c, peak)) + "\n" + when;
            case "downpour":
                return c.getString(R.string.warn_per_hour, Format.precip(c, peak)) + "\n" + when;
            case "heat":
                return c.getString(R.string.warn_up_to, Format.temp(c, peak)) + "\n" + when;
            case "frost":
                return c.getString(R.string.warn_down_to, Format.temp(c, -peak)) + "\n" + when;
            default:
                return when;
        }
    }

    private interface Test {
        boolean matches(WeatherData.Hour h);
    }

    private static final class Rule {
        final String type, severity;
        final int title;
        final Test test;

        Rule(String type, String severity, int title, Test test) {
            this.type = type;
            this.severity = severity;
            this.title = title;
            this.test = test;
        }
    }
}
