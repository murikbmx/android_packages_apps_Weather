/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/**
 * A short scene over the forecast background that matches the weather: it fades in, plays for a
 * few seconds and fades out. Everything moves by the frame time, nothing is allocated per frame.
 */
public class WeatherAnimView extends View {
    static final int CLEAR = 0, PARTLY = 1, CLOUDY = 2, RAIN = 3, THUNDER = 4, SNOW = 5,
            SLEET = 6, FOG = 7;
    static final String[] NAMES = {
        "clear", "partly", "cloudy", "rain", "thunder", "snow", "sleet", "fog"};

    private static final float FADE_IN = 0.9f, HOLD = 2.6f, FADE_OUT = 1.3f;
    private static final float TOTAL = FADE_IN + HOLD + FADE_OUT;

    private final float mDp;
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mFog = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mCloud = new Path();
    private final Path mMoon = new Path();
    private final Path mBolt = new Path();
    private Shader mSunGlow, mMoonGlow, mBeamShade;
    private final Paint mBeam = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mBeamWide = new Path();
    private final Path mBeamNarrow = new Path();
    /** Directions of the sunbeams, degrees clockwise from the right. */
    private static final float[] BEAMS = {-6f, 9f, 22f, 36f, 50f, 64f, 79f, 94f};

    private int mKind = -1;
    /** Opacity of the last frame, and a quick fade out before the next scene. */
    private float mAlpha;
    private long mCutStart = -1;
    private float mCutFrom;
    private int mNextKind = -1;
    private boolean mNextNight;
    private float mNextIntensity = 1f;
    private static final float CUT = 0.3f;
    private boolean mNight;
    private float mIntensity = 1f;
    private long mStart;
    private boolean mRunning;
    private int mW, mH;

    // particles: drops / flakes / stars
    private int mCount;
    private float[] mPx, mPy, mPs, mPv, mPh;
    // clouds
    private int mClouds;
    private float[] mCx, mCy, mCs, mCv, mCa;

    public WeatherAnimView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mDp = getResources().getDisplayMetrics().density;
        mLine.setStyle(Paint.Style.STROKE);
        mLine.setStrokeCap(Paint.Cap.ROUND);
        mLine.setColor(0xFFFFFFFF);
        mFill.setColor(0xFFFFFFFF);
        mGlow.setStyle(Paint.Style.FILL);
        buildCloudPath();
        setWillNotDraw(false);
        setVisibility(GONE);
    }

    /** The scene for a forecast symbol (met.no names: clearsky_day, lightrain, ...). */
    static int kindOf(String symbol) {
        String b = Icons.base(symbol);
        if (b.contains("thunder")) return THUNDER;
        if (b.contains("sleet")) return SLEET;
        if (b.contains("snow")) return SNOW;
        if (b.contains("rain") || b.contains("drizzle")) return RAIN;
        if (b.equals("fog")) return FOG;
        if (b.equals("cloudy")) return CLOUDY;
        if (b.equals("partlycloudy") || b.equals("fair")) return PARTLY;
        return CLEAR;
    }

    static float intensityOf(String symbol) {
        String b = Icons.base(symbol);
        if (b.startsWith("heavy")) return 1.7f;
        if (b.startsWith("light")) return 0.55f;
        return 1f;
    }

    void play(String symbol, boolean night) {
        play(kindOf(symbol), night, intensityOf(symbol));
    }

    void play(int kind, boolean night, float intensity) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        if (mRunning && mAlpha > 0f) {
            // another scene is on screen: let it fade away first, then start this one
            mNextKind = kind;
            mNextNight = night;
            mNextIntensity = intensity;
            cut();
            return;
        }
        start(kind, night, intensity);
    }

    /** Fades the scene on screen out quickly, if any. */
    void fadeOut() {
        if (!mRunning || mAlpha <= 0f) {
            stop();
            return;
        }
        mNextKind = -1;
        cut();
    }

    private void cut() {
        if (mCutStart < 0) {
            mCutStart = SystemClock.uptimeMillis();
            mCutFrom = mAlpha;
        }
        postInvalidateOnAnimation();
    }

    private void start(int kind, boolean night, float intensity) {
        mKind = kind;
        mNight = night;
        mIntensity = intensity;
        mStart = -1; // the clock starts with the first drawn frame
        mCutStart = -1;
        mAlpha = 0f;
        mRunning = true;
        if (mW > 0) setup();
        setVisibility(VISIBLE);
        postInvalidateOnAnimation();
    }

    void stop() {
        mRunning = false;
        mCutStart = -1;
        mAlpha = 0f;
        setVisibility(GONE);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        mW = w;
        mH = h;
        if (mRunning) setup();
    }

    private float dp(float v) {
        return v * mDp;
    }

    private void setup() {
        Random r = new Random(mKind * 31L + (mNight ? 7 : 0));
        int drops = 0, flakes = 0, stars = 0;
        switch (mKind) {
            case CLEAR:
            case PARTLY:
                if (mNight) stars = 55;
                break;
            case RAIN:
                drops = Math.round(90 * mIntensity);
                break;
            case THUNDER:
                drops = Math.round(130 * mIntensity);
                break;
            case SNOW:
                flakes = Math.round(80 * mIntensity);
                break;
            case SLEET:
                drops = 45;
                flakes = 40;
                break;
            default:
                break;
        }
        mCount = drops + flakes + stars;
        mPx = new float[mCount];
        mPy = new float[mCount];
        mPs = new float[mCount];
        mPv = new float[mCount];
        mPh = new float[mCount];
        for (int i = 0; i < mCount; i++) {
            mPx[i] = r.nextFloat() * mW;
            mPh[i] = r.nextFloat() * 6.2832f;
            if (i < drops) {
                mPy[i] = r.nextFloat() * (mH + dp(60)) - dp(60);
                mPs[i] = dp(14 + r.nextFloat() * 14);           // length
                mPv[i] = dp(900 + r.nextFloat() * 500);         // speed, px/s
            } else if (i < drops + flakes) {
                mPy[i] = r.nextFloat() * (mH + dp(20)) - dp(20);
                mPs[i] = dp(1.6f + r.nextFloat() * 2.6f);       // radius
                mPv[i] = dp(45 + r.nextFloat() * 55);
                // marker: flakes have negative phase speed sign
                mPh[i] = -1f - mPh[i];
            } else {
                mPy[i] = r.nextFloat() * mH * 0.55f;
                mPs[i] = dp(0.8f + r.nextFloat() * 1.4f);
                mPv[i] = 1.2f + r.nextFloat() * 2.2f;           // twinkle rate
            }
        }
        mClouds = 0;
        switch (mKind) {
            case PARTLY:
                mClouds = 3;
                break;
            case CLOUDY:
                mClouds = 6;
                break;
            case RAIN:
            case SNOW:
            case SLEET:
                mClouds = 4;
                break;
            case THUNDER:
                mClouds = 5;
                break;
            default:
                break;
        }
        mCx = new float[mClouds];
        mCy = new float[mClouds];
        mCs = new float[mClouds];
        mCv = new float[mClouds];
        mCa = new float[mClouds];
        for (int i = 0; i < mClouds; i++) {
            mCs[i] = dp(1.1f + r.nextFloat() * 0.9f);           // scale of a 100-unit cloud
            mCx[i] = (i + 0.5f) / mClouds * (mW + mCs[i] * 60) - mCs[i] * 80
                    + (r.nextFloat() - 0.5f) * dp(40);
            // the whole cloud (57 units high) stays below the top of the view
            mCy[i] = 57 * mCs[i] + dp(24) + r.nextFloat() * mH * 0.2f;
            mCv[i] = dp(10 + r.nextFloat() * 16) * (mCs[i] / dp(1.5f));
            // see-through enough to keep the white text over them readable
            mCa[i] = 0.4f + r.nextFloat() * 0.25f;
        }
        float sr = dp(30), mr = dp(26);
        mSunGlow = new RadialGradient(0, 0, sr * 4f,
                new int[] {0x66FFE9A8, 0x22FFD780, 0x00FFD780}, new float[] {0f, 0.45f, 1f},
                Shader.TileMode.CLAMP);
        mMoonGlow = new RadialGradient(0, 0, mr * 3f,
                new int[] {0x40DDE6FF, 0x00DDE6FF}, null, Shader.TileMode.CLAMP);
        float len = (float) Math.hypot(mW, mH);
        mBeamShade = new RadialGradient(0, 0, len,
                new int[] {0x55FFF3C4, 0x26FFF3C4, 0x00FFF3C4}, new float[] {0f, 0.4f, 1f},
                Shader.TileMode.CLAMP);
        wedge(mBeamWide, len, 3.2f);
        wedge(mBeamNarrow, len, 1.6f);
        mMoon.reset();
        mMoon.addCircle(0, 0, mr, Path.Direction.CW);
        Path cut = new Path();
        cut.addCircle(mr * 0.55f, -mr * 0.3f, mr * 0.85f, Path.Direction.CW);
        mMoon.op(cut, Path.Op.DIFFERENCE);
        mFog.setShader(new LinearGradient(0, -dp(60), 0, dp(60),
                new int[] {0x00FFFFFF, 0xFFFFFFFF, 0x00FFFFFF}, null,
                Shader.TileMode.CLAMP));
    }

    /** A beam from the origin along +x, half width given in degrees. */
    private static void wedge(Path p, float len, float half) {
        double h = Math.toRadians(half);
        p.reset();
        p.moveTo(0, 0);
        p.lineTo(len * (float) Math.cos(h), -len * (float) Math.sin(h));
        p.lineTo(len * (float) Math.cos(h), len * (float) Math.sin(h));
        p.close();
    }

    /** A cloud 100 units wide, 46 high, its base at y = 0. */
    private void buildCloudPath() {
        mCloud.reset();
        mCloud.addCircle(30, -20, 20, Path.Direction.CW);
        mCloud.addCircle(55, -30, 27, Path.Direction.CW);
        mCloud.addCircle(78, -17, 17, Path.Direction.CW);
        mCloud.addRoundRect(8, -20, 94, 0, 10, 10, Path.Direction.CW);
        mCloud.setFillType(Path.FillType.WINDING);
    }

    private static float smooth(float x) {
        x = Math.max(0f, Math.min(1f, x));
        return x * x * (3 - 2 * x);
    }

    @Override
    protected void onDraw(Canvas cv) {
        if (!mRunning || mW == 0) return;
        long now = SystemClock.uptimeMillis();
        if (mStart < 0) mStart = now;
        float t = (now - mStart) / 1000f;
        if (t >= TOTAL) {
            stop();
            return;
        }
        float a = t < FADE_IN ? smooth(t / FADE_IN)
                : t > FADE_IN + HOLD ? 1f - smooth((t - FADE_IN - HOLD) / FADE_OUT) : 1f;
        if (mCutStart >= 0) {
            float c = (now - mCutStart) / 1000f / CUT;
            if (c >= 1f) {
                if (mNextKind >= 0) {
                    start(mNextKind, mNextNight, mNextIntensity);
                } else {
                    stop();
                }
                return;
            }
            a = Math.min(a, mCutFrom * (1f - smooth(c)));
        }
        mAlpha = a;

        switch (mKind) {
            case CLEAR:
                if (mNight) {
                    drawStars(cv, t, a);
                    drawMoon(cv, t, a);
                } else {
                    drawSun(cv, t, a);
                }
                break;
            case PARTLY:
                if (mNight) {
                    drawStars(cv, t, a);
                    drawMoon(cv, t, a);
                } else {
                    drawSun(cv, t, a);
                }
                drawClouds(cv, t, a, 0xFFFFFFFF);
                break;
            case CLOUDY:
                drawClouds(cv, t, a, 0xFFE4E9F0);
                break;
            case RAIN:
                drawClouds(cv, t, a, 0xFFB8C2CE);
                drawParticles(cv, t, a);
                break;
            case THUNDER:
                drawFlash(cv, t, a);
                drawClouds(cv, t, a, 0xFF8E96A6);
                drawParticles(cv, t, a);
                break;
            case SNOW:
            case SLEET:
                drawClouds(cv, t, a, 0xFFDDE4EE);
                drawParticles(cv, t, a);
                break;
            case FOG:
                drawFog(cv, t, a);
                break;
            default:
                break;
        }
        postInvalidateOnAnimation();
    }

    private void drawSun(Canvas cv, float t, float a) {
        float cx = dp(54), cy = dp(62), r = dp(30);
        float pulse = 1f + 0.06f * (float) Math.sin(t * 1.9f);

        // long sunbeams fanning out over the screen, each breathing on its own
        mBeam.setShader(mBeamShade);
        cv.save();
        cv.translate(cx, cy);
        cv.rotate(-4f + 8f * smooth(t / TOTAL));
        for (int i = 0; i < BEAMS.length; i++) {
            float k = 0.55f + 0.45f * (float) Math.sin(t * 1.1f + i * 1.9f);
            mBeam.setAlpha(Math.round(255 * a * k));
            cv.save();
            cv.rotate(BEAMS[i]);
            cv.drawPath(i % 2 == 0 ? mBeamWide : mBeamNarrow, mBeam);
            cv.restore();
        }
        cv.restore();
        mGlow.setShader(mSunGlow);
        mGlow.setAlpha(Math.round(255 * a));
        cv.save();
        cv.translate(cx, cy);
        cv.scale(pulse, pulse);
        cv.drawCircle(0, 0, r * 4f, mGlow);
        cv.restore();

        mLine.setStrokeWidth(dp(3));
        mLine.setColor(0xFFFFE08A);
        mLine.setAlpha(Math.round(200 * a));
        cv.save();
        cv.rotate(t * 14f, cx, cy);
        for (int i = 0; i < 12; i++) {
            float len = dp(10) + dp(5) * (0.5f + 0.5f * (float) Math.sin(t * 2.4f + i));
            cv.drawLine(cx, cy - r - dp(8), cx, cy - r - dp(8) - len, mLine);
            cv.rotate(30f, cx, cy);
        }
        cv.restore();
        mFill.setColor(0xFFFFE7A0);
        mFill.setAlpha(Math.round(235 * a));
        cv.drawCircle(cx, cy, r, mFill);
    }

    private void drawMoon(Canvas cv, float t, float a) {
        float cx = dp(54), cy = dp(62), r = dp(26);
        float pulse = 1f + 0.05f * (float) Math.sin(t * 1.5f);
        mGlow.setShader(mMoonGlow);
        mGlow.setAlpha(Math.round(255 * a));
        cv.save();
        cv.translate(cx, cy);
        cv.scale(pulse, pulse);
        cv.drawCircle(0, 0, r * 3f, mGlow);
        cv.restore();
        mFill.setColor(0xFFF2F4FF);
        mFill.setAlpha(Math.round(235 * a));
        cv.save();
        cv.translate(cx, cy);
        cv.drawPath(mMoon, mFill);
        cv.restore();
    }

    private void drawStars(Canvas cv, float t, float a) {
        mFill.setColor(0xFFFFFFFF);
        for (int i = 0; i < mCount; i++) {
            float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(t * mPv[i] + mPh[i]));
            mFill.setAlpha(Math.round(255 * a * tw));
            cv.drawCircle(mPx[i], mPy[i], mPs[i], mFill);
        }
    }

    private void drawClouds(Canvas cv, float t, float a, int color) {
        for (int i = 0; i < mClouds; i++) {
            float w = 100 * mCs[i];
            float span = mW + w;
            float x = mCx[i] + mCv[i] * t;
            // wraps only while fully off screen, so no cloud ever pops in view
            x = ((x + w) % span + span) % span - w;
            mFill.setColor(color);
            mFill.setAlpha(Math.round(255 * a * mCa[i]));
            cv.save();
            cv.translate(x, mCy[i] + dp(4) * (float) Math.sin(t * 0.8f + i));
            cv.scale(mCs[i], mCs[i]);
            cv.drawPath(mCloud, mFill);
            cv.restore();
        }
    }

    private void drawParticles(Canvas cv, float t, float a) {
        float slant = 0.18f;
        mLine.setColor(0xFFCFE3FF);
        mLine.setStrokeWidth(dp(1.6f));
        mFill.setColor(0xFFFFFFFF);
        for (int i = 0; i < mCount; i++) {
            if (mPh[i] >= 0) { // drop
                float travel = mH + mPs[i] + dp(60);
                float y = ((mPy[i] + mPv[i] * t) % travel + travel) % travel - mPs[i] - dp(30);
                float x = mPx[i] - (y + dp(30)) * slant;
                mLine.setAlpha(Math.round(150 * a));
                cv.drawLine(x, y, x - mPs[i] * slant, y + mPs[i], mLine);
            } else { // flake
                float travel = mH + dp(30);
                float y = ((mPy[i] + mPv[i] * t) % travel + travel) % travel - dp(15);
                float ph = -1f - mPh[i];
                float x = mPx[i] + dp(14) * (float) Math.sin(t * 1.3f + ph);
                mFill.setAlpha(Math.round(220 * a));
                cv.drawCircle(x, y, mPs[i], mFill);
            }
        }
    }

    /** Two soft flashes with a bolt from the clouds. */
    private void drawFlash(Canvas cv, float t, float a) {
        float f = Math.max(flash(t, 1.35f), flash(t, 3.05f) * 0.8f);
        if (f <= 0f) return;
        cv.drawColor((Math.round(90 * f * a) << 24) | 0xFFFFFF);
        mBolt.reset();
        float x = mW * (t < 2.2f ? 0.32f : 0.66f), y = dp(95);
        mBolt.moveTo(x, y);
        mBolt.lineTo(x - dp(16), y + dp(70));
        mBolt.lineTo(x + dp(4), y + dp(66));
        mBolt.lineTo(x - dp(12), y + dp(150));
        mLine.setColor(0xFFFFF6C8);
        mLine.setStrokeWidth(dp(3));
        mLine.setAlpha(Math.round(255 * f * a));
        cv.drawPath(mBolt, mLine);
    }

    /** 0..1: a quick rise and a slower fall around time at. */
    private static float flash(float t, float at) {
        float d = t - at;
        if (d < 0 || d > 0.45f) return 0f;
        return d < 0.06f ? d / 0.06f : 1f - smooth((d - 0.06f) / 0.39f);
    }

    private void drawFog(Canvas cv, float t, float a) {
        for (int i = 0; i < 5; i++) {
            float y = mH * (0.18f + i * 0.17f);
            float dx = (i % 2 == 0 ? 1 : -1) * dp(22) * t;
            mFog.setAlpha(Math.round(255 * a * (0.16f + 0.04f * (i % 3))));
            cv.save();
            cv.translate(dx, y);
            cv.drawRect(-dp(200), -dp(60), mW + dp(200), dp(60), mFog);
            cv.restore();
        }
    }
}
