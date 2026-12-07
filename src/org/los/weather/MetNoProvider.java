/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** MET Norway Locationforecast 2.0 (complete). */
final class MetNoProvider {
    static final String ID = "metno";

    private MetNoProvider() {}

    static WeatherData fetch(double lat, double lon) throws IOException {
        String url = String.format(Locale.US,
                "https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=%.4f&lon=%.4f",
                lat, lon);
        try {
            return parse(Http.getJson(url), lat, lon);
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    private static String symbolOf(JSONObject period) {
        if (period == null) return null;
        JSONObject s = period.optJSONObject("summary");
        return s == null ? null : s.optString("symbol_code", null);
    }

    static WeatherData parse(JSONObject root, double lat, double lon) throws JSONException {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        long now = System.currentTimeMillis();
        JSONArray ts = root.getJSONObject("properties").getJSONArray("timeseries");

        WeatherData w = new WeatherData();
        w.lat = lat;
        w.lon = lon;
        w.provider = ID;
        w.updated = now;
        w.todayMin = Double.MAX_VALUE;
        w.todayMax = -Double.MAX_VALUE;

        Map<LocalDate, WeatherData.Day> days = new TreeMap<>();
        Map<LocalDate, Integer> daySymbolScore = new TreeMap<>();
        double precip24 = 0;
        boolean current = false;

        for (int i = 0; i < ts.length(); i++) {
            JSONObject e = ts.getJSONObject(i);
            long t = Instant.parse(e.getString("time")).toEpochMilli();
            JSONObject data = e.getJSONObject("data");
            JSONObject inst = data.getJSONObject("instant").getJSONObject("details");
            double temp = inst.getDouble("air_temperature");
            JSONObject n1 = data.optJSONObject("next_1_hours");
            JSONObject n6 = data.optJSONObject("next_6_hours");
            JSONObject n12 = data.optJSONObject("next_12_hours");
            ZonedDateTime local = Instant.ofEpochMilli(t).atZone(zone);
            LocalDate date = local.toLocalDate();

            // the entry covering "now": the last one not after now (first entry otherwise)
            if (t + 3600000L <= now) continue;
            if (!current) {
                current = true;
                w.temp = temp;
                w.windSpeed = inst.optDouble("wind_speed");
                w.windDir = inst.optDouble("wind_from_direction");
                w.humidity = inst.optDouble("relative_humidity");
                w.gust = inst.optDouble("wind_speed_of_gust", Double.NaN);
                w.pressure = inst.optDouble("air_pressure_at_sea_level", Double.NaN);
                w.dewPoint = inst.optDouble("dew_point_temperature", Double.NaN);
                w.uv = inst.optDouble("ultraviolet_index_clear_sky", Double.NaN);
                String s = symbolOf(n1);
                if (s == null) s = symbolOf(n6);
                if (s == null) s = symbolOf(n12);
                if (s != null) w.symbol = s;
            }

            // hourly while the source has 1 hour steps, then its 6 hour steps (for the days)
            WeatherData.Hour last = w.hours.isEmpty() ? null : w.hours.get(w.hours.size() - 1);
            if (n1 != null || (n6 != null && (last == null
                    || t >= last.time + last.step * 3600000L))) {
                JSONObject per = n1 != null ? n1 : n6;
                WeatherData.Hour h = new WeatherData.Hour();
                h.time = t;
                h.temp = temp;
                h.step = n1 != null ? 1 : 6;
                h.symbol = symbolOf(per);
                JSONObject det = per.optJSONObject("details");
                h.precip = det == null ? 0 : det.optDouble("precipitation_amount", 0);
                if (det != null && det.has("probability_of_precipitation")) {
                    h.precipProb = det.optDouble("probability_of_precipitation");
                }
                w.hours.add(h);
                if (t < now + 24 * 3600000L) precip24 += h.precip;
            }

            if (date.equals(today)) {
                w.todayMin = Math.min(w.todayMin, temp);
                w.todayMax = Math.max(w.todayMax, temp);
            } else if (date.isAfter(today) && days.size() <= 7) {
                WeatherData.Day d = days.get(date);
                if (d == null) {
                    if (days.size() == 7) continue;
                    d = new WeatherData.Day();
                    d.date = date.atStartOfDay(zone).toInstant().toEpochMilli();
                    d.min = Double.MAX_VALUE;
                    d.max = -Double.MAX_VALUE;
                    days.put(date, d);
                }
                d.min = Math.min(d.min, temp);
                d.max = Math.max(d.max, temp);
                if (n6 != null) {
                    JSONObject det = n6.optJSONObject("details");
                    if (det != null) {
                        if (det.has("air_temperature_min")) {
                            d.min = Math.min(d.min, det.getDouble("air_temperature_min"));
                        }
                        if (det.has("air_temperature_max")) {
                            d.max = Math.max(d.max, det.getDouble("air_temperature_max"));
                        }
                    }
                }
                // the day's symbol: the period closest to noon
                String s = symbolOf(n6) != null ? symbolOf(n6) : symbolOf(n12);
                if (s == null) s = symbolOf(n1);
                int score = Math.abs(local.getHour() - 12);
                Integer best = daySymbolScore.get(date);
                if (s != null && (best == null || score < best)) {
                    d.symbol = s;
                    daySymbolScore.put(date, score);
                }
            }
        }
        if (w.todayMin == Double.MAX_VALUE) {
            w.todayMin = w.todayMax = w.temp;
        }
        w.precipNext = precip24;
        for (WeatherData.Day d : days.values()) {
            if (d.symbol == null) d.symbol = "cloudy";
            w.days.add(d);
        }
        w.feelsLike = Astro.feelsLike(w.temp, w.windSpeed, w.humidity);
        return w;
    }
}
