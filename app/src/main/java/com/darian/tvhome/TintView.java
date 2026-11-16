package com.darian.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Gradiente radial con el color de la app enfocada; fundido de 260 ms. */
final class TintView extends View {
    private final Paint[] paints = {new Paint(), new Paint()};
    private final float[] alpha = {0f, 0f};
    private int cur = 0;
    private int color = 0;
    private ValueAnimator anim;

    TintView(Context c) {
        super(c);
    }

    void setColor(int c) {
        if (c == color && anim == null && alpha[cur] > 0) return;
        color = c;
        int next = 1 - cur;
        int w = getWidth(), h = getHeight();
        if (w == 0) {
            w = 1280;
            h = 720;
        }
        float r = 800f * w / 1280f;
        paints[next].setShader(new RadialGradient(w * 0.8f, h * 0.2f, r,
                (c & 0x00FFFFFF) | 0x40000000, c & 0x00FFFFFF, Shader.TileMode.CLAMP));
        final float[] from = {alpha[0], alpha[1]};
        final float[] to = {next == 0 ? 1f : 0f, next == 1 ? 1f : 0f};
        cur = next;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(260);
        anim.setInterpolator(Ui.EASE);
        anim.addUpdateListener(va -> {
            float f = (float) va.getAnimatedValue();
            for (int i = 0; i < 2; i++) alpha[i] = from[i] + (to[i] - from[i]) * f;
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        for (int i = 0; i < 2; i++) {
            if (alpha[i] <= 0.003f || paints[i].getShader() == null) continue;
            paints[i].setAlpha((int) (alpha[i] * 255));
            c.drawRect(0, 0, getWidth(), getHeight(), paints[i]);
        }
    }
}
