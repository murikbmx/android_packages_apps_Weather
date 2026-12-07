/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** WeatherAPI.com with the user's own key (the free plan gives 3 days). */
final class WeatherApiProvider {
    static final String ID = "weatherapi";

    private WeatherApiProvider() {}

    static WeatherData fetch(String key, double lat, double lon) throws IOException {
        String url = String.format(Locale.US, "https://api.weatherapi.com/v1/forecast.json"
                + "?q=%.4f,%.4f&days=8&aqi=no&alerts=yes&lang=%s&key=", lat, lon,
                Locale.getDefault().getLanguage())
                + URLEncoder.encode(key, StandardCharsets.UTF_8);
        try {
            return parse(Http.getJson(url), lat, lon);
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** WeatherAPI condition code to the MET Norway symbol names. */
    static String symbol(int code, boolean day) {
        String sfx = day ? "_day" : "_night";
        switch (code) {
            case 1000: return "clearsky" + sfx;
            case 1003: return "partlycloudy" + sfx;
            case 1006: case 1009: return "cloudy";
            case 1030: case 1135: case 1147: return "fog";
            case 1063: case 1150: case 1153: case 1180: case 1183: return "lightrain";
            case 1186: case 1189: return "rain";
            case 1192: case 1195: case 1246: return "heavyrain";
            case 1066: case 1210: case 1213: return "lightsnow";
            case 1114: case 1216: case 1219: return "snow";
            case 1117: case 1222: case 1225: return "heavysnow";
            case 1069: case 1072: case 1168: case 1171: case 1198: case 1201:
            case 1204: case 1237: return "lightsleet";
            case 1207: return "sleet";
            case 1240: return "lightrainshowers" + sfx;
            case 1243: return "rainshowers" + sfx;
            case 1249: case 1252: case 1261: case 1264: return "sleetshowers" + sfx;
            case 1255: return "lightsnowshowers" + sfx;
            case 1258: return "snowshowers" + sfx;
            case 1087: case 1273: return "rainandthunder";
            case 1276: return "heavyrainandthunder";
            case 1279: case 1282: return "snowandthunder";
            default: return "cloudy";
        }
    }

    /** Official warnings (where WeatherAPI has them). */
    private static void parseAlerts(JSONObject root, WeatherData w) {
        JSONObject alerts = root.optJSONObject("alerts");
        JSONArray list = alerts == null ? null : alerts.optJSONArray("alert");
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject a = list.optJSONObject(i);
            if (a == null) continue;
            WeatherData.Alert al = new WeatherData.Alert();
            al.title = a.optString("event", a.optString("headline", ""));
            if (al.title.isEmpty()) continue;
            al.text = a.optString("desc", "").trim();
            String sev = a.optString("severity", "").toLowerCase(Locale.ROOT);
            al.severity = sev.contains("extreme") ? "extreme" : sev.contains("severe") ? "severe"
                    : sev.contains("minor") ? "minor" : "moderate";
            al.start = parseTime(a.optString("effective", ""));
            al.end = parseTime(a.optString("expires", ""));
            al.official = true;
            al.id = "wapi:" + al.title + ":" + al.start;
            if (al.end != 0 && al.end < System.currentTimeMillis()) continue;
            w.alerts.add(al);
        }
    }

    private static long parseTime(String s) {
        try {
            return java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    static WeatherData parse(JSONObject root, double lat, double lon) throws JSONException {
        long now = System.currentTimeMillis();
        WeatherData w = new WeatherData();
        w.lat = lat;
        w.lon = lon;
        w.provider = ID;
        w.updated = now;

        JSONObject cur = root.getJSONObject("current");
        w.temp = cur.getDouble("temp_c");
        w.feelsLike = cur.optDouble("feelslike_c", Double.NaN);
        w.humidity = cur.optDouble("humidity");
        w.windSpeed = cur.optDouble("wind_kph") / 3.6;
        w.windDir = cur.optDouble("wind_degree");
        w.symbol = symbol(cur.getJSONObject("condition").optInt("code"),
                cur.optInt("is_day", 1) == 1);

        JSONArray days = root.getJSONObject("forecast").getJSONArray("forecastday");
        double precip24 = 0;
        for (int i = 0; i < days.length(); i++) {
            JSONObject fd = days.getJSONObject(i);
            JSONObject day = fd.getJSONObject("day");
            JSONArray hours = fd.getJSONArray("hour");
            for (int k = 0; k < hours.length(); k++) {
                JSONObject h = hours.getJSONObject(k);
                long t = h.getLong("time_epoch") * 1000;
                if (t + 3600000L <= now) continue;
                WeatherData.Hour hr = new WeatherData.Hour();
                hr.time = t;
                hr.temp = h.getDouble("temp_c");
                hr.symbol = symbol(h.getJSONObject("condition").optInt("code"),
                        h.optInt("is_day", 1) == 1);
                hr.precip = h.optDouble("precip_mm", 0);
                int chance = Math.max(h.optInt("chance_of_rain", 0), h.optInt("chance_of_snow", 0));
                hr.precipProb = chance;
                hr.gust = h.optDouble("gust_kph", Double.NaN) / 3.6;
                hr.uv = h.optDouble("uv", Double.NaN);
                if (t < now + 24 * 3600000L) precip24 += hr.precip;
                w.hours.add(hr);
            }
            if (i == 0) {
                w.todayMin = day.getDouble("mintemp_c");
                w.todayMax = day.getDouble("maxtemp_c");
                continue;
            }
            WeatherData.Day d = new WeatherData.Day();
            d.date = fd.getLong("date_epoch") * 1000;
            d.min = day.getDouble("mintemp_c");
            d.max = day.getDouble("maxtemp_c");
            d.symbol = symbol(day.getJSONObject("condition").optInt("code"), true);
            d.precip = day.optDouble("totalprecip_mm", Double.NaN);
            d.precipProb = Math.max(day.optInt("daily_chance_of_rain", 0),
                    day.optInt("daily_chance_of_snow", 0));
            d.uvMax = day.optDouble("uv", Double.NaN);
            w.days.add(d);
        }
        w.precipNext = precip24;
        w.gust = cur.optDouble("gust_kph", Double.NaN) / 3.6;
        w.pressure = cur.optDouble("pressure_mb", Double.NaN);
        w.visibility = cur.optDouble("vis_km", Double.NaN) * 1000;
        w.dewPoint = cur.optDouble("dewpoint_c", Double.NaN);
        w.uv = cur.optDouble("uv", Double.NaN);
        parseAlerts(root, w);
        if (Double.isNaN(w.feelsLike)) w.feelsLike = Astro.feelsLike(w.temp, w.windSpeed, w.humidity);
        return w;
    }
}
