package de.marween.clean;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import java.util.List;

/** Weekly check in the background (while charging). Never deletes anything – it only notifies. */
public class ScanJob extends JobService {
    static final int ID = 7;

    static void schedule(Context c, boolean on) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (!on) { js.cancel(ID); return; }
        if (js.getPendingJob(ID) != null) return;
        js.schedule(new JobInfo.Builder(ID, new ComponentName(c, ScanJob.class))
                .setPeriodic(7L * 24 * 60 * 60 * 1000)
                .setRequiresCharging(true)
                .setPersisted(true)
                .build());
    }

    @Override public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            Context c = getApplicationContext();
            Scanner.run(c, null);
            List<Img> all = Classifier.load(c);
            int n = 0; long bytes = 0;
            for (Img i : all) if (i.cat != Classifier.KEEP) { n++; bytes += i.size; }
            Notif.channels(c);
            Notif.result(c, n, bytes);
            jobFinished(p, false);
        }, "scanjob").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) {
        Scanner.cancel = true;
        return true;
    }
}
