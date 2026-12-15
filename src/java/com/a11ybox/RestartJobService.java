package com.a11ybox;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

public class RestartJobService extends JobService {

    private static final int JOB_ID = 7001;

    public static void schedule(Context c) {
        try {
            ComponentName cn = new ComponentName(c, RestartJobService.class);
            JobInfo.Builder b = new JobInfo.Builder(JOB_ID, cn)
                    .setMinimumLatency(1500)
                    .setOverrideDeadline(8000)
                    .setPersisted(true);
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js != null) js.schedule(b.build());
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        KeepAliveService.startNow(this);
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
