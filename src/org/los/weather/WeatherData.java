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

/** Everything shown by the widget and the forecast, cached as JSON. Units: °C, m/s, mm. */
public final class WeatherData {
    public static final class Hour {
        public long time;
        public double temp;
        public String symbol;
        public double precip;
    }

    public static final class Day {
        public long date; // local midnight
        public double min;
        public double max;
        public String symbol;
    }

    public double lat;
    public double lon;
    public String city = "";
    public String provider = "";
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

    public final List<Hour> hours = new ArrayList<>();
    public final List<Day> days = new ArrayList<>();

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("lat", lat).put("lon", lon).put("city", city).put("provider", provider)
                .put("updated", updated).put("temp", temp).put("symbol", symbol)
                .put("windSpeed", windSpeed).put("windDir", windDir).put("humidity", humidity)
                .put("todayMin", todayMin).put("todayMax", todayMax)
                .put("sunrise", sunrise).put("sunset", sunset)
                .put("moonrise", moonrise).put("moonset", moonset);
        if (!Double.isNaN(feelsLike)) o.put("feelsLike", feelsLike);
        if (!Double.isNaN(precipNext)) o.put("precipNext", precipNext);
        JSONArray h = new JSONArray();
        for (Hour x : hours) {
            h.put(new JSONObject().put("t", x.time).put("temp", x.temp).put("s", x.symbol)
                    .put("p", x.precip));
        }
        o.put("hours", h);
        JSONArray d = new JSONArray();
        for (Day x : days) {
            d.put(new JSONObject().put("d", x.date).put("min", x.min).put("max", x.max)
                    .put("s", x.symbol));
        }
        o.put("days", d);
        return o;
    }

    public static WeatherData fromJson(JSONObject o) throws JSONException {
        WeatherData w = new WeatherData();
        w.lat = o.getDouble("lat");
        w.lon = o.getDouble("lon");
        w.city = o.optString("city");
        w.provider = o.optString("provider");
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
        JSONArray h = o.optJSONArray("hours");
        for (int i = 0; h != null && i < h.length(); i++) {
            JSONObject x = h.getJSONObject(i);
            Hour hr = new Hour();
            hr.time = x.getLong("t");
            hr.temp = x.getDouble("temp");
            hr.symbol = x.getString("s");
            hr.precip = x.optDouble("p");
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
            w.days.add(dy);
        }
        return w;
    }
}
