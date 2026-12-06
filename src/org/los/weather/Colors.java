/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.Context;
import android.graphics.Color;

/** Text colours of the widget and the forecast card, from the wallpaper when dynamic. */
final class Colors {
    final int primary;
    final int accent;
    final int card;
    final int cardInner;

    private Colors(int primary, int accent, int card, int cardInner) {
        this.primary = primary;
        this.accent = accent;
        this.card = card;
        this.cardInner = cardInner;
    }

    static int blend(int a, int b, float f) {
        return Color.argb(
                Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * f),
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * f),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * f),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }

    static Colors widget(Context c) {
        if (Prefs.dynamicColors(c)) {
            return new Colors(c.getColor(android.R.color.system_neutral1_10),
                    c.getColor(android.R.color.system_accent1_100), 0, 0);
        }
        int t = Prefs.textColor(c);
        return new Colors(t, blend(t, 0xFF000000, 0.15f), 0, 0);
    }

    static Colors card(Context c) {
        int card = blend(c.getColor(android.R.color.system_accent1_800),
                c.getColor(android.R.color.system_neutral2_700), 0.55f);
        int inner = blend(card, 0xFFFFFFFF, 0.12f);
        return new Colors(0xFFFFFFFF, c.getColor(android.R.color.system_accent1_100),
                card, inner);
    }
}
