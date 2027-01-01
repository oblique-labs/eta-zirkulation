package app.etazirkulation;

import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import java.time.LocalDateTime;

/** Keeps a run alive while the screen is off. */
public class RunService extends Service {
    static volatile boolean running;
    static volatile String message = "";
    /** Countdown of the current run; duration 0 means nothing to show. */
    static volatile long pumpStart, pumpDuration;
    private static volatile Circulation current;

    static void stopRun() { Circulation c = current; if (c != null) { message = "Wird beendet …"; c.cancel(); } }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, App.notification(this, "Wird gestartet …", true));
        if (running) return START_NOT_STICKY;
        pumpDuration = 0;
        running = true;
        show("Wird gestartet …");
        EtaClient eta = App.client(this);
        Circulation.Store store = App.store(this);
        Circulation run = new Circulation(eta, store, new Circulation.Progress() {
            public void show(String text) { RunService.this.show(text); }
            public void pumpStarted(long durationMs) { pumpStart = SystemClock.elapsedRealtime(); pumpDuration = durationMs; }
        });
        current = run;
        new Thread(() -> work(eta, store, run)).start();
        return START_NOT_STICKY;
    }

    private void work(EtaClient eta, Circulation.Store store, Circulation run) {
        PowerManager.WakeLock lock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "eta:run");
        lock.acquire(25 * 60_000);
        String result;
        try {
            try { result = run.run(LocalDateTime.now()); }
            catch (Exception e) { result = App.explain(e); }
            boolean cleared = false;
            for (int i = 0; i < 5 && !cleared; i++) {
                try { Circulation.cleanup(eta, store); cleared = true; }
                catch (Exception e) { try { Thread.sleep(3000); } catch (InterruptedException ignored) { } }
            }
            message = cleared ? result : result + "\n" + App.NOT_CLEARED;
            App.notify(this, message);
        } finally {
            pumpDuration = 0;
            current = null;
            running = false;
            lock.release();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }

    private void show(String text) {
        message = text;
        getSystemService(NotificationManager.class).notify(1, App.notification(this, text, true));
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
