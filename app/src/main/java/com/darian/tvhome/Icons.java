package com.darian.tvhome;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Iconos de la maqueta dibujados con Canvas (sin assets). */
final class Icons {
    static final int INPUT = 0, WIFI = 1, GEAR = 2, POWER = 3, SUN = 4, GRID = 5, PLAY = 6;

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH = new Path();
    private static final RectF R = new RectF();

    private Icons() {}

    private static void arc(float cx, float cy, float r, float start, float sweep) {
        R.set(cx - r, cy - r, cx + r, cy + r);
        PATH.arcTo(R, start, sweep, true);
    }

    private static void wifiArc(float y, float r, float half) {
        float cy = y + (float) Math.sqrt(r * r - half * half);
        float a = (float) Math.toDegrees(Math.asin(half / r));
        arc(12, cy, r, 270 - a, 2 * a);
    }

    /** Glifo de opciones (tres líneas), centrado en (cx, cy). */
    static void drawMenu(Canvas c, float cx, float cy, float size, int color) {
        P.setColor(color);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeCap(Paint.Cap.ROUND);
        P.setStrokeWidth(Math.max(1.2f, size / 8f));
        float half = size / 2f, gap = size / 3.2f;
        for (int i = -1; i <= 1; i++) c.drawLine(cx - half, cy + i * gap, cx + half, cy + i * gap, P);
    }

    /** Dibuja el icono centrado en (cx, cy) con lado `size`. */
    static void draw(Canvas c, int kind, float cx, float cy, float size, int color) {
        c.save();
        float unit = kind == GRID ? 48f : kind == PLAY ? 14f : 24f;
        float sc = size / unit;
        c.translate(cx - size / 2f, cy - size / 2f);
        c.scale(sc, sc);
        P.setColor(color);
        P.setStrokeCap(Paint.Cap.ROUND);
        P.setStrokeJoin(Paint.Join.ROUND);
        P.setStrokeWidth(1.6f);
        P.setStyle(Paint.Style.STROKE);
        PATH.reset();
        switch (kind) {
            case INPUT:
                R.set(3, 5, 21, 17);
                c.drawRoundRect(R, 2, 2, P);
                c.drawLine(8, 21, 16, 21, P);
                c.drawLine(12, 17, 12, 21, P);
                break;
            case WIFI:
                wifiArc(9, 14, 9.5f);
                wifiArc(12.5f, 9.5f, 6.5f);
                wifiArc(16, 5, 3.5f);
                c.drawPath(PATH, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(12, 19.5f, 1f, P);
                break;
            case GEAR:
                c.drawCircle(12, 12, 3, P);
                c.drawLine(12, 2.5f, 12, 5.5f, P);
                c.drawLine(12, 18.5f, 12, 21.5f, P);
                c.drawLine(2.5f, 12, 5.5f, 12, P);
                c.drawLine(18.5f, 12, 21.5f, 12, P);
                c.drawLine(5.3f, 5.3f, 7.4f, 7.4f, P);
                c.drawLine(16.6f, 16.6f, 18.7f, 18.7f, P);
                c.drawLine(5.3f, 18.7f, 7.4f, 16.6f, P);
                c.drawLine(16.6f, 7.4f, 18.7f, 5.3f, P);
                break;
            case POWER: {
                c.drawLine(12, 3, 12, 11, P);
                float cyy = 7 + (float) Math.sqrt(64 - 5.7f * 5.7f);
                float a = (float) Math.toDegrees(Math.atan2(7 - cyy, -5.7f));
                arc(12, cyy, 8, a < 0 ? a + 360 : a, -(360 - 2 * 45.5f));
                c.drawPath(PATH, P);
                break;
            }
            case SUN:
                c.drawCircle(12, 12, 4, P);
                c.drawLine(12, 2, 12, 4, P);
                c.drawLine(12, 20, 12, 22, P);
                c.drawLine(2, 12, 4, 12, P);
                c.drawLine(20, 12, 22, 12, P);
                c.drawLine(4.9f, 4.9f, 6.3f, 6.3f, P);
                c.drawLine(17.7f, 17.7f, 19.1f, 19.1f, P);
                c.drawLine(4.9f, 19.1f, 6.3f, 17.7f, P);
                c.drawLine(17.7f, 6.3f, 19.1f, 4.9f, P);
                break;
            case GRID:
                P.setStyle(Paint.Style.FILL);
                float[][] o = {{10, 10}, {27, 10}, {10, 27}, {27, 27}};
                for (float[] p : o) {
                    R.set(p[0], p[1], p[0] + 11, p[1] + 11);
                    c.drawRoundRect(R, 2, 2, P);
                }
                break;
            case PLAY:
                P.setStyle(Paint.Style.FILL);
                PATH.moveTo(2, 1);
                PATH.lineTo(2, 13);
                PATH.lineTo(12, 7);
                PATH.close();
                c.drawPath(PATH, P);
                break;
            default:
                break;
        }
        c.restore();
    }
}
