package com.darian.tvhome;

import android.content.Context;
import android.graphics.Typeface;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/** Utilidades de escala: 1 px de la maqueta (1280x720) = px(1). */
final class Ui {
    static float S = 1f;
    static final int DARK_BLUE = 0xFF0D2A66;
    static final Interpolator EASE = new PathInterpolator(0.23f, 1f, 0.32f, 1f);
    static final Interpolator CAM = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
    static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private Ui() {}

    static void init(Context c) {
        S = c.getResources().getDisplayMetrics().widthPixels / 1280f;
    }

    static int px(float v) {
        return Math.round(v * S);
    }
}
