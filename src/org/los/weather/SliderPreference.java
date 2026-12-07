/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;
import android.content.res.TypedArray;
import android.preference.Preference;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** A percentage 0–100, saved as an int when the finger lifts. */
@SuppressWarnings("deprecation")
public class SliderPreference extends Preference {
    private int mValue;

    public SliderPreference(Context c, AttributeSet attrs) {
        super(c, attrs);
        // the row itself does nothing on tap; only the seek bar takes touches
        setSelectable(false);
    }

    @Override
    protected Object onGetDefaultValue(TypedArray a, int index) {
        return a.getInt(index, 0);
    }

    @Override
    protected void onSetInitialValue(boolean restore, Object def) {
        mValue = restore ? getPersistedInt(mValue) : (Integer) def;
    }

    @Override
    protected View onCreateView(ViewGroup parent) {
        View v = super.onCreateView(parent);
        // the seek bar under the title, in the widget frame that spans the row
        ViewGroup frame = v.findViewById(android.R.id.widget_frame);
        if (frame != null) frame.setVisibility(View.GONE);
        TextView summary = v.findViewById(android.R.id.summary);
        ViewGroup texts = (ViewGroup) summary.getParent();
        SeekBar bar = new SeekBar(getContext());
        bar.setId(R.id.slider);
        if (texts instanceof RelativeLayout) {
            // the title and the summary are stacked with rules: go below the summary
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.addRule(RelativeLayout.BELOW, android.R.id.summary);
            lp.addRule(RelativeLayout.ALIGN_PARENT_START);
            texts.addView(bar, lp);
        } else {
            texts.addView(bar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return v;
    }

    @Override
    protected void onBindView(View v) {
        super.onBindView(v);
        TextView summary = v.findViewById(android.R.id.summary);
        summary.setVisibility(View.VISIBLE);
        summary.setText(mValue + "%");
        SeekBar bar = v.findViewById(R.id.slider);
        bar.setMax(100);
        bar.setProgress(mValue);
        // the list must not take the drag over for scrolling
        bar.setOnTouchListener((sv, e) -> {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                sv.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        });
        bar.setEnabled(isEnabled());
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                summary.setText(p + "%");
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {}

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                int value = s.getProgress();
                if (value != mValue && callChangeListener(value)) {
                    mValue = value;
                    persistInt(value);
                }
            }
        });
    }
}
