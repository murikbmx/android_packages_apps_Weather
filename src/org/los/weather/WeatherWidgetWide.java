/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.appwidget.AppWidgetManager;
import android.content.Context;

/** The 4x1 widget: icon, temperature, city, condition, min/max. */
public class WeatherWidgetWide extends WeatherWidgetProvider {
    @Override
    void render(Context c, AppWidgetManager m, int id) {
        updateCompact(c, m, id, true);
    }
}
