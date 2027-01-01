package app.etazirkulation;

import static org.junit.Assert.*;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.*;

/** Runs the real logic against a simulated heater. */
public class CirculationTest {
    static final LocalDateTime FRIDAY = LocalDateTime.of(2027, 1, 1, 21, 10);
    static final String FRI3 = "12175/0/1100";
    final Map<String, String> vars = new ConcurrentHashMap<>();
    final List<String> writes = Collections.synchronizedList(new ArrayList<>());
    volatile int pumpPolls, pumpOnPolls = 3;
    volatile boolean dropReply, rejectClear;
    HttpServer server; EtaClient eta; MemStore store = new MemStore();

    static class MemStore implements Circulation.Store {
        String var, written;
        public void save(String v, String w) { var = v; written = w; }
        public String var() { return var; }
        public String written() { return written; }
        public void clear() { var = written = null; }
    }

    @Before public void up() throws Exception {
        for (int d = 1; d <= 7; d++) vars.put(EtaClient.slot3(d), EtaClient.EMPTY);
        vars.put(EtaClient.PROGRAM_ACTIVE, "Aus");
        vars.put(EtaClient.PUMP_RUNTIME, "3m  0,0s");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", x -> {
            String v = x.getRequestURI().getPath().substring(EtaClient.FWM.length());
            String body = new String(x.getRequestBody().readAllBytes());
            String out;
            if (x.getRequestMethod().equals("POST")) {
                writes.add(v + " " + body);
                String[] p = body.split("[=&]");
                int b = Integer.parseInt(p[3]), e = Integer.parseInt(p[5]);
                if (rejectClear && e == 0) out = "<eta><error>no</error></eta>";
                else { vars.put(v, EtaClient.format(b, e)); out = "<eta><success uri=\"x\"/></eta>"; }
                if (dropReply) { dropReply = false; x.close(); return; }
            } else {
                String s = v.equals(EtaClient.PUMP) ? (pumpPolls++ < pumpOnPolls ? "Ein" : "Aus") : vars.get(v);
                out = "<eta><value uri=\"/user/var/x\" strValue=\"" + s + "\" unit=\"\">0</value></eta>";
            }
            byte[] r = out.getBytes();
            x.sendResponseHeaders(200, r.length); x.getResponseBody().write(r); x.close();
        });
        server.start();
        eta = new EtaClient("127.0.0.1:" + server.getAddress().getPort(), u -> (HttpURLConnection) u.openConnection());
    }
    @After public void down() { server.stop(0); }

    Circulation run(long max) { return new Circulation(eta, store, m -> { }, 10, 100, max); }

    @Test public void normalRunSetsAndClearsSlot() throws Exception {
        assertEquals("Fertig, du kannst duschen.", run(5000).run(FRIDAY));
        assertEquals("21:00 - 21:30", vars.get(FRI3));
        Circulation.cleanup(eta, store);
        assertEquals(EtaClient.EMPTY, vars.get(FRI3));
        assertEquals(List.of(FRI3 + " value=0&begin=84&end=86", FRI3 + " value=0&begin=0&end=0"), writes);
        assertNull(store.var());
    }
    @Test public void occupiedSlotIsNeverTouched() throws Exception {
        vars.put(FRI3, "21:45 - 22:15");
        assertTrue(run(5000).run(FRIDAY).contains("belegt"));
        Circulation.cleanup(eta, store);
        assertTrue(writes.isEmpty());
    }
    @Test public void activeProgramIsNotChanged() throws Exception {
        vars.put(EtaClient.PROGRAM_ACTIVE, "Ein");
        assertTrue(run(5000).run(FRIDAY).contains("feste"));
        assertTrue(writes.isEmpty());
    }
    @Test public void slotEditedMeanwhileIsKept() throws Exception {
        run(5000).run(FRIDAY);
        vars.put(FRI3, "19:00 - 20:00");
        Circulation.cleanup(eta, store);
        assertEquals("19:00 - 20:00", vars.get(FRI3));
        assertNull(store.var());
    }
    @Test public void lostReplyIsStillCleaned() throws Exception {
        dropReply = true;
        try { run(5000).run(FRIDAY); } catch (IOException expected) { }
        assertNotNull(store.var());
        Circulation.cleanup(eta, store);
        assertEquals(EtaClient.EMPTY, vars.get(FRI3));
    }
    @Test public void failedClearStaysPending() throws Exception {
        run(5000).run(FRIDAY);
        rejectClear = true;
        assertThrows(IOException.class, () -> Circulation.cleanup(eta, store));
        assertEquals(FRI3, store.var());
        rejectClear = false;
        Circulation.cleanup(eta, store);
        assertEquals(EtaClient.EMPTY, vars.get(FRI3));
    }
    @Test public void pumpNotStarting() throws Exception {
        pumpOnPolls = 0;
        assertTrue(run(5000).run(FRIDAY).contains("nicht angelaufen"));
    }
    @Test public void cancelEndsRun() throws Exception {
        pumpOnPolls = Integer.MAX_VALUE;
        Circulation c = run(60_000);
        new Thread(() -> { try { Thread.sleep(100); } catch (InterruptedException e) { } c.cancel(); }).start();
        assertEquals("Beendet.", c.run(FRIDAY));
    }
    @Test public void lateEveningStopsAtMidnightAndUsesSunday() throws Exception {
        run(5000).run(LocalDateTime.of(2027, 1, 3, 23, 50));
        assertEquals("12175/0/1108 value=0&begin=95&end=96", writes.get(0));
    }
    @Test public void countdownUsesHeaterRuntime() throws Exception {
        List<Long> started = new ArrayList<>();
        new Circulation(eta, store, new Circulation.Progress() {
            public void show(String m) { }
            public void pumpStarted(long ms) { started.add(ms); }
        }, 10, 100, 5000).run(FRIDAY);
        assertEquals(List.of(180_000L), started);
    }
    @Test public void runtimeFormats() {
        assertEquals(180_000, Countdown.parseMs("3m  0,0s"));
        assertEquals(45_000, Countdown.parseMs("45,0s"));
        assertEquals(3_600_000, Countdown.parseMs("60m  0,0s"));
        assertEquals(0, Countdown.parseMs("xxx"));
        assertEquals("3:00", Countdown.format(180_000));
        assertEquals("0:01", Countdown.format(1));
        assertEquals("0:00", Countdown.format(0));
    }
    @Test public void slotIdsMatchHeaterMenu() {
        assertEquals("12175/0/1084", EtaClient.slot3(1));
        assertEquals(FRI3, EtaClient.slot3(5));
        assertEquals("12175/0/1108", EtaClient.slot3(7));
    }
}
