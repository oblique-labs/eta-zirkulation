package app.etazirkulation;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Clears a slot that a run could not clear itself; Android retries until it works. */
public class CleanupJob extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        if (RunService.running) { jobFinished(params, true); return true; }
        new Thread(() -> {
            boolean retry = false;
            try {
                Circulation.Store store = App.store(this);
                if (store.var() != null) {
                    Circulation.cleanup(App.client(this), store);
                    App.notify(this, "Das Zeitfenster wurde nachträglich gelöscht.");
                }
            } catch (Exception e) {
                retry = true;
                App.notify(this, App.NOT_CLEARED);
            }
            jobFinished(params, retry);
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) { return true; }
}
