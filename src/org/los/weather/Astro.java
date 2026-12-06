/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

/** Moon position (after Meeus), and the feels-like temperature. */
final class Astro {
    private Astro() {}

    private static double norm(double deg) {
        deg %= 360;
        return deg < 0 ? deg + 360 : deg;
    }

    /** Julian centuries since J2000.0 */
    private static double centuries(long millis) {
        return (millis / 86400000.0 + 2440587.5 - 2451545.0) / 36525.0;
    }

    // Meeus, Astronomical Algorithms ch. 47: the largest periodic terms of the moon's
    // longitude (1e-6 degrees) and distance (1e-3 km): D, M, M', F, sum l, sum r
    private static final int[][] TERMS = {
            {0, 0, 1, 0, 6288774, -20905355}, {2, 0, -1, 0, 1274027, -3699111},
            {2, 0, 0, 0, 658314, -2955968}, {0, 0, 2, 0, 213618, -569925},
            {0, 1, 0, 0, -185116, 48888}, {0, 0, 0, 2, -114332, -3149},
            {2, 0, -2, 0, 58793, 246158}, {2, -1, -1, 0, 57066, -152138},
            {2, 0, 1, 0, 53322, -170733}, {2, -1, 0, 0, 45758, -204586},
            {0, 1, -1, 0, -40923, -129620}, {1, 0, 0, 0, -34720, 108743},
            {0, 1, 1, 0, -30383, 104755}, {2, 0, 0, -2, 15327, 10321},
            {0, 0, 1, 2, -12528, 0}, {0, 0, 1, -2, 10980, 79661},
            {4, 0, -1, 0, 10675, -34782}, {0, 0, 3, 0, 10034, -23210},
            {4, 0, -2, 0, 8548, -21636}, {2, 1, -1, 0, -7888, 24208},
            {2, 1, 0, 0, -6766, 30824}, {1, 0, -1, 0, -5163, -8379},
            {1, 1, 0, 0, 4987, -16675}, {2, -1, 1, 0, 4036, -12831},
            {2, 0, 2, 0, 3994, -10445}, {4, 0, 0, 0, 3861, -11650},
            {2, 0, -3, 0, 3665, 14403}, {0, 1, -2, 0, -2689, -7003},
    };

    /** {moon longitude, sun longitude, distance km} */
    private static double[] moonSun(long millis) {
        double t = centuries(millis);
        double lp = norm(218.3164477 + 481267.88123421 * t);
        double d = norm(297.8501921 + 445267.1114034 * t);
        double m = norm(357.5291092 + 35999.0502909 * t);
        double mp = norm(134.9633964 + 477198.8675055 * t);
        double f = norm(93.2720950 + 483202.0175233 * t);
        double e = 1 - 0.002516 * t;
        double sl = 0, sr = 0;
        for (int[] k : TERMS) {
            double arg = Math.toRadians(k[0] * d + k[1] * m + k[2] * mp + k[3] * f);
            double ef = Math.pow(e, Math.abs(k[1]));
            sl += k[4] * ef * Math.sin(arg);
            sr += k[5] * ef * Math.cos(arg);
        }
        double mr = Math.toRadians(m);
        double sun = norm(280.46646 + 36000.76983 * t)
                + (1.914602 - 0.004817 * t) * Math.sin(mr) + 0.019993 * Math.sin(2 * mr)
                + 0.000289 * Math.sin(3 * mr);
        return new double[] {norm(lp + sl / 1e6), norm(sun), 385000.56 + sr / 1000};
    }

    /** Moon phase angle 0..360 (elongation): 0 new, 90 first quarter, 180 full. */
    static double phase(long millis) {
        double[] ms = moonSun(millis);
        return norm(ms[0] - ms[1]);
    }

    /** Illuminated fraction 0..1 */
    static double illumination(long millis) {
        return (1 - Math.cos(Math.toRadians(phase(millis)))) / 2;
    }

    /** Earth–moon distance in km */
    static double distanceKm(long millis) {
        return moonSun(millis)[2];
    }

    /** Apparent angular diameter in degrees */
    static double angularDiameter(long millis) {
        return Math.toDegrees(2 * Math.atan(1737.4 / distanceKm(millis)));
    }

    /** Index into the phase names: 0 new .. 7 waning crescent */
    static int phaseIndex(double phase) {
        if (phase < 6 || phase >= 354) return 0;
        if (phase < 84) return 1;
        if (phase < 96) return 2;
        if (phase < 174) return 3;
        if (phase < 186) return 4;
        if (phase < 264) return 5;
        if (phase < 276) return 6;
        return 7;
    }

    /**
     * Feels-like (apparent) temperature: wind chill when cold and windy, heat index when
     * hot, otherwise Steadman's apparent temperature.
     */
    static double feelsLike(double tempC, double windMs, double humidity) {
        double kmh = windMs * 3.6;
        if (tempC <= 10 && kmh > 4.8) {
            double v = Math.pow(kmh, 0.16);
            return 13.12 + 0.6215 * tempC - 11.37 * v + 0.3965 * tempC * v;
        }
        if (tempC >= 27 && humidity >= 40) {
            double t = tempC * 9 / 5 + 32, rh = humidity;
            double hi = -42.379 + 2.04901523 * t + 10.14333127 * rh - 0.22475541 * t * rh
                    - 6.83783e-3 * t * t - 5.481717e-2 * rh * rh + 1.22874e-3 * t * t * rh
                    + 8.5282e-4 * t * rh * rh - 1.99e-6 * t * t * rh * rh;
            return (hi - 32) * 5 / 9;
        }
        double e = humidity / 100 * 6.105 * Math.exp(17.27 * tempC / (237.7 + tempC));
        return tempC + 0.33 * e - 0.70 * windMs - 4.00;
    }
}
