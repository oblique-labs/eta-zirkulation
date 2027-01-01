package app.etazirkulation;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/** Ring that fills while drops circulate around it; shows the remaining time in the middle. */
public class CountdownView extends View {
    private static final int DROPS = 6;
    private static final long LAP_MS = 6000;
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint drop = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int amber;
    private long start, duration;

    public CountdownView(Context c, AttributeSet a) {
        super(c, a);
        amber = c.getColor(R.color.amber);
        ring.setStyle(Paint.Style.STROKE);
        text.setColor(0xFFFFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
        drop.setColor(0xFF7CC8FF);
    }

    /** start is SystemClock.elapsedRealtime() when the pump started. */
    void show(long start, long duration) {
        if (this.start == start && this.duration == duration) return;
        this.start = start;
        this.duration = duration;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (duration <= 0) return;
        long now = SystemClock.elapsedRealtime();
        long left = Math.max(0, duration - (now - start));
        float size = Math.min(getWidth(), getHeight()), cx = getWidth() / 2f, cy = getHeight() / 2f;
        float stroke = size * 0.07f, r = size / 2 - stroke;

        ring.setStrokeWidth(stroke);
        ring.setColor(0xFF3A3D42);
        canvas.drawCircle(cx, cy, r, ring);
        ring.setColor(amber);
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -90, 360f * (duration - left) / duration, false, ring);

        for (int i = 0; i < DROPS; i++) {
            double angle = 2 * Math.PI * ((now % LAP_MS) / (double) LAP_MS + i / (double) DROPS);
            canvas.drawCircle(cx + r * (float) Math.cos(angle), cy + r * (float) Math.sin(angle), stroke * 0.32f, drop);
        }

        text.setTextSize(size * 0.24f);
        canvas.drawText(Countdown.format(left), cx, cy + size * 0.05f, text);
        text.setTextSize(size * 0.075f);
        canvas.drawText(left > 0 ? "bis zum Duschen" : "gleich fertig …", cx, cy + size * 0.18f, text);
        postInvalidateOnAnimation();
    }
}
