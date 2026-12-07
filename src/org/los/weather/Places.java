/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The cities added on top of the main location (the device location or the chosen city, which
 * the widgets and the lock screen show). Each has its own cached weather.
 */
final class Places {
    static final class City {
        final String name;
        final double lat, lon;

        City(String name, double lat, double lon) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
        }

        /** Stable while the city is in the list: its cache file name. */
        String key() {
            return String.format(Locale.US, "%.3f_%.3f", lat, lon);
        }
    }

    private Places() {}

    static List<City> list(Context c) {
        List<City> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Prefs.str(c, Prefs.CITIES, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new City(o.getString("name"), o.getDouble("lat"), o.getDouble("lon")));
            }
        } catch (JSONException e) {
            // keep what could be read
        }
        return out;
    }

    private static void save(Context c, List<City> cities) {
        JSONArray a = new JSONArray();
        try {
            for (City x : cities) {
                a.put(new JSONObject().put("name", x.name).put("lat", x.lat).put("lon", x.lon));
            }
        } catch (JSONException e) {
            return;
        }
        Prefs.get(c).edit().putString(Prefs.CITIES, a.toString()).apply();
    }

    /** false when a city that close is already in the list */
    static boolean add(Context c, String name, double lat, double lon) {
        List<City> l = list(c);
        for (City x : l) {
            if (Locator.distanceKm(x.lat, x.lon, lat, lon) < 3) return false;
        }
        l.add(new City(name, lat, lon));
        save(c, l);
        return true;
    }

    static void remove(Context c, String key) {
        List<City> l = list(c);
        l.removeIf(x -> x.key().equals(key));
        save(c, l);
        WeatherRepository.deleteCity(c, key);
    }
}
