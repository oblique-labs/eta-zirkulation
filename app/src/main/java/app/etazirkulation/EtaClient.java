package app.etazirkulation;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Minimal client for the local ETAtouch REST interface (API 1.1 or later). */
class EtaClient {
    interface Opener { HttpURLConnection open(URL url) throws IOException; }

    static final String FWM = "/user/var/79/10531/";
    static final String PROGRAM_ACTIVE = "12175/0/1109";
    static final String PUMP = "0/11137/0";
    static final String PUMP_RUNTIME = "0/0/12174";
    static final String WATER_TEMP = "0/0/12291";
    static final String BUFFER_TEMP = "0/0/12243";
    static final String EMPTY = "00:00 - 00:00";

    private static final Pattern VALUE = Pattern.compile("<value\\b[^>]*\\bstrValue=\"([^\"]*)\"");
    private final String base;
    private final Opener opener;

    EtaClient(String host, Opener opener) {
        this.base = "http://" + (host.contains(":") ? host : host + ":8080");
        this.opener = opener;
    }

    /** Time slot 3 of a day; 1 = Monday ... 7 = Sunday. */
    static String slot3(int isoDay) { return "12175/0/" + (1084 + 4 * (isoDay - 1)); }

    static String format(int begin, int end) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d - %02d:%02d",
                begin / 4, begin % 4 * 15, end / 4, end % 4 * 15);
    }

    String read(String var) throws IOException {
        Matcher m = VALUE.matcher(request(var, null));
        if (!m.find()) throw new IOException("Unerwartete Antwort der Heizung");
        return m.group(1);
    }

    void writeSlot(String var, int begin, int end) throws IOException {
        String answer = request(var, "value=0&begin=" + begin + "&end=" + end);
        if (!answer.contains("<success")) throw new IOException("Heizung hat die Änderung abgelehnt");
    }

    private String request(String var, String body) throws IOException {
        HttpURLConnection c = opener.open(new URL(base + FWM + var));
        try {
            c.setConnectTimeout(5000);
            c.setReadTimeout(10000);
            c.setUseCaches(false);
            if (body != null) {
                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                c.setFixedLengthStreamingMode(b.length);
                c.getOutputStream().write(b);
            }
            if (c.getResponseCode() != 200) throw new IOException("Heizung antwortet mit Fehler " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }
}
