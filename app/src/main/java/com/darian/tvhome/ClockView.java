package com.darian.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

import java.util.Calendar;

import static com.darian.tvhome.Ui.px;

/** Reloj de paletas (flip clock) estilo Fliqlo, 12 horas. */
final class ClockView extends View {
    private static final long HALF = 260;
    private static final Interpolator EASE_IN = new PathInterpolator(0.42f, 0f, 1f, 1f);
    private static final Interpolator EASE_OUT = new PathInterpolator(0f, 0f, 0.58f, 1f);

    private static final class Flip {
        String cur = "", old = "";
        long start = -1;

        void set(String v, boolean animate) {
            if (v.equals(cur)) return;
            old = cur;
            cur = v;
            start = animate && !old.isEmpty() ? SystemClock.uptimeMillis() : -1;
        }
    }

    private final Flip hours = new Flip(), mins = new Flip();
    private String ampm = "";
    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint digit = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint seam = new Paint();
    private final Paint shadeP = new Paint();
    private final RectF hr = new RectF(), mr = new RectF(), tmp = new RectF();
    private final Path path = new Path();
    private final Matrix matrix = new Matrix();
    private final float[] src = new float[8], dst = new float[8];

    ClockView(Context c) {
        super(c);
        Ui.init(c);
        setBackgroundColor(0xFF000000);
        card.setColor(0xFF111111);
        Typeface cond = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        digit.setTypeface(cond);
        digit.setTextSize(px(440));
        digit.setColor(0xFFBDBDBD);
        digit.setTextAlign(Paint.Align.CENTER);
        digit.setLetterSpacing(-0.02f);
        label.setTypeface(cond);
        label.setTextSize(px(48));
        label.setColor(0xFFBDBDBD);
        seam.setColor(0xFF000000);
        hr.set(px(80), px(110), px(80 + 540), px(110 + 500));
        mr.set(px(80 + 540 + 40), px(110), px(80 + 540 + 40 + 540), px(110 + 500));
    }

    /** Pone la hora con la hora actual del sistema. */
    void setNow(boolean animate) {
        Calendar c = Calendar.getInstance();
        setTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), animate);
    }

    void setTime(int h24, int min, boolean animate) {
        int h = h24 % 12 == 0 ? 12 : h24 % 12;
        hours.set(String.valueOf(h), animate);
        mins.set(String.format("%02d", min), animate);
        ampm = h24 < 12 ? "AM" : "PM";
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        boolean busy = drawCard(c, hr, hours);
        busy |= drawCard(c, mr, mins);
        Paint.FontMetrics fm = label.getFontMetrics();
        c.drawText(ampm, hr.left + px(36), hr.top + px(30) - fm.ascent, label);
        if (busy) postInvalidateOnAnimation();
    }

    private boolean drawCard(Canvas c, RectF r, Flip f) {
        long t = f.start < 0 ? -1 : SystemClock.uptimeMillis() - f.start;
        if (f.start >= 0 && t >= 2 * HALF) {
            f.start = -1;
            t = -1;
        }
        if (t < 0) {
            half(c, r, true, f.cur, 0f, 0f);
            half(c, r, false, f.cur, 0f, 0f);
        } else {
            half(c, r, true, f.cur, 0f, 0f);       // arriba: valor nuevo (queda al descubierto)
            half(c, r, false, f.old, 0f, 0f);      // abajo: valor viejo
            if (t < HALF) {
                float a = -90f * EASE_IN.getInterpolation(t / (float) HALF);
                if (a > -89.5f) half(c, r, true, f.old, a, 0.4f * Math.abs(a) / 90f);
            } else {
                float a = 90f * (1f - EASE_OUT.getInterpolation((t - HALF) / (float) HALF));
                if (a < 89.5f) half(c, r, false, f.cur, a, 0.4f * Math.abs(a) / 90f);
            }
        }
        float cy = r.centerY();
        c.drawRect(r.left, cy - px(3), r.right, cy + px(3), seam);
        return t >= 0;
    }

    /** Dibuja una mitad de la tarjeta; angle != 0 aplica rotateX con perspectiva (CSS). */
    private void half(Canvas c, RectF r, boolean top, String text, float angle, float shade) {
        float cx = r.centerX(), cy = r.centerY();
        c.save();
        if (angle != 0f) {
            float l = r.left, rt = r.right;
            float y0 = top ? r.top : cy, y1 = top ? cy : r.bottom;
            float[][] pts = {{l, y0}, {rt, y0}, {rt, y1}, {l, y1}};
            double th = Math.toRadians(angle);
            float d = 1600f * Ui.S;
            for (int i = 0; i < 4; i++) {
                float x = pts[i][0] - cx, y = pts[i][1] - cy;
                float y2 = (float) (y * Math.cos(th));
                float z2 = (float) (y * Math.sin(th));
                float s = d / (d - z2);
                src[i * 2] = pts[i][0];
                src[i * 2 + 1] = pts[i][1];
                dst[i * 2] = cx + x * s;
                dst[i * 2 + 1] = cy + y2 * s;
            }
            matrix.setPolyToPoly(src, 0, dst, 0, 4);
            c.concat(matrix);
        }
        float rad = px(36);
        tmp.set(r.left, top ? r.top : cy, r.right, top ? cy : r.bottom);
        path.reset();
        float[] radii = top ? new float[]{rad, rad, rad, rad, 0, 0, 0, 0}
                : new float[]{0, 0, 0, 0, rad, rad, rad, rad};
        path.addRoundRect(tmp, radii, Path.Direction.CW);
        c.clipPath(path);
        c.drawRect(tmp, card);
        Paint.FontMetrics fm = digit.getFontMetrics();
        c.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, digit);
        if (shade > 0f) {
            shadeP.setColor(((int) (shade * 255) << 24));
            c.drawRect(tmp, shadeP);
        }
        c.restore();
    }
}
