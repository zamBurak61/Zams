package com.zamburak.zams;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Runs about every 15 minutes in the background to keep the widgets fresh. */
public class SyncJob extends JobService {
    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try { Updater.refresh(getApplicationContext()); }
            finally { jobFinished(params, false); }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) { return true; }
}
