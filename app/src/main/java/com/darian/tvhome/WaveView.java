package com.darian.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.View;

/** Fondo: degradado azul + 4 ondas senoidales translúcidas (~30 fps). */
final class WaveView extends View implements Choreographer.FrameCallback {
    // y, amplitud, k, velocidad, opacidad (igual que WV en la maqueta)
    private static final float[][] WV = {
            {300, 46, 1.4f, 0.02f, 0.10f},
            {360, 36, 2.2f, -0.015f, 0.08f},
            {430, 30, 1.1f, 0.011f, 0.07f},
            {520, 22, 2.8f, -0.008f, 0.06f}};

    private final Paint bg = new Paint();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private long t0 = System.nanoTime();
    private long lastNs = 0;
    private boolean running = false;

    WaveView(Context c) {
        super(c);
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, Ui.S));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        bg.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF0C3A8F, 0xFF0A2A6E, 0xFF061A48},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
    }

    void start() {
        if (running) return;
        running = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    void stop() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        Choreographer.getInstance().postFrameCallback(this);
        if (frameTimeNanos - lastNs < 30_000_000L) return;
        lastNs = frameTimeNanos;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float sx = w / 1280f, sy = h / 720f;
        float t = (System.nanoTime() - t0) / 1e9f;
        c.drawRect(0, 0, w, h, bg);
        for (float[] v : WV) {
            float y0 = v[0], a = v[1], k = v[2], sp = v[3], o = v[4];
            path.rewind();
            path.moveTo(0, h);
            for (int x = 0; x <= 1280; x += 16) {
                float y = y0 + (float) Math.sin(x / 1280.0 * Math.PI * k + t * sp * 6.283) * a
                        + (float) Math.sin(x / 1280.0 * Math.PI * k * 2.1 - t * sp * 4) * a * 0.25f;
                path.lineTo(x * sx, y * sy);
            }
            path.lineTo(w, h);
            path.close();
            fill.setColor(argb(o, 120, 170, 255));
            c.drawPath(path, fill);
            stroke.setColor(argb(o + 0.06f, 200, 220, 255));
            c.drawPath(path, stroke);
        }
    }

    private static int argb(float a, int r, int g, int b) {
        return ((int) (a * 255) << 24) | (r << 16) | (g << 8) | b;
    }
}
