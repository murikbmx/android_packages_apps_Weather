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

    /**
     * The forecast card by the weather: blue sky, grey clouds, dark rain, purple storms, cold
     * snow, deep blue nights. Dark enough for white text.
     */
    static int[] weatherGradient(String symbol, boolean night) {
        String b = Icons.base(symbol);
        if (b.contains("thunder")) return new int[] {0xFF2E2448, 0xFF4A3B6B};
        if (b.contains("snow") || b.contains("sleet")) {
            return night ? new int[] {0xFF263447, 0xFF3F5470} : new int[] {0xFF4A6684, 0xFF7590AD};
        }
        if (b.contains("rain")) {
            return night ? new int[] {0xFF1B2533, 0xFF2F3E52} : new int[] {0xFF2C3E55, 0xFF4A6079};
        }
        if (b.equals("fog")) return night ? new int[] {0xFF2A2F36, 0xFF444B54}
                : new int[] {0xFF56606B, 0xFF7C858F};
        if (b.equals("cloudy")) return night ? new int[] {0xFF1F2530, 0xFF363F4D}
                : new int[] {0xFF465261, 0xFF687585};
        if (b.equals("partlycloudy") || b.equals("fair")) {
            return night ? new int[] {0xFF16203A, 0xFF2D3B5E} : new int[] {0xFF33689A, 0xFF5F8DB8};
        }
        // clear sky
        return night ? new int[] {0xFF0F1833, 0xFF273661}
                : new int[] {0xFF2766AD, 0xFF5296D6};
    }

    static Colors card(Context c) {
        int card = blend(c.getColor(android.R.color.system_accent1_800),
                c.getColor(android.R.color.system_neutral2_700), 0.55f);
        int inner = blend(card, 0xFFFFFFFF, 0.12f);
        return new Colors(0xFFFFFFFF, c.getColor(android.R.color.system_accent1_100),
                card, inner);
    }
}
