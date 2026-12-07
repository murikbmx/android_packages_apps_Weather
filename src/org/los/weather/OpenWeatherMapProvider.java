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
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** OpenWeatherMap free API (current + 5 days in 3 hour steps) with the user's own key. */
final class OpenWeatherMapProvider {
    static final String ID = "owm";

    private OpenWeatherMapProvider() {}

    static WeatherData fetch(String key, double lat, double lon) throws IOException {
        String q = String.format(Locale.US, "?lat=%.4f&lon=%.4f&units=metric&lang=%s&appid=",
                lat, lon, Locale.getDefault().getLanguage())
                + URLEncoder.encode(key, StandardCharsets.UTF_8);
        try {
            JSONObject current = Http.getJson("https://api.openweathermap.org/data/2.5/weather" + q);
            JSONObject forecast = Http.getJson("https://api.openweathermap.org/data/2.5/forecast" + q);
            return parse(current, forecast, lat, lon);
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** OpenWeatherMap condition id to the MET Norway symbol names. */
    static String symbol(int id, boolean day) {
        String sfx = day ? "_day" : "_night";
        if (id >= 200 && id < 300) return id == 202 || id == 212 ? "heavyrainandthunder" : "rainandthunder";
        if (id >= 300 && id < 400) return "lightrain";
        if (id == 500) return "lightrain";
        if (id == 501) return "rain";
        if (id >= 502 && id <= 504) return "heavyrain";
        if (id == 511) return "sleet";
        if (id == 520) return "lightrainshowers" + sfx;
        if (id == 521) return "rainshowers" + sfx;
        if (id >= 522 && id < 600) return "heavyrainshowers" + sfx;
        if (id == 600) return "lightsnow";
        if (id == 601) return "snow";
        if (id == 602) return "heavysnow";
        if (id >= 611 && id <= 616) return "sleet";
        if (id >= 620 && id < 700) return "snowshowers" + sfx;
        if (id >= 700 && id < 800) return "fog";
        if (id == 800) return "clearsky" + sfx;
        if (id == 801) return "fair" + sfx;
        if (id == 802) return "partlycloudy" + sfx;
        return "cloudy";
    }

    private static String symbolOf(JSONObject o) throws JSONException {
        JSONObject wx = o.getJSONArray("weather").getJSONObject(0);
        return symbol(wx.optInt("id", 804), !wx.optString("icon", "d").endsWith("n"));
    }

    static WeatherData parse(JSONObject cur, JSONObject fc, double lat, double lon)
            throws JSONException {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        long now = System.currentTimeMillis();
        WeatherData w = new WeatherData();
        w.lat = lat;
        w.lon = lon;
        w.provider = ID;
        w.updated = now;

        JSONObject main = cur.getJSONObject("main");
        w.temp = main.getDouble("temp");
        w.feelsLike = main.optDouble("feels_like", Double.NaN);
        w.humidity = main.optDouble("humidity");
        JSONObject wind = cur.optJSONObject("wind");
        if (wind != null) {
            w.windSpeed = wind.optDouble("speed");
            w.windDir = wind.optDouble("deg");
        }
        w.symbol = symbolOf(cur);
        w.pressure = main.optDouble("pressure", Double.NaN);
        w.visibility = cur.optDouble("visibility", Double.NaN);
        if (wind != null) w.gust = wind.optDouble("gust", Double.NaN);
        JSONObject sys = cur.optJSONObject("sys");
        if (sys != null) {
            w.sunrise = sys.optLong("sunrise") * 1000;
            w.sunset = sys.optLong("sunset") * 1000;
        }
        w.todayMin = w.todayMax = w.temp;

        Map<LocalDate, WeatherData.Day> days = new TreeMap<>();
        Map<LocalDate, Integer> score = new TreeMap<>();
        JSONArray list = fc.getJSONArray("list");
        double precip24 = 0;
        for (int i = 0; i < list.length(); i++) {
            JSONObject e = list.getJSONObject(i);
            long t = e.getLong("dt") * 1000;
            JSONObject m = e.getJSONObject("main");
            double temp = m.getDouble("temp");
            LocalDate date = Instant.ofEpochMilli(t).atZone(zone).toLocalDate();
            int hour = Instant.ofEpochMilli(t).atZone(zone).getHour();
            double precip = 0;
            JSONObject rain = e.optJSONObject("rain"), snow = e.optJSONObject("snow");
            if (rain != null) precip += rain.optDouble("3h", 0);
            if (snow != null) precip += snow.optDouble("3h", 0);
            if (t + 3 * 3600000L > now) {
                WeatherData.Hour h = new WeatherData.Hour();
                h.time = t;
                h.temp = temp;
                h.step = 3;
                h.symbol = symbolOf(e);
                h.precip = precip;
                if (e.has("pop")) h.precipProb = e.optDouble("pop") * 100;
                JSONObject wd = e.optJSONObject("wind");
                if (wd != null) h.gust = wd.optDouble("gust", Double.NaN);
                if (t < now + 24 * 3600000L) precip24 += precip;
                w.hours.add(h);
            }
            if (date.equals(today)) {
                w.todayMin = Math.min(w.todayMin, m.optDouble("temp_min", temp));
                w.todayMax = Math.max(w.todayMax, m.optDouble("temp_max", temp));
            } else if (date.isAfter(today)) {
                WeatherData.Day d = days.get(date);
                if (d == null) {
                    d = new WeatherData.Day();
                    d.date = date.atStartOfDay(zone).toInstant().toEpochMilli();
                    d.min = Double.MAX_VALUE;
                    d.max = -Double.MAX_VALUE;
                    days.put(date, d);
                }
                d.min = Math.min(d.min, m.optDouble("temp_min", temp));
                d.max = Math.max(d.max, m.optDouble("temp_max", temp));
                int sc = Math.abs(hour - 13);
                Integer best = score.get(date);
                if (best == null || sc < best) {
                    d.symbol = symbolOf(e).replace("_night", "_day");
                    score.put(date, sc);
                }
            }
        }
        w.precipNext = precip24;
        w.days.addAll(days.values());
        if (Double.isNaN(w.feelsLike)) w.feelsLike = Astro.feelsLike(w.temp, w.windSpeed, w.humidity);
        return w;
    }
}
