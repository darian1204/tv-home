package com.darian.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.View;

import java.util.Random;

/** Tema "Flow" variante Azul: degradado, ondas con crestas brillantes (SCREEN) y bokeh. 30 fps. */
final class WaveView extends View implements Choreographer.FrameCallback {
    // y base, amplitud, k, velocidad, color de cresta
    private static final float[][] WV = {
            {400, 46, 1.3f, 0.020f}, {455, 38, 2.0f, -0.016f}, {515, 32, 1.1f, 0.012f}, {580, 26, 2.6f, -0.009f}};
    private static final int[] CREST = {0xFF1A75FF, 0xFF4DA6FF, 0xFF1A75FF, 0xFF4DA6FF};
    private static final int N = 16;

    private final Paint bg = new Paint();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bokeh = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path(), crestPath = new Path();
    private final RectF dst = new RectF();
    private Shader[] fills = new Shader[WV.length];
    private Bitmap dot;
    private final float[] px = new float[N], py = new float[N], pr = new float[N], pa = new float[N],
            ph = new float[N], ps = new float[N];
    private final Random rnd = new Random(7);
    private long t0 = System.nanoTime(), lastNs = 0, prevNs = 0;
    private boolean running = false;

    WaveView(Context c) {
        super(c);
        PorterDuffXfermode screen = new PorterDuffXfermode(PorterDuff.Mode.SCREEN);
        fill.setStyle(Paint.Style.FILL);
        fill.setXfermode(screen);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1.5f, 2 * Ui.S));
        stroke.setXfermode(screen);
        dot = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(32, 32, 32, new int[]{0xFFBFDDFF, 0x66BFDDFF, 0x00BFDDFF},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(dot).drawCircle(32, 32, 32, p);
        for (int i = 0; i < N; i++) {
            px[i] = rnd.nextFloat() * 1280;
            py[i] = rnd.nextFloat() * 720;
            pr[i] = 14 + rnd.nextFloat() * 36;
            pa[i] = 0.10f + rnd.nextFloat() * 0.15f;
            ph[i] = rnd.nextFloat() * 6.283f;
            ps[i] = 3 + rnd.nextFloat() * 2;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        bg.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF003791, 0xFF002B7F, 0xFF000B21},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        float sy = h / 720f;
        for (int i = 0; i < WV.length; i++) {
            int c = CREST[i];
            fills[i] = new LinearGradient(0, (WV[i][0] - WV[i][1]) * sy, 0, (WV[i][0] + 220) * sy,
                    (c & 0xFFFFFF) | 0x50000000, c & 0xFFFFFF, Shader.TileMode.CLAMP);
        }
    }

    void start() {
        if (running) return;
        running = true;
        prevNs = 0;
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
        float dt = prevNs == 0 ? 0.033f : Math.min(0.1f, (frameTimeNanos - prevNs) / 1e9f);
        prevNs = frameTimeNanos;
        lastNs = frameTimeNanos;
        for (int i = 0; i < N; i++) {
            ph[i] += (rnd.nextFloat() - 0.5f) * 1.2f * dt; // movimiento browniano del rumbo
            px[i] += (float) Math.cos(ph[i]) * ps[i] * dt;
            py[i] += (float) Math.sin(ph[i]) * ps[i] * dt;
            if (px[i] < -60) px[i] = 1340;
            if (px[i] > 1340) px[i] = -60;
            if (py[i] < -60) py[i] = 780;
            if (py[i] > 780) py[i] = -60;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float sx = w / 1280f, sy = h / 720f;
        float t = (System.nanoTime() - t0) / 1e9f;
        c.drawRect(0, 0, w, h, bg);
        for (int i = 0; i < WV.length; i++) {
            float y0 = WV[i][0], a = WV[i][1], k = WV[i][2], sp = WV[i][3];
            path.rewind();
            crestPath.rewind();
            path.moveTo(0, h);
            for (int x = 0; x <= 1280; x += 16) {
                float y = (y0 + (float) Math.sin(x / 1280.0 * Math.PI * k + t * sp * 6.283) * a
                        + (float) Math.sin(x / 1280.0 * Math.PI * k * 2.1 - t * sp * 4) * a * 0.25f) * sy;
                path.lineTo(x * sx, y);
                if (x == 0) crestPath.moveTo(0, y);
                else crestPath.lineTo(x * sx, y);
            }
            path.lineTo(w, h);
            path.close();
            fill.setShader(fills[i]);
            c.drawPath(path, fill);
            stroke.setColor((CREST[i] & 0xFFFFFF) | 0x99000000);
            c.drawPath(crestPath, stroke);
        }
        for (int i = 0; i < N; i++) {
            float r = pr[i] * sx;
            dst.set(px[i] * sx - r, py[i] * sy - r, px[i] * sx + r, py[i] * sy + r);
            bokeh.setAlpha((int) (pa[i] * 255));
            c.drawBitmap(dot, null, dst, bokeh);
        }
    }
}
