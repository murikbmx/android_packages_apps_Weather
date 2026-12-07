/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;

/** "Rain in 20 min", "Rain stops in 40 min", from the 15 minute precipitation. */
final class Nowcast {
    /** mm in 15 minutes that count as rain or snow */
    private static final double WET = 0.1;
    private static final double DRY = 0.05;
    private static final long MAX_AGE = 90 * 60000L;

    private Nowcast() {}

    static final class State {
        /** precipitation now */
        final boolean wet;
        /** minutes until it starts (dry) or stops (wet); -1: not within the next hours */
        final int minutes;
        final boolean snow;

        State(boolean wet, int minutes, boolean snow) {
            this.wet = wet;
            this.minutes = minutes;
            this.snow = snow;
        }
    }

    /** null without fresh data, or when it stays dry */
    static State state(WeatherData w) {
        long now = System.currentTimeMillis();
        if (w == null || w.minutely.isEmpty() || now - w.minutelyUpdated > MAX_AGE) return null;
        WeatherData.Minute first = null;
        for (WeatherData.Minute m : w.minutely) {
            if (m.time + 15 * 60000L > now) {
                first = m;
                break;
            }
        }
        if (first == null) return null;
        boolean wet = first.precip >= WET;
        boolean snow = first.snow > 0 || w.temp <= 0;
        for (WeatherData.Minute m : w.minutely) {
            if (m.time + 15 * 60000L <= now || m == first) continue;
            if (wet ? m.precip < DRY : m.precip >= WET) {
                if (!wet) snow = m.snow > 0 || w.temp <= 0;
                return new State(wet, roundTo5((m.time - now) / 60000L), snow);
            }
        }
        return wet ? new State(true, -1, snow) : null;
    }

    private static int roundTo5(long min) {
        return (int) Math.max(5, Math.round(min / 5.0) * 5);
    }

    /** The line in the forecast, or null */
    static String text(Context c, WeatherData w) {
        State s = state(w);
        if (s == null) return null;
        if (s.wet) {
            if (s.minutes < 0) {
                return c.getString(s.snow ? R.string.nowcast_snow_continues
                        : R.string.nowcast_rain_continues);
            }
            return c.getString(s.snow ? R.string.nowcast_snow_stops : R.string.nowcast_rain_stops,
                    s.minutes);
        }
        return c.getString(s.snow ? R.string.nowcast_snow_starts : R.string.nowcast_rain_starts,
                s.minutes);
    }
}
