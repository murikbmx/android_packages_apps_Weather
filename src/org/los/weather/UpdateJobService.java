/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.los.weather;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class UpdateJobService extends JobService {
    private Thread mThread;

    @Override
    public boolean onStartJob(JobParameters params) {
        mThread = new Thread(() -> {
            boolean ok = WeatherRepository.update(getApplicationContext());
            jobFinished(params, !ok && params.getJobId() != 1);
        }, "WeatherUpdate");
        mThread.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
