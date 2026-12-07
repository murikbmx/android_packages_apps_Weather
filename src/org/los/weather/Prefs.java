/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String PROVIDER = "provider";
    static final String LOCATION_MODE = "location_mode"; // gps | manual
    static final String CITY_NAME = "city_name";
    static final String CITY_LAT = "city_lat";
    static final String CITY_LON = "city_lon";
    static final String CITY_PICK = "city_pick";
    static final String INTERVAL = "update_interval"; // minutes
    static final String WIFI_ONLY = "wifi_only";
    static final String METRIC = "metric";
    static final String WIND_UNIT = "wind_unit"; // kmh | ms | mph
    static final String FEELS_LIKE = "show_feels_like";
    static final String TEMP_SYMBOL = "show_temp_symbol";
    static final String SHOW_LOCATION = "show_location";
    static final String SHOW_TIME = "show_time";
    static final String SHOW_MINMAX = "show_minmax";
    static final String SWAP_MINMAX = "swap_minmax";
    static final String DAY_NIGHT = "day_night_icons";
    static final String ICON_SHADOW = "icon_shadow";
    static final String SHOW_MOON = "show_moon";
    static final String FONT_SCALE = "font_scale"; // percent
    static final String DYNAMIC_COLORS = "dynamic_colors";
    static final String TEXT_COLOR = "text_color";
    static final String BG_OPACITY = "bg_opacity"; // percent
    static final String LOCKSCREEN = "lockscreen_weather";
    static final String LOCKSCREEN_CITY = "lockscreen_city";
    static final String LOCKSCREEN_ASTRO = "lockscreen_astro";
    static final String PRESSURE_UNIT = "pressure_unit"; // hpa | mmhg | inhg
    static final String NOTIFY_ALERTS = "notify_alerts";
    static final String NOTIFY_RAIN = "notify_rain";
    static final String ONGOING = "ongoing_notification";
    static final String WEATHER_BG = "weather_background";
    static final String WEATHER_ANIM = "weather_animation";
    static final String FALLBACK = "fallback_source";
    static final String CITIES = "cities"; // JSON array of {name, lat, lon}
    static final String CITY_ADD = "city_add";

    private Prefs() {}

    /** Preference key of the API key for a source that needs one. */
    static String apiKeyPref(String provider) {
        return "api_key_" + provider;
    }

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(c.getPackageName() + "_preferences", Context.MODE_PRIVATE);
    }

    static boolean bool(Context c, String key, boolean def) {
        return get(c).getBoolean(key, def);
    }

    static String str(Context c, String key, String def) {
        return get(c).getString(key, def);
    }

    static int integer(Context c, String key, int def) {
        try {
            return get(c).getInt(key, def);
        } catch (ClassCastException e) {
            return Integer.parseInt(get(c).getString(key, String.valueOf(def)));
        }
    }

    static String provider(Context c) { return str(c, PROVIDER, MetNoProvider.ID); }
    static boolean manualLocation(Context c) { return "manual".equals(str(c, LOCATION_MODE, "gps")); }
    static int intervalMinutes(Context c) { return Integer.parseInt(str(c, INTERVAL, "120")); }
    static boolean wifiOnly(Context c) { return bool(c, WIFI_ONLY, false); }
    static boolean metric(Context c) { return bool(c, METRIC, true); }
    static String windUnit(Context c) { return str(c, WIND_UNIT, "kmh"); }
    static boolean feelsLike(Context c) { return bool(c, FEELS_LIKE, true); }
    static boolean tempSymbol(Context c) { return bool(c, TEMP_SYMBOL, true); }
    static boolean showLocation(Context c) { return bool(c, SHOW_LOCATION, true); }
    static boolean showTime(Context c) { return bool(c, SHOW_TIME, true); }
    static boolean showMinMax(Context c) { return bool(c, SHOW_MINMAX, true); }
    static boolean swapMinMax(Context c) { return bool(c, SWAP_MINMAX, false); }
    static boolean dayNight(Context c) { return bool(c, DAY_NIGHT, true); }
    static boolean iconShadow(Context c) { return bool(c, ICON_SHADOW, true); }
    static boolean showMoon(Context c) { return bool(c, SHOW_MOON, true); }
    static int fontScale(Context c) { return Integer.parseInt(str(c, FONT_SCALE + "_list", "100")); }
    static boolean dynamicColors(Context c) { return bool(c, DYNAMIC_COLORS, true); }
    static int textColor(Context c) { return integer(c, TEXT_COLOR, 0xFFFFFFFF); }
    static String pressureUnit(Context c) {
        String def = "ru".equals(java.util.Locale.getDefault().getLanguage()) ? "mmhg"
                : "US".equals(java.util.Locale.getDefault().getCountry()) ? "inhg" : "hpa";
        return str(c, PRESSURE_UNIT, def);
    }
    static boolean notifyAlerts(Context c) { return bool(c, NOTIFY_ALERTS, true); }
    static boolean notifyRain(Context c) { return bool(c, NOTIFY_RAIN, true); }
    static boolean ongoing(Context c) { return bool(c, ONGOING, false); }
    static boolean weatherBackground(Context c) { return bool(c, WEATHER_BG, true); }
    static boolean weatherAnimation(Context c) { return bool(c, WEATHER_ANIM, true); }
    static boolean fallback(Context c) { return bool(c, FALLBACK, true); }
    static boolean lockscreenAstro(Context c) { return bool(c, LOCKSCREEN_ASTRO, false); }
    /** The old setting was a list of 0/25/50/75 */
    static int bgOpacity(Context c) {
        SharedPreferences p = get(c);
        if (!p.contains(BG_OPACITY) && p.contains(BG_OPACITY + "_list")) {
            int old = Integer.parseInt(p.getString(BG_OPACITY + "_list", "0"));
            p.edit().putInt(BG_OPACITY, old).remove(BG_OPACITY + "_list").apply();
        }
        return p.getInt(BG_OPACITY, 0);
    }
}
