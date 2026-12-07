/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;
import android.preference.ListPreference;
import android.util.AttributeSet;
import android.widget.Toast;

/** Text colour list that only opens when the wallpaper colours are off. */
public class TextColorPreference extends ListPreference {
    public TextColorPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onClick() {
        if (Prefs.dynamicColors(getContext())) {
            Toast.makeText(getContext(), R.string.text_color_dynamic_on,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        super.onClick();
    }
}
