package app.etazirkulation;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Plain Java helpers for the run time display. */
final class Countdown {
    private static final Pattern RUNTIME = Pattern.compile("(?:(\\d+)h)?\\s*(?:(\\d+)m)?\\s*(?:(\\d+)(?:[.,]\\d+)?s)?");

    /** Parses the heater's format, e.g. "3m  0,0s". Returns 0 if it is not understood. */
    static long parseMs(String s) {
        Matcher m = RUNTIME.matcher(s.trim());
        if (!m.matches()) return 0;
        return 1000 * (3600 * number(m.group(1)) + 60 * number(m.group(2)) + number(m.group(3)));
    }

    /** Rounds up, so the display reaches 0:00 only when the time is really over. */
    static String format(long ms) {
        long s = (ms + 999) / 1000;
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    private static long number(String s) { return s == null ? 0 : Long.parseLong(s); }
    private Countdown() {}
}
