package app.etazirkulation;

import java.io.IOException;
import java.time.LocalDateTime;

/** One circulation run: borrow the empty slot 3, watch the pump, empty the slot again. */
class Circulation {
    /** Remembers which slot we wrote, so it can be cleared even after a crash or reboot. */
    interface Store {
        void save(String var, String written);
        String var();
        String written();
        void clear();
    }
    interface Progress {
        void show(String message);
        /** durationMs is the configured pump run time, 0 if unknown. */
        default void pumpStarted(long durationMs) { }
    }

    private final EtaClient eta;
    private final Store store;
    private final Progress progress;
    private final long pollMs, startTimeoutMs, maxRunMs;
    private boolean cancelled;

    Circulation(EtaClient eta, Store store, Progress progress) { this(eta, store, progress, 3000, 60_000, 20 * 60_000); }

    Circulation(EtaClient eta, Store store, Progress progress, long pollMs, long startTimeoutMs, long maxRunMs) {
        this.eta = eta; this.store = store; this.progress = progress;
        this.pollMs = pollMs; this.startTimeoutMs = startTimeoutMs; this.maxRunMs = maxRunMs;
    }

    synchronized void cancel() { cancelled = true; notifyAll(); }

    private synchronized boolean pause() throws InterruptedException {
        if (!cancelled) wait(pollMs);
        return cancelled;
    }

    /** Returns the closing message. The caller must still call {@link #cleanup}. */
    String run(LocalDateTime now) throws IOException, InterruptedException {
        cleanup(eta, store);
        String var = EtaClient.slot3(now.getDayOfWeek().getValue());
        String current = eta.read(var);
        if (!EtaClient.EMPTY.equals(current))
            return "Zeitfenster 3 ist heute belegt (" + current + "). Nichts geändert.";
        if ("Ein".equals(eta.read(EtaClient.PROGRAM_ACTIVE)))
            return "Gerade läuft schon eine feste Zirkulationszeit. Nichts geändert.";

        long runtime = Countdown.parseMs(eta.read(EtaClient.PUMP_RUNTIME));
        int begin = (now.getHour() * 60 + now.getMinute()) / 15;
        int end = Math.min(begin + 2, 96);
        if (cancelled()) return "Beendet.";
        store.save(var, EtaClient.format(begin, end)); // before writing: a lost reply must still be cleaned up
        eta.writeSlot(var, begin, end);
        progress.show("Zeitfenster gesetzt, warte auf die Pumpe …");

        long start = System.nanoTime();
        boolean ran = false;
        int errors = 0;
        while (true) {
            long elapsed = (System.nanoTime() - start) / 1_000_000;
            try {
                boolean on = "Ein".equals(eta.read(EtaClient.PUMP));
                errors = 0;
                if (on && !ran) { ran = true; progress.pumpStarted(runtime); progress.show("Pumpe läuft. Gleich kannst du duschen."); }
                if (!on && ran) return "Fertig, du kannst duschen.";
            } catch (IOException e) {
                if (++errors >= 10) throw e;
            }
            if (!ran && elapsed > startTimeoutMs)
                return "Die Pumpe ist nicht angelaufen. Vielleicht ist die Leitung noch warm.";
            if (elapsed > maxRunMs) return "Beendet.";
            if (pause()) return "Beendet.";
        }
    }

    private synchronized boolean cancelled() { return cancelled; }

    /** Empties the slot only if it still holds exactly what we wrote. */
    static synchronized void cleanup(EtaClient eta, Store store) throws IOException {
        String var = store.var();
        if (var == null) return;
        if (eta.read(var).equals(store.written())) {
            eta.writeSlot(var, 0, 0);
            if (!EtaClient.EMPTY.equals(eta.read(var))) throw new IOException("Zeitfenster wurde nicht gelöscht");
        }
        store.clear();
    }
}
