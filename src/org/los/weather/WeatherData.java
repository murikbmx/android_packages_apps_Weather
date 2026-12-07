/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything shown by the widgets and the forecast, cached as JSON. Units: °C, m/s, mm, hPa, m.
 * NaN means unknown.
 */
public final class WeatherData {
    public static final class Hour {
        public long time;
        public double temp;
        public String symbol;
        public double precip;
        /** hours this entry covers: 1, or 3/6 further out */
        public int step = 1;
        public double precipProb = Double.NaN; // %
        public double uv = Double.NaN;
        public double gust = Double.NaN;
        public int code = -1; // WMO weather code, from Open-Meteo
        public double snow = Double.NaN; // cm
    }

    public static final class Day {
        public long date; // local midnight
        public double min;
        public double max;
        public String symbol;
        public double precip = Double.NaN;
        public double precipProb = Double.NaN;
        public double uvMax = Double.NaN;
    }

    /** Precipitation in 15 minute steps, for "rain in 20 min". */
    public static final class Minute {
        public long time;
        public double precip; // mm in the 15 minutes
        public double snow; // cm in the 15 minutes
    }

    public static final class Alert {
        public String id;
        public String title;
        public String text = "";
        public String severity = "moderate"; // minor | moderate | severe | extreme
        public long start;
        public long end;
        public boolean official;
    }

    public double lat;
    public double lon;
    public String city = "";
    public String provider = "";
    /** the chosen source failed, the data is Open-Meteo's */
    public boolean fallback;
    public long updated;

    public double temp;
    public double feelsLike = Double.NaN;
    public String symbol = "cloudy";
    public double windSpeed;
    public double windDir;
    public double humidity;
    public double precipNext = Double.NaN; // mm, next hours
    public double todayMin;
    public double todayMax;
    public long sunrise;
    public long sunset;

    public long moonrise;
    public long moonset;

    public double gust = Double.NaN;
    public double pressure = Double.NaN;
    public double visibility = Double.NaN;
    public double dewPoint = Double.NaN;
    public double uv = Double.NaN;
    public double uvMax = Double.NaN;
    public double aqi = Double.NaN; // European AQI
    public double pm25 = Double.NaN;
    public double pm10 = Double.NaN;
    public double todayPrecipProb = Double.NaN;
    public long minutelyUpdated;

    public final List<Hour> hours = new ArrayList<>();
    public final List<Day> days = new ArrayList<>();
    public final List<Minute> minutely = new ArrayList<>();
    public final List<Alert> alerts = new ArrayList<>();

    private static void putNum(JSONObject o, String k, double v) throws JSONException {
        if (!Double.isNaN(v)) o.put(k, v);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("lat", lat).put("lon", lon).put("city", city).put("provider", provider)
                .put("fallback", fallback)
                .put("updated", updated).put("temp", temp).put("symbol", symbol)
                .put("windSpeed", windSpeed).put("windDir", windDir).put("humidity", humidity)
                .put("todayMin", todayMin).put("todayMax", todayMax)
                .put("sunrise", sunrise).put("sunset", sunset)
                .put("moonrise", moonrise).put("moonset", moonset)
                .put("minutelyUpdated", minutelyUpdated);
        putNum(o, "feelsLike", feelsLike);
        putNum(o, "precipNext", precipNext);
        putNum(o, "gust", gust);
        putNum(o, "pressure", pressure);
        putNum(o, "visibility", visibility);
        putNum(o, "dewPoint", dewPoint);
        putNum(o, "uv", uv);
        putNum(o, "uvMax", uvMax);
        putNum(o, "aqi", aqi);
        putNum(o, "pm25", pm25);
        putNum(o, "pm10", pm10);
        putNum(o, "todayPrecipProb", todayPrecipProb);
        JSONArray h = new JSONArray();
        for (Hour x : hours) {
            JSONObject j = new JSONObject().put("t", x.time).put("temp", x.temp).put("s", x.symbol)
                    .put("p", x.precip).put("st", x.step).put("c", x.code);
            putNum(j, "pp", x.precipProb);
            putNum(j, "uv", x.uv);
            putNum(j, "g", x.gust);
            putNum(j, "sn", x.snow);
            h.put(j);
        }
        o.put("hours", h);
        JSONArray d = new JSONArray();
        for (Day x : days) {
            JSONObject j = new JSONObject().put("d", x.date).put("min", x.min).put("max", x.max)
                    .put("s", x.symbol);
            putNum(j, "p", x.precip);
            putNum(j, "pp", x.precipProb);
            putNum(j, "uv", x.uvMax);
            d.put(j);
        }
        o.put("days", d);
        JSONArray m = new JSONArray();
        for (Minute x : minutely) {
            m.put(new JSONObject().put("t", x.time).put("p", x.precip).put("sn", x.snow));
        }
        o.put("minutely", m);
        JSONArray a = new JSONArray();
        for (Alert x : alerts) {
            a.put(new JSONObject().put("id", x.id).put("title", x.title).put("text", x.text)
                    .put("sev", x.severity).put("start", x.start).put("end", x.end)
                    .put("off", x.official));
        }
        o.put("alerts", a);
        return o;
    }

    public static WeatherData fromJson(JSONObject o) throws JSONException {
        WeatherData w = new WeatherData();
        w.lat = o.getDouble("lat");
        w.lon = o.getDouble("lon");
        w.city = o.optString("city");
        w.provider = o.optString("provider");
        w.fallback = o.optBoolean("fallback");
        w.updated = o.getLong("updated");
        w.temp = o.getDouble("temp");
        w.feelsLike = o.optDouble("feelsLike", Double.NaN);
        w.symbol = o.getString("symbol");
        w.windSpeed = o.optDouble("windSpeed");
        w.windDir = o.optDouble("windDir");
        w.humidity = o.optDouble("humidity");
        w.precipNext = o.optDouble("precipNext", Double.NaN);
        w.todayMin = o.optDouble("todayMin");
        w.todayMax = o.optDouble("todayMax");
        w.sunrise = o.optLong("sunrise");
        w.sunset = o.optLong("sunset");
        w.moonrise = o.optLong("moonrise");
        w.moonset = o.optLong("moonset");
        w.minutelyUpdated = o.optLong("minutelyUpdated");
        w.gust = o.optDouble("gust", Double.NaN);
        w.pressure = o.optDouble("pressure", Double.NaN);
        w.visibility = o.optDouble("visibility", Double.NaN);
        w.dewPoint = o.optDouble("dewPoint", Double.NaN);
        w.uv = o.optDouble("uv", Double.NaN);
        w.uvMax = o.optDouble("uvMax", Double.NaN);
        w.aqi = o.optDouble("aqi", Double.NaN);
        w.pm25 = o.optDouble("pm25", Double.NaN);
        w.pm10 = o.optDouble("pm10", Double.NaN);
        w.todayPrecipProb = o.optDouble("todayPrecipProb", Double.NaN);
        JSONArray h = o.optJSONArray("hours");
        for (int i = 0; h != null && i < h.length(); i++) {
            JSONObject x = h.getJSONObject(i);
            Hour hr = new Hour();
            hr.time = x.getLong("t");
            hr.temp = x.getDouble("temp");
            hr.symbol = x.getString("s");
            hr.precip = x.optDouble("p", 0);
            hr.step = x.optInt("st", 1);
            hr.code = x.optInt("c", -1);
            hr.precipProb = x.optDouble("pp", Double.NaN);
            hr.uv = x.optDouble("uv", Double.NaN);
            hr.gust = x.optDouble("g", Double.NaN);
            hr.snow = x.optDouble("sn", Double.NaN);
            w.hours.add(hr);
        }
        JSONArray d = o.optJSONArray("days");
        for (int i = 0; d != null && i < d.length(); i++) {
            JSONObject x = d.getJSONObject(i);
            Day dy = new Day();
            dy.date = x.getLong("d");
            dy.min = x.getDouble("min");
            dy.max = x.getDouble("max");
            dy.symbol = x.getString("s");
            dy.precip = x.optDouble("p", Double.NaN);
            dy.precipProb = x.optDouble("pp", Double.NaN);
            dy.uvMax = x.optDouble("uv", Double.NaN);
            w.days.add(dy);
        }
        JSONArray m = o.optJSONArray("minutely");
        for (int i = 0; m != null && i < m.length(); i++) {
            JSONObject x = m.getJSONObject(i);
            Minute mn = new Minute();
            mn.time = x.getLong("t");
            mn.precip = x.optDouble("p", 0);
            mn.snow = x.optDouble("sn", 0);
            w.minutely.add(mn);
        }
        JSONArray a = o.optJSONArray("alerts");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            Alert al = new Alert();
            al.id = x.getString("id");
            al.title = x.getString("title");
            al.text = x.optString("text");
            al.severity = x.optString("sev", "moderate");
            al.start = x.optLong("start");
            al.end = x.optLong("end");
            al.official = x.optBoolean("off");
            w.alerts.add(al);
        }
        return w;
    }

    /** The next 24 hourly entries from now (1 hour steps where the source has them). */
    public List<Hour> next24() {
        List<Hour> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Hour h : hours) {
            if (h.time + h.step * 3600000L <= now) continue;
            out.add(h);
            if (out.size() == 24) break;
        }
        return out;
    }

    /** The entries of the local day starting at midnight dayStart. */
    public List<Hour> hoursOf(long dayStart) {
        List<Hour> out = new ArrayList<>();
        long end = dayStart + 24 * 3600000L + 3600000L; // DST: a day may last 25 hours
        for (Hour h : hours) {
            if (h.time >= dayStart && h.time < end
                    && (out.isEmpty() || h.time > out.get(out.size() - 1).time)) {
                if (h.time >= dayStart + 25 * 3600000L) break;
                out.add(h);
            }
        }
        // only the hours of that calendar day
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(dayStart);
        int day = c.get(java.util.Calendar.DAY_OF_YEAR);
        out.removeIf(h -> {
            c.setTimeInMillis(h.time);
            return c.get(java.util.Calendar.DAY_OF_YEAR) != day;
        });
        return out;
    }
}
