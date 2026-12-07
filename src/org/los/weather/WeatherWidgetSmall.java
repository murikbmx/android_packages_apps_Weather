/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.appwidget.AppWidgetManager;
import android.content.Context;

/** The 2x1 widget: icon, temperature, city. */
public class WeatherWidgetSmall extends WeatherWidgetProvider {
    @Override
    void render(Context c, AppWidgetManager m, int id) {
        updateCompact(c, m, id, false);
    }
}
