/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.app.Activity;
import android.content.res.TypedArray;
import android.view.View;
import android.view.WindowInsets;

/** Activities are drawn edge to edge: keep the content off the bars and the keyboard. */
final class Insets {
    private Insets() {}

    static void apply(Activity a, boolean belowActionBar) {
        View content = a.findViewById(android.R.id.content);
        int actionBar = 0;
        if (belowActionBar && a.getActionBar() != null) {
            TypedArray t = a.obtainStyledAttributes(new int[] {android.R.attr.actionBarSize});
            actionBar = t.getDimensionPixelSize(0, 0);
            t.recycle();
        }
        int top = actionBar;
        content.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets bars = in.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
            android.graphics.Insets ime = in.getInsets(WindowInsets.Type.ime());
            v.setPadding(bars.left, bars.top + top, bars.right, Math.max(bars.bottom, ime.bottom));
            return WindowInsets.CONSUMED;
        });
        content.requestApplyInsets();
    }
}
