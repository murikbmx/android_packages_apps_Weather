/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        // the lock screen and the notifications need the updates too, not only widgets:
        // schedule whenever the weather was ever shown (there is a cache)
        if (WeatherRepository.load(context) != null || WeatherWidgetProvider.hasWidgets(context)) {
            WeatherRepository.schedule(context);
            WeatherRepository.notifyChanged(context);
        }
    }
}
