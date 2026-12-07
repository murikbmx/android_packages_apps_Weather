/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Pick the city shown when the location is set by hand. */
public class CitySearchActivity extends Activity {
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();
    private final List<String[]> mResults = new ArrayList<>();
    private ArrayAdapter<String[]> mAdapter;
    private TextView mStatus;
    private int mQueryId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        int pad = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16,
                getResources().getDisplayMetrics()));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, 0);
        EditText query = new EditText(this);
        query.setHint(R.string.city_search_hint);
        query.setSingleLine(true);
        root.addView(query, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mStatus = new TextView(this);
        mStatus.setPadding(0, pad / 2, 0, pad / 2);
        root.addView(mStatus);
        ListView list = new ListView(this);
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Insets.apply(this, true);

        mAdapter = new ArrayAdapter<String[]>(this,
                android.R.layout.simple_list_item_2, android.R.id.text1, mResults) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                String[] r = getItem(position);
                ((TextView) v.findViewById(android.R.id.text1)).setText(r[0]);
                ((TextView) v.findViewById(android.R.id.text2)).setText(r[1]);
                return v;
            }
        };
        list.setAdapter(mAdapter);
        list.setOnItemClickListener((parent, view, position, id) -> pick(mResults.get(position)));

        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}

            @Override
            public void afterTextChanged(Editable s) {
                mHandler.removeCallbacksAndMessages(null);
                String q = s.toString().trim();
                if (q.length() < 2) return;
                mHandler.postDelayed(() -> search(q), 400);
            }
        });
        query.requestFocus();
    }

    private void search(String q) {
        int id = ++mQueryId;
        mStatus.setText(R.string.searching);
        mExecutor.execute(() -> {
            List<String[]> r;
            String error = null;
            try {
                r = Locator.search(q);
            } catch (IOException e) {
                r = new ArrayList<>();
                error = getString(R.string.error_update);
            }
            List<String[]> result = r;
            String err = error;
            mHandler.post(() -> {
                if (id != mQueryId || isDestroyed()) return;
                mResults.clear();
                mResults.addAll(result);
                mAdapter.notifyDataSetChanged();
                mStatus.setText(err != null ? err
                        : result.isEmpty() ? getString(R.string.nothing_found) : "");
            });
        });
    }

    static final String EXTRA_ADD = "add";

    private void pick(String[] r) {
        if (getIntent().getBooleanExtra(EXTRA_ADD, false)) {
            if (!Places.add(this, r[0], Double.parseDouble(r[2]), Double.parseDouble(r[3]))) {
                android.widget.Toast.makeText(this, R.string.city_exists,
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            WeatherRepository.updateAsync(this);
            finish();
            return;
        }
        Prefs.get(this).edit()
                .putString(Prefs.CITY_LAT, r[2])
                .putString(Prefs.CITY_LON, r[3])
                .putString(Prefs.LOCATION_MODE, "manual")
                .putString(Prefs.CITY_NAME, r[0])
                .apply();
        WeatherRepository.schedule(this);
        WeatherRepository.updateAsync(this);
        finish();
    }

    @Override
    public boolean onNavigateUp() {
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        mExecutor.shutdownNow();
        super.onDestroy();
    }
}
