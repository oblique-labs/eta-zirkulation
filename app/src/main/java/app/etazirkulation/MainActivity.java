package app.etazirkulation;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private TextView pump, details, message;
    private Button start, stop, address;
    private CountdownView countdown;
    private boolean visible;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        pump = findViewById(R.id.pump); details = findViewById(R.id.details); message = findViewById(R.id.message);
        start = findViewById(R.id.start); stop = findViewById(R.id.stop); address = findViewById(R.id.address);
        countdown = findViewById(R.id.countdown);
        start.setOnClickListener(v -> { startForegroundService(new Intent(this, RunService.class)); start.setEnabled(false); });
        stop.setOnClickListener(v -> stopNow());
        address.setOnClickListener(v -> editAddress());
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onStart() { super.onStart(); visible = true; refreshButtons(); pollHeater(); }
    @Override protected void onStop() { visible = false; ui.removeCallbacksAndMessages(null); super.onStop(); }
    @Override protected void onDestroy() { io.shutdown(); super.onDestroy(); }

    private void refreshButtons() {
        boolean pending = App.store(this).var() != null;
        start.setEnabled(!RunService.running);
        stop.setEnabled(RunService.running || pending);
        address.setEnabled(!RunService.running && !pending);
        long duration = RunService.pumpDuration;
        countdown.setVisibility(duration > 0 ? View.VISIBLE : View.GONE);
        countdown.show(RunService.pumpStart, duration);
        address.setText("Heizung: " + App.host(this));
        message.setText(!RunService.running && pending ? App.NOT_CLEARED : RunService.message);
        if (visible) ui.postDelayed(this::refreshButtons, 500);
    }

    private void pollHeater() {
        io.execute(() -> {
            String p, d;
            try {
                EtaClient eta = App.client(this);
                p = "Ein".equals(eta.read(EtaClient.PUMP)) ? "Pumpe läuft" : "Pumpe aus";
                d = "Warmwasser " + eta.read(EtaClient.WATER_TEMP) + " °C · Puffer oben " + eta.read(EtaClient.BUFFER_TEMP) + " °C";
            } catch (Exception e) { p = "Keine Verbindung"; d = App.explain(e); }
            String fp = p, fd = d;
            ui.post(() -> {
                if (!visible) return;
                pump.setText(fp); details.setText(fd);
                ui.postDelayed(this::pollHeater, 4000);
            });
        });
    }

    private void stopNow() {
        if (RunService.running) { RunService.stopRun(); return; }
        io.execute(() -> {
            try { Circulation.cleanup(App.client(this), App.store(this)); RunService.message = "Zeitfenster gelöscht."; }
            catch (Exception e) { RunService.message = App.explain(e); }
        });
    }

    private void editAddress() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(App.host(this));
        new AlertDialog.Builder(this).setTitle("IP-Adresse der Heizung").setView(input)
                .setPositiveButton("Speichern", (d, w) -> {
                    String h = input.getText().toString().trim();
                    if (h.matches("[A-Za-z0-9.-]+(:\\d+)?")) App.prefs(this).edit().putString("host", h).apply();
                    else RunService.message = "Ungültige Adresse, nichts geändert.";
                }).setNegativeButton("Abbrechen", null).show();
    }
}
