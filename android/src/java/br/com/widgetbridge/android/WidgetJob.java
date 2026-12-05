package br.com.widgetbridge.android;

import android.app.job.JobParameters;
import android.app.job.JobService;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

public final class WidgetJob extends JobService {
    private final ExecutorService network=Executors.newSingleThreadExecutor();
    private Future<?> job;
    @Override public boolean onStartJob(JobParameters params) {
        job=network.submit(() -> {
            if(WidgetSync.paired(this)) WidgetSync.fetch(this);
            if(!Thread.currentThread().isInterrupted()) jobFinished(params,false);
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        if(job!=null) job.cancel(true);
        return false;
    }
    @Override public void onDestroy() { network.shutdownNow(); super.onDestroy(); }
}
