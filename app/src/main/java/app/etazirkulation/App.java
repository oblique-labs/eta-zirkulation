package app.etazirkulation;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import java.net.HttpURLConnection;

/** Shared Android helpers. */
final class App {
    static final String DEFAULT_HOST = "192.168.178.21";
    private static final int JOB = 1;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("eta", Context.MODE_PRIVATE); }
    static String host(Context c) { return prefs(c).getString("host", DEFAULT_HOST); }

    static EtaClient client(Context c) {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        return new EtaClient(host(c), url -> {
            Network n = lan(cm);
            return (HttpURLConnection) (n == null ? url.openConnection() : n.openConnection(url));
        });
    }

    /** Uses Wi-Fi even if Android prefers mobile data; an active VPN keeps priority. */
    private static Network lan(ConnectivityManager cm) {
        NetworkCapabilities active = cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (active != null && active.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return null;
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities k = cm.getNetworkCapabilities(n);
            if (k != null && k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    && !k.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return n;
        }
        return null;
    }

    static Circulation.Store store(Context c) {
        SharedPreferences p = prefs(c);
        return new Circulation.Store() {
            public void save(String var, String written) {
                p.edit().putString("var", var).putString("written", written).commit();
                scheduleCleanup(c);
            }
            public String var() { return p.getString("var", null); }
            public String written() { return p.getString("written", null); }
            public void clear() {
                p.edit().remove("var").remove("written").commit();
                c.getSystemService(JobScheduler.class).cancel(JOB);
            }
        };
    }

    /** Safety net that survives a killed app and a reboot. */
    private static void scheduleCleanup(Context c) {
        c.getSystemService(JobScheduler.class).schedule(
                new JobInfo.Builder(JOB, new ComponentName(c, CleanupJob.class))
                        .setMinimumLatency(25 * 60_000)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setBackoffCriteria(10 * 60_000, JobInfo.BACKOFF_POLICY_LINEAR)
                        .setPersisted(true).build());
    }

    static Notification notification(Context c, String text, boolean ongoing) {
        long left = ongoing ? RunService.pumpDuration - (SystemClock.elapsedRealtime() - RunService.pumpStart) : 0;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("run", "Zirkulation", NotificationManager.IMPORTANCE_LOW));
        Notification.Builder b = new Notification.Builder(c, "run").setSmallIcon(R.drawable.ic_drop)
                .setContentTitle("Zirkulation").setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(ongoing).setAutoCancel(!ongoing)
                .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        if (RunService.pumpDuration > 0 && left > 0)
            b.setWhen(System.currentTimeMillis() + left).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true);
        return b.build();
    }

    static void notify(Context c, String text) {
        c.getSystemService(NotificationManager.class).notify(2, notification(c, text, false));
    }

    static String explain(Exception e) {
        if (e instanceof java.net.ConnectException || e instanceof java.net.SocketTimeoutException
                || e instanceof java.net.NoRouteToHostException || e instanceof java.net.SocketException)
            return "Heizung nicht erreichbar. Bist du im WLAN zu Hause?";
        return e.getMessage() == null ? "Unbekannter Fehler" : e.getMessage();
    }

    static final String NOT_CLEARED = "Das Zeitfenster ist noch nicht gelöscht. Die App versucht es weiter, sobald die Heizung erreichbar ist.";
    private App() {}
}
