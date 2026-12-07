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
            int id = params.getJobId();
            boolean ok = id == WeatherRepository.JOB_NOWCAST
                    ? WeatherRepository.updateNowcast(getApplicationContext())
                    : WeatherRepository.update(getApplicationContext());
            jobFinished(params, !ok && id == WeatherRepository.JOB_NOW);
        }, "WeatherUpdate");
        mThread.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
