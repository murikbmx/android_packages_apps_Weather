/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Locale;

/** Open-Meteo forecast API (best model mix), non-commercial use. */
final class OpenMeteoProvider {
    static final String ID = "openmeteo";

    private OpenMeteoProvider() {}

    static WeatherData fetch(double lat, double lon) throws IOException {
        String url = String.format(Locale.US, "https://api.open-meteo.com/v1/forecast"
                + "?latitude=%.4f&longitude=%.4f"
                + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,"
                + "weather_code,wind_speed_10m,wind_direction_10m,is_day"
                + "&hourly=temperature_2m,weather_code,precipitation,is_day"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset"
                + "&wind_speed_unit=ms&timezone=auto&forecast_days=8&timeformat=unixtime",
                lat, lon);
        try {
            return parse(Http.getJson(url), lat, lon);
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** WMO weather code to the MET Norway symbol names used for icons and texts. */
    static String symbol(int code, boolean day) {
        String base;
        switch (code) {
            case 0: base = "clearsky"; break;
            case 1: base = "fair"; break;
            case 2: base = "partlycloudy"; break;
            case 3: return "cloudy";
            case 45: case 48: return "fog";
            case 51: case 53: case 61: return "lightrain";
            case 55: case 63: return "rain";
            case 65: return "heavyrain";
            case 56: case 57: return "lightsleet";
            case 66: case 67: return "sleet";
            case 71: return "lightsnow";
            case 73: case 77: return "snow";
            case 75: return "heavysnow";
            case 80: base = "lightrainshowers"; break;
            case 81: base = "rainshowers"; break;
            case 82: base = "heavyrainshowers"; break;
            case 85: base = "lightsnowshowers"; break;
            case 86: base = "heavysnowshowers"; break;
            case 95: return "rainandthunder";
            case 96: case 99: return "heavyrainandthunder";
            default: return "cloudy";
        }
        return base + (day ? "_day" : "_night");
    }

    static WeatherData parse(JSONObject root, double lat, double lon) throws JSONException {
        long now = System.currentTimeMillis();
        WeatherData w = new WeatherData();
        w.lat = lat;
        w.lon = lon;
        w.provider = ID;
        w.updated = now;

        JSONObject cur = root.getJSONObject("current");
        w.temp = cur.getDouble("temperature_2m");
        w.feelsLike = cur.optDouble("apparent_temperature", Double.NaN);
        w.humidity = cur.optDouble("relative_humidity_2m");
        w.windSpeed = cur.optDouble("wind_speed_10m");
        w.windDir = cur.optDouble("wind_direction_10m");
        w.symbol = symbol(cur.optInt("weather_code", 3), cur.optInt("is_day", 1) == 1);
        if (Double.isNaN(w.feelsLike)) {
            w.feelsLike = Astro.feelsLike(w.temp, w.windSpeed, w.humidity);
        }

        JSONObject hourly = root.getJSONObject("hourly");
        JSONArray ht = hourly.getJSONArray("time");
        JSONArray htemp = hourly.getJSONArray("temperature_2m");
        JSONArray hcode = hourly.getJSONArray("weather_code");
        JSONArray hprec = hourly.getJSONArray("precipitation");
        JSONArray hday = hourly.getJSONArray("is_day");
        double precip24 = 0;
        for (int i = 0; i < ht.length(); i++) {
            long t = ht.getLong(i) * 1000;
            if (t + 3600000L <= now) continue;
            WeatherData.Hour h = new WeatherData.Hour();
            h.time = t;
            h.temp = htemp.getDouble(i);
            h.symbol = symbol(hcode.optInt(i, 3), hday.optInt(i, 1) == 1);
            h.precip = hprec.optDouble(i, 0);
            h.code = hcode.optInt(i, -1);
            if (t < now + 24 * 3600000L) precip24 += h.precip;
            w.hours.add(h);
        }
        w.precipNext = precip24;

        JSONObject daily = root.getJSONObject("daily");
        JSONArray dt = daily.getJSONArray("time");
        JSONArray dcode = daily.getJSONArray("weather_code");
        JSONArray dmax = daily.getJSONArray("temperature_2m_max");
        JSONArray dmin = daily.getJSONArray("temperature_2m_min");
        JSONArray rise = daily.getJSONArray("sunrise");
        JSONArray set = daily.getJSONArray("sunset");
        for (int i = 0; i < dt.length(); i++) {
            if (i == 0) {
                w.todayMin = dmin.getDouble(0);
                w.todayMax = dmax.getDouble(0);
                w.sunrise = rise.getLong(0) * 1000;
                w.sunset = set.getLong(0) * 1000;
                continue;
            }
            if (w.days.size() == 7) break;
            WeatherData.Day d = new WeatherData.Day();
            d.date = dt.getLong(i) * 1000;
            d.min = dmin.getDouble(i);
            d.max = dmax.getDouble(i);
            d.symbol = symbol(dcode.optInt(i, 3), true);
            w.days.add(d);
        }
        return w;
    }
}
