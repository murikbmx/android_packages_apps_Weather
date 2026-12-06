/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Weather icons composed from the part_* vectors, and the moon by phase. */
final class Icons {
    private Icons() {}

    /** Texts and icons by the MET Norway symbol name, without _day/_night. */
    static String base(String symbol) {
        if (symbol == null) return "cloudy";
        int i = symbol.indexOf('_');
        return i < 0 ? symbol : symbol.substring(0, i);
    }

    static boolean night(String symbol) {
        return symbol != null && symbol.endsWith("_night");
    }

    static String condition(Context c, String symbol) {
        String b = base(symbol);
        int id = c.getResources().getIdentifier("cond_" + b, "string", c.getPackageName());
        return id != 0 ? c.getString(id) : c.getString(R.string.cond_cloudy);
    }

    private static final int SUN = 1, MOON = 2, CLOUD = 3, DARK_CLOUD = 4, SMALL_CLOUD = 5;

    /** Renders the icon into a bitmap of size px, with an optional soft shadow. */
    static Bitmap render(Context c, String symbol, int px, boolean shadow, boolean dayNight) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        int pad = shadow ? Math.round(px * 0.06f) : 0;
        cv.save();
        cv.translate(pad, pad);
        float s = (px - 2 * pad) / 100f;
        draw(c, cv, s, base(symbol), dayNight && night(symbol));
        cv.restore();
        return shadow ? withShadow(b, px) : b;
    }

    private static Bitmap withShadow(Bitmap src, int px) {
        Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint blur = new Paint();
        blur.setMaskFilter(new BlurMaskFilter(px * 0.035f, BlurMaskFilter.Blur.NORMAL));
        int[] offset = new int[2];
        Bitmap alpha = src.extractAlpha(blur, offset);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.argb(110, 0, 0, 0));
        cv.drawBitmap(alpha, offset[0], offset[1] + px * 0.025f, p);
        cv.drawBitmap(src, 0, 0, null);
        alpha.recycle();
        src.recycle();
        return out;
    }

    private static void part(Context c, Canvas cv, float s, int res,
            float x, float y, float size) {
        Drawable d = c.getDrawable(res);
        d.setBounds(Math.round(x * s), Math.round(y * s), Math.round((x + size) * s),
                Math.round((y + size) * s));
        d.draw(cv);
    }

    private static void sky(Context c, Canvas cv, float s, boolean night,
            float x, float y, float size) {
        part(c, cv, s, night ? R.drawable.part_moon : R.drawable.part_sun, x, y, size);
    }

    private static void drops(Context c, Canvas cv, float s, int n, boolean sleet) {
        float[][] pos = n >= 4 ? new float[][] {{24, 72}, {40, 80}, {56, 72}, {72, 80}}
                : n == 3 ? new float[][] {{28, 74}, {46, 80}, {64, 74}}
                : new float[][] {{34, 74}, {56, 78}};
        for (int i = 0; i < Math.min(n, pos.length); i++) {
            boolean flake = sleet && i % 2 == 1;
            part(c, cv, s, flake ? R.drawable.part_flake : R.drawable.part_drop,
                    pos[i][0], pos[i][1], flake ? 17 : 15);
        }
    }

    private static void flakes(Context c, Canvas cv, float s, int n) {
        float[][] pos = n >= 3 ? new float[][] {{24, 72}, {44, 80}, {64, 72}}
                : new float[][] {{32, 74}, {56, 78}};
        for (int i = 0; i < Math.min(n, pos.length); i++) {
            part(c, cv, s, R.drawable.part_flake, pos[i][0], pos[i][1], 18);
        }
    }

    private static void draw(Context c, Canvas cv, float s, String b, boolean night) {
        boolean showers = b.endsWith("showers");
        boolean thunder = b.contains("thunder");
        String w = b.replace("andthunder", "").replace("showers", "");
        switch (b) {
            case "clearsky":
                sky(c, cv, s, night, 8, 8, 84);
                return;
            case "fair":
                sky(c, cv, s, night, 4, 2, 72);
                part(c, cv, s, R.drawable.part_cloud, 40, 46, 56);
                return;
            case "partlycloudy":
                sky(c, cv, s, night, 2, 0, 64);
                part(c, cv, s, R.drawable.part_cloud, 14, 22, 86);
                return;
            case "cloudy":
                part(c, cv, s, R.drawable.part_cloud, 30, 0, 66);
                part(c, cv, s, R.drawable.part_cloud, 2, 22, 82);
                return;
            case "fog":
                part(c, cv, s, R.drawable.part_cloud, 14, -4, 72);
                part(c, cv, s, R.drawable.part_fog, 8, 40, 84);
                return;
        }
        // precipitation: a cloud (with the sun or moon behind for showers) and what falls
        float cloudY = 2;
        if (showers) {
            sky(c, cv, s, night, 0, 0, 56);
            part(c, cv, s, R.drawable.part_cloud, 16, 8, 78);
        } else {
            part(c, cv, s, thunder || w.startsWith("heavy")
                    ? R.drawable.part_cloud_dark : R.drawable.part_cloud, 34, -6, 56);
            part(c, cv, s, R.drawable.part_cloud, 6, cloudY, 82);
        }
        if (thunder) {
            part(c, cv, s, R.drawable.part_bolt, 38, 58, 34);
        }
        boolean heavy = w.startsWith("heavy"), light = w.startsWith("light");
        int n = heavy ? 4 : light ? 2 : 3;
        if (thunder) n = Math.min(n, 2);
        if (w.endsWith("snow")) {
            flakes(c, cv, s, n);
        } else if (w.endsWith("sleet")) {
            drops(c, cv, s, Math.max(n, 3), true);
        } else if (!thunder || w.endsWith("rain")) {
            drops(c, cv, s, n, false);
        }
    }

    /** The moon as seen with the given phase (0..360), craters included. */
    static Bitmap moon(int px, double phase, boolean shadow) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        float pad = shadow ? px * 0.06f : px * 0.02f;
        float r = px / 2f - pad;
        float cx = px / 2f, cy = px / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // the dark side, then the lit part on top
        p.setColor(0xFF8F8466);
        cv.drawCircle(cx, cy, r, p);
        Path lit = litPath(cx, cy, r, phase);
        p.setColor(0xFFEADBA8);
        cv.drawPath(lit, p);

        // craters, a bit darker than what is under them
        float[][] craters = {{-0.32f, -0.30f, 0.17f}, {0.28f, -0.10f, 0.12f},
                {-0.05f, 0.18f, 0.14f}, {0.30f, 0.38f, 0.09f}, {-0.38f, 0.28f, 0.08f},
                {0.05f, -0.50f, 0.07f}};
        p.setColor(0x33000000);
        for (float[] k : craters) cv.drawCircle(cx + k[0] * r, cy + k[1] * r, k[2] * r, p);

        // thin bright rim on the lit side
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * 0.04f);
        p.setColor(0x55FFFFFF);
        cv.save();
        cv.clipPath(lit);
        cv.drawCircle(cx, cy, r - r * 0.02f, p);
        cv.restore();
        return shadow ? withShadow(b, px) : b;
    }

    /** The lit part: a half disc and a half ellipse along the terminator. */
    private static Path litPath(float cx, float cy, float r, double phase) {
        double k = Math.cos(Math.toRadians(phase)); // 1 new, -1 full
        boolean waxing = phase < 180;
        Path path = new Path();
        RectF disc = new RectF(cx - r, cy - r, cx + r, cy + r);
        float ex = (float) Math.abs(k) * r;
        RectF ell = new RectF(cx - ex, cy - r, cx + ex, cy + r);
        // the lit limb: right half when waxing (northern hemisphere view)
        path.arcTo(disc, -90, waxing ? 180 : -180, true);
        // back along the terminator: bulging towards the lit side when gibbous
        boolean gibbous = k < 0;
        float sweep = (waxing ^ gibbous) ? -180 : 180;
        path.arcTo(ell, 90, sweep, false);
        path.close();
        return path;
    }
}
