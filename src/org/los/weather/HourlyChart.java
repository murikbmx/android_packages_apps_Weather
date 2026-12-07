/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * The temperature curve with its values over the hourly columns, and the precipitation as bars
 * at the bottom, with the probability where it is known.
 */
final class HourlyChart extends View {
    private final List<WeatherData.Hour> mHours = new ArrayList<>();
    private final int mColumn;
    private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mProb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final Context mContext;
    private final int mColor;

    HourlyChart(Context c, int columnPx, int color, int barColor) {
        super(c);
        mContext = c;
        mColumn = columnPx;
        mColor = color;
        mLine.setStyle(Paint.Style.STROKE);
        mLine.setStrokeWidth(dp(2));
        mLine.setStrokeCap(Paint.Cap.ROUND);
        mLine.setStrokeJoin(Paint.Join.ROUND);
        mLine.setColor(color);
        mDot.setColor(color);
        mText.setColor(color);
        mText.setTextAlign(Paint.Align.CENTER);
        mText.setTextSize(sp(16));
        mText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        mBar.setColor(barColor);
        mProb.setColor(barColor);
        mProb.setTextAlign(Paint.Align.CENTER);
        mProb.setTextSize(sp(11));
        mProb.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v,
                getResources().getDisplayMetrics());
    }

    /** whether there are bars / probabilities to leave room for at the bottom */
    private boolean mBars, mProbs;

    void setHours(List<WeatherData.Hour> hours) {
        mHours.clear();
        mHours.addAll(hours);
        mBars = false;
        mProbs = false;
        for (WeatherData.Hour h : hours) {
            if (h.precip / Math.max(1, h.step) > 0.05) mBars = true;
            if (!Double.isNaN(h.precipProb) && h.precipProb >= 10) mProbs = true;
        }
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(mColumn * mHours.size(), Math.round(dp(84 + (mBars ? 30 : 0) + (mProbs ? 18 : 0))));
    }

    @Override
    protected void onDraw(Canvas cv) {
        int n = mHours.size();
        if (n == 0) return;
        float labelH = sp(16) + dp(8);
        float barArea = mBars ? dp(30) : 0;
        float probH = mProbs ? sp(11) + dp(4) : 0;
        float top = labelH + dp(4);
        float bottom = getHeight() - barArea - probH - dp(6);
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (WeatherData.Hour h : mHours) {
            min = Math.min(min, h.temp);
            max = Math.max(max, h.temp);
        }
        double range = Math.max(max - min, 4);
        double mid = (max + min) / 2;
        float[] x = new float[n], y = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = (i + 0.5f) * mColumn;
            y[i] = (float) (bottom - (mHours.get(i).temp - (mid - range / 2)) / range
                    * (bottom - top));
        }

        // smooth curve through the points
        mPath.reset();
        mPath.moveTo(x[0], y[0]);
        for (int i = 1; i < n; i++) {
            float cx = (x[i - 1] + x[i]) / 2;
            mPath.cubicTo(cx, y[i - 1], cx, y[i], x[i], y[i]);
        }
        Path fill = new Path(mPath);
        fill.lineTo(x[n - 1], bottom + dp(6));
        fill.lineTo(x[0], bottom + dp(6));
        fill.close();
        int c0 = (mColor & 0x00FFFFFF) | 0x40000000;
        mFill.setShader(new LinearGradient(0, top, 0, bottom + dp(6), c0, mColor & 0x00FFFFFF,
                Shader.TileMode.CLAMP));
        cv.drawPath(fill, mFill);
        cv.drawPath(mPath, mLine);

        float base = getHeight() - dp(4);
        for (int i = 0; i < n; i++) {
            WeatherData.Hour h = mHours.get(i);
            cv.drawCircle(x[i], y[i], dp(3), mDot);
            cv.drawText(Format.temp(mContext, h.temp), x[i], y[i] - dp(9), mText);
            // precipitation per hour; bars full at 4 mm/h
            double perHour = h.precip / Math.max(1, h.step);
            if (perHour > 0.05) {
                float bh = (float) Math.min(1, perHour / 4) * (barArea - dp(4)) + dp(3);
                cv.drawRoundRect(x[i] - dp(9), base - bh, x[i] + dp(9), base, dp(3), dp(3), mBar);
            }
            if (!Double.isNaN(h.precipProb) && h.precipProb >= 10) {
                cv.drawText(Math.round(h.precipProb) + "%", x[i], base - barArea - dp(2), mProb);
            }
        }
    }
}
