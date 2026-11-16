package com.darian.tvhome;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.Canvas;

import java.util.HashMap;

/** Color dominante / de borde sin Palette. */
final class Colors {
    private Colors() {}

    static Bitmap toBitmap(Drawable d, int w, int h) {
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
            Bitmap b = ((BitmapDrawable) d).getBitmap();
            if (w <= 0) return b;
        }
        if (w <= 0) {
            w = Math.max(1, Math.min(d.getIntrinsicWidth(), 480));
            h = Math.max(1, Math.min(d.getIntrinsicHeight(), 270));
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        return b;
    }

    private static void add(HashMap<Integer, long[]> m, int px) {
        if (Color.alpha(px) < 128) return;
        int r = Color.red(px), g = Color.green(px), b = Color.blue(px);
        int key = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
        long[] v = m.get(key);
        if (v == null) {
            v = new long[4];
            m.put(key, v);
        }
        v[0]++;
        v[1] += r;
        v[2] += g;
        v[3] += b;
    }

    private static int best(HashMap<Integer, long[]> m, boolean weighSat) {
        double bestScore = -1;
        int out = 0;
        float[] hsv = new float[3];
        for (long[] v : m.values()) {
            int c = Color.rgb((int) (v[1] / v[0]), (int) (v[2] / v[0]), (int) (v[3] / v[0]));
            double score = v[0];
            if (weighSat) {
                Color.colorToHSV(c, hsv);
                if (hsv[2] < 0.2f || (hsv[1] < 0.15f && hsv[2] > 0.9f)) score *= 0.05;
                else score *= 0.3 + hsv[1];
            }
            if (score > bestScore) {
                bestScore = score;
                out = c;
            }
        }
        return bestScore < 0 ? 0 : (0xFF000000 | out);
    }

    /** Color de borde (para el fondo del tile) del bitmap, o 0 si no hay. */
    static int edge(Bitmap b) {
        HashMap<Integer, long[]> m = new HashMap<>();
        int w = b.getWidth(), h = b.getHeight();
        for (int x = 0; x < w; x++) {
            add(m, b.getPixel(x, 0));
            add(m, b.getPixel(x, h - 1));
        }
        for (int y = 0; y < h; y++) {
            add(m, b.getPixel(0, y));
            add(m, b.getPixel(w - 1, y));
        }
        return best(m, false);
    }

    /** Color dominante (con preferencia por saturados), o 0. */
    static int dominant(Bitmap b) {
        HashMap<Integer, long[]> m = new HashMap<>();
        int w = b.getWidth(), h = b.getHeight();
        for (int y = 0; y < h; y += 2) {
            for (int x = 0; x < w; x += 2) add(m, b.getPixel(x, y));
        }
        return best(m, true);
    }

    static int vivid(int c) {
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        hsv[2] = Math.max(hsv[2], 0.6f);
        if (hsv[1] > 0.15f) hsv[1] = Math.max(hsv[1], 0.5f);
        return Color.HSVToColor(hsv);
    }
}
