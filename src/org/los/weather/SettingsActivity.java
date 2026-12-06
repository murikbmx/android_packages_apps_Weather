/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;

public class SettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // added from the widget picker: the widget is fine with the defaults
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID);
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
        }
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        Insets.apply(this, true);
        if (savedInstanceState == null) {
            getFragmentManager().beginTransaction()
                    .replace(android.R.id.content, new Fragment()).commit();
        }
    }

    @Override
    public boolean onNavigateUp() {
        finish();
        return true;
    }

    @SuppressWarnings("deprecation")
    public static class Fragment extends PreferenceFragment
            implements SharedPreferences.OnSharedPreferenceChangeListener {

        @Override
        public void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            getPreferenceManager().setSharedPreferencesName(
                    getActivity().getPackageName() + "_preferences");
            addPreferencesFromResource(R.xml.settings);
            findPreference(Prefs.CITY_PICK).setOnPreferenceClickListener(p -> {
                startActivity(new Intent(getActivity(), CitySearchActivity.class));
                return true;
            });
        }

        @Override
        public void onResume() {
            super.onResume();
            getPreferenceManager().getSharedPreferences()
                    .registerOnSharedPreferenceChangeListener(this);
            refreshSummaries();
        }

        @Override
        public void onPause() {
            getPreferenceManager().getSharedPreferences()
                    .unregisterOnSharedPreferenceChangeListener(this);
            super.onPause();
        }

        private void refreshSummaries() {
            boolean manual = Prefs.manualLocation(getActivity());
            Preference city = findPreference(Prefs.CITY_PICK);
            city.setEnabled(manual);
            String name = Prefs.str(getActivity(), Prefs.CITY_NAME, null);
            city.setSummary(name != null ? name : getString(R.string.city_not_set));
            findPreference(Prefs.TEXT_COLOR + "_list").setEnabled(
                    !Prefs.dynamicColors(getActivity()));
            String provider = Prefs.provider(getActivity());
            for (String id : new String[] {WeatherApiProvider.ID, OpenWeatherMapProvider.ID}) {
                Preference key = findPreference(Prefs.apiKeyPref(id));
                boolean set = !Prefs.str(getActivity(), Prefs.apiKeyPref(id), "").trim().isEmpty();
                key.setSummary(set ? R.string.key_set : R.string.key_not_set);
                key.setEnabled(id.equals(provider));
            }
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
            Activity a = getActivity();
            if (a == null || key == null) return;
            if (key.equals(Prefs.TEXT_COLOR + "_list")) {
                sp.edit().putInt(Prefs.TEXT_COLOR,
                        (int) Long.parseLong(sp.getString(key, "FFFFFFFF"), 16)).apply();
                return;
            }
            refreshSummaries();
            switch (key) {
                case Prefs.LOCATION_MODE:
                    if (!Prefs.manualLocation(a) && !Locator.hasPermission(a)) {
                        a.requestPermissions(new String[] {
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
                    } else if (!Prefs.manualLocation(a)) {
                        a.requestPermissions(new String[] {
                                Manifest.permission.ACCESS_BACKGROUND_LOCATION}, 2);
                    }
                    // fall through
                case Prefs.PROVIDER:
                case Prefs.CITY_NAME:
                case "api_key_" + WeatherApiProvider.ID:
                case "api_key_" + OpenWeatherMapProvider.ID:
                    WeatherRepository.updateAsync(a);
                    // fall through
                case Prefs.INTERVAL:
                case Prefs.WIFI_ONLY:
                    WeatherRepository.schedule(a);
                    break;
                default:
                    break;
            }
            WeatherRepository.notifyChanged(a);
        }
    }
}
