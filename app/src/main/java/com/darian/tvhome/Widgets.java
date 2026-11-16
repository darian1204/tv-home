package com.darian.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.util.HashMap;

import static com.darian.tvhome.Ui.px;

/** Tile de app: 179 px (base); los inactivos se reducen a 120 px con escala. */
final class TileView extends View {
    final AppEntry e;
    private boolean focus, idle;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    TileView(Context c, AppEntry e) {
        super(c);
        this.e = e;
    }

    /** Anillo interior de 2 px (usado en la Biblioteca). */
    void setFocusRing(boolean f) {
        if (focus != f) {
            focus = f;
            invalidate();
        }
    }

    void setIdle(boolean i) {
        if (idle != i) {
            idle = i;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = px(2.5f);
        r.set(0, 0, w, h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(e.bg);
        c.drawRoundRect(r, rad, rad, p);
        if (e.library) {
            Icons.draw(c, Icons.GRID, w / 2, h / 2, w * 0.44f, 0xFFFFFFFF);
        } else if (e.icon != null) {
            c.drawBitmap(e.icon, (w - e.icon.getWidth()) / 2f, (h - e.icon.getHeight()) / 2f, p);
        }
        if (idle || focus) {
            float s = focus ? px(2) : px(1.5f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s);
            p.setColor(focus ? 0xFFFFFFFF : 0x24FFFFFF);
            r.set(s / 2, s / 2, w - s / 2, h - s / 2);
            c.drawRoundRect(r, rad, rad, p);
        }
    }
}

/** Botón (icono) de la barra superior. */
final class FnButton extends View {
    private final int kind;
    private boolean focus;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    FnButton(Context c, int kind) {
        super(c);
        this.kind = kind;
    }

    void setFocusState(boolean f) {
        if (focus != f) {
            focus = f;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (focus) {
            p.setColor(0x24FFFFFF);
            c.drawCircle(w / 2, h / 2, w / 2, p);
        }
        Icons.draw(c, kind, w / 2, h / 2, w * 0.58f, focus ? 0xFFFFFFFF : 0xCCFFFFFF);
    }
}

/** Fila de menú rectangular (opciones, entradas). */
final class OptRow extends View {
    private final String title;
    private boolean focus;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    OptRow(Context c, String title) {
        super(c);
        this.title = title;
        tp.setTypeface(Ui.REGULAR);
        tp.setTextSize(px(15));
    }

    void setFocusState(boolean f) {
        if (focus != f) {
            focus = f;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (focus) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x2EFFFFFF);
            r.set(0, 0, w, h);
            c.drawRoundRect(r, px(2), px(2), p);
            float s = px(2);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s);
            p.setColor(0xFFFFFFFF);
            r.set(s / 2, s / 2, w - s / 2, h - s / 2);
            c.drawRoundRect(r, px(2), px(2), p);
        }
        tp.setColor(0xFFFFFFFF);
        CharSequence t = TextUtils.ellipsize(title, tp, w - px(32), TextUtils.TruncateAt.END);
        c.drawText(t, 0, t.length(), px(16), h / 2 - (tp.ascent() + tp.descent()) / 2, tp);
    }
}

/** Chip de cristal de la zona de vista previa. */
final class ChipView extends View {
    private final String name, meta;
    private boolean focus;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint mp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    ChipView(Context c, String name, String meta) {
        super(c);
        this.name = name;
        this.meta = meta == null ? "" : meta;
        tp.setTypeface(Ui.REGULAR);
        tp.setTextSize(px(15));
        tp.setColor(0xFFFFFFFF);
        mp.setTypeface(Ui.REGULAR);
        mp.setTextSize(px(13));
        mp.setColor(0x99FFFFFF);
    }

    void setFocusState(boolean f) {
        if (focus != f) {
            focus = f;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = px(3);
        r.set(0, 0, w, h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(focus ? 0x2EFFFFFF : 0x1AFFFFFF);
        c.drawRoundRect(r, rad, rad, p);
        if (!focus) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, px(1)));
            p.setColor(0x24FFFFFF);
            r.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);
            c.drawRoundRect(r, rad, rad, p);
        }
        float pad = px(16), avail = w - 2 * pad;
        CharSequence t = TextUtils.ellipsize(name, tp, avail, TextUtils.TruncateAt.END);
        if (meta.isEmpty()) {
            c.drawText(t, 0, t.length(), pad, h / 2 - (tp.ascent() + tp.descent()) / 2, tp);
        } else {
            c.drawText(t, 0, t.length(), pad, h * 0.42f, tp);
            CharSequence m = TextUtils.ellipsize(meta, mp, avail, TextUtils.TruncateAt.END);
            c.drawText(m, 0, m.length(), pad, h * 0.42f + px(21), mp);
        }
    }
}

/** Barra de acción pegada bajo el tile activo: "Abrir" y glifo de opciones. */
final class ActionBar extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();

    ActionBar(Context c) {
        super(c);
        tp.setTypeface(Ui.MEDIUM);
        tp.setTextSize(px(15));
        tp.setColor(0xFFFFFFFF);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = px(2);
        r.set(0, 0, w, h);
        path.reset();
        path.addRoundRect(r, new float[]{0, 0, 0, 0, rad, rad, rad, rad}, Path.Direction.CW);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xB8001C4A);
        c.drawPath(path, p);
        c.drawText("Abrir", px(12), h / 2 - (tp.ascent() + tp.descent()) / 2, tp);
        Icons.drawMenu(c, w - px(12) - px(7), h / 2, px(14), 0xFFFFFFFF);
    }
}

/** Pie con las indicaciones de botones. */
final class FooterView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    FooterView(Context c) {
        super(c);
        tp.setTypeface(Ui.REGULAR);
        tp.setTextSize(px(13));
        tp.setColor(0xCCFFFFFF);
    }

    @Override
    protected void onDraw(Canvas c) {
        float h = getHeight(), bw = px(26), bh = px(18);
        float x = 0, cy = h / 2;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, px(1)));
        p.setColor(0xCCFFFFFF);
        for (int i = 0; i < 2; i++) {
            r.set(x, cy - bh / 2, x + bw, cy + bh / 2);
            c.drawRoundRect(r, px(3), px(3), p);
            if (i == 0) {
                tp.setTextAlign(Paint.Align.CENTER);
                c.drawText("OK", x + bw / 2, cy - (tp.ascent() + tp.descent()) / 2, tp);
            } else {
                Icons.drawMenu(c, x + bw / 2, cy, px(11), 0xCCFFFFFF);
            }
            tp.setTextAlign(Paint.Align.LEFT);
            String t = i == 0 ? "Abrir" : "Opciones";
            c.drawText(t, x + bw + px(8), cy - (tp.ascent() + tp.descent()) / 2, tp);
            x += bw + px(8) + tp.measureText(t) + px(28);
        }
    }
}

/** Temperatura + reloj arriba a la derecha (no enfocable). */
final class StatusView extends View {
    private String temp, clock = "";
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    StatusView(Context c) {
        super(c);
        tp.setTypeface(Ui.REGULAR);
        tp.setTextSize(px(13));
        tp.setFontFeatureSettings("tnum");
    }

    void set(String temp, String clock) {
        this.temp = temp;
        this.clock = clock;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float base = h / 2 - (tp.ascent() + tp.descent()) / 2;
        tp.setTextAlign(Paint.Align.RIGHT);
        tp.setColor(0xCCFFFFFF);
        c.drawText(clock, w, base, tp);
        if (temp != null) {
            float x = w - tp.measureText(clock) - px(14);
            c.drawText(temp, x, base, tp);
            float tw = tp.measureText(temp);
            Icons.draw(c, Icons.SUN, x - tw - px(5) - px(7), h / 2, px(14), 0xCCFFFFFF);
        }
    }
}

/** Fondo "hero": arte de la app (bitmap pequeño estirado = desenfoque barato) bajo un scrim. */
final class HeroView extends View {
    private static final float MAX = 0.72f;
    private Bitmap cur, old;
    private float a, oldA, curK = 1f, oldK = 1f;
    private ValueAnimator anim;
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint scrim = new Paint(), left = new Paint();
    private final RectF dst = new RectF();

    HeroView(Context c) {
        super(c);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        scrim.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xA6050C1C, 0x59050C1C, 0xC7050C1C, 0xEB020610},
                new float[]{0f, 0.35f, 0.70f, 1f}, Shader.TileMode.CLAMP));
        left.setShader(new LinearGradient(0, 0, px(347), 0, 0x40000000, 0x00000000, Shader.TileMode.CLAMP));
    }

    /** k: factor de opacidad del arte (menor para imágenes muy claras). */
    void setArt(Bitmap b, float k) {
        if (b == cur) return;
        if (anim != null) anim.cancel();
        old = cur;
        oldK = curK;
        curK = k;
        final float oa = old == null ? 0 : a;
        cur = b;
        oldA = oa;
        a = 0;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(350);
        anim.setInterpolator(Ui.CAM);
        anim.addUpdateListener(va -> {
            float f = (float) va.getAnimatedValue();
            a = cur != null ? f : 0f;
            oldA = oa * (1f - f);
            if (f >= 1f) old = null;
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        dst.set(0, 0, w, h);
        float total = 0;
        if (old != null && oldA > 0.001f) {
            p.setAlpha((int) (oldA * MAX * oldK * 255));
            c.drawBitmap(old, null, dst, p);
            total = Math.max(total, oldA);
        }
        if (cur != null && a > 0.001f) {
            p.setAlpha((int) (a * MAX * curK * 255));
            c.drawBitmap(cur, null, dst, p);
            total = Math.max(total, a);
        }
        if (total > 0.001f) {
            scrim.setAlpha((int) (total * 255));
            left.setAlpha((int) (total * 255));
            c.drawRect(dst, scrim);
            c.drawRect(0, 0, px(347), h, left);
        }
    }
}

/**
 * Anillo de foco reutilizable: trazo interior de 2 px + resplandor (blanco + #4DA6FF) que "respira"
 * + sombra. El resplandor y la sombra se pre-renderizan una vez por forma en un bitmap pequeño.
 */
final class FocusRing extends View {
    private static final class Art {
        Bitmap shadow, glow;
        float w, h, r;
    }

    private final HashMap<String, Art> cache = new HashMap<>();
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int pad = px(52);
    private Art art;
    private float x, y;
    private float breathe = 0.575f;
    private boolean show;
    private ValueAnimator move, breath;

    FocusRing(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(1.5f, px(2)));
        line.setColor(0xFFFFFFFF);
    }

    private Art art(float w, float h, float r) {
        String k = (int) w + "x" + (int) h + "r" + (int) r;
        Art a = cache.get(k);
        if (a != null) return a;
        a = new Art();
        a.w = w;
        a.h = h;
        a.r = r;
        int bw = (int) w + 2 * pad, bh = (int) h + 2 * pad;
        a.shadow = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        a.glow = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        RectF s = new RectF(pad, pad, pad + w, pad + h);
        // sombra 0 12 25 rgba(0,0,0,.65)
        Canvas c = new Canvas(a.shadow);
        p.setColor(0xA6000000);
        p.setMaskFilter(new BlurMaskFilter(px(25), BlurMaskFilter.Blur.NORMAL));
        RectF sh = new RectF(s);
        sh.offset(0, px(12));
        c.drawRoundRect(sh, r, r, p);
        c.drawRoundRect(s, r, r, clear);
        // resplandor: #4DA6FF ~24 px y blanco ~12 px (proporción .30 : .55)
        c = new Canvas(a.glow);
        p.setColor(0x8C4DA6FF);
        p.setMaskFilter(new BlurMaskFilter(px(24), BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(s, r, r, p);
        p.setColor(0xFFFFFFFF);
        p.setMaskFilter(new BlurMaskFilter(px(12), BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(s, r, r, p);
        c.drawRoundRect(s, r, r, clear);
        cache.put(k, a);
        return a;
    }

    /** Mueve el anillo a un rectángulo en pantalla (px de pantalla). */
    void setShape(float nx, float ny, float w, float h, float r, boolean animate) {
        art = art(w, h, r);
        show = true;
        if (move != null) move.cancel();
        if (!animate || x == 0 && y == 0) {
            x = nx;
            y = ny;
            invalidate();
            return;
        }
        final float x0 = x, y0 = y;
        move = ValueAnimator.ofFloat(0f, 1f);
        move.setDuration(160);
        move.setInterpolator(Ui.CAM);
        move.addUpdateListener(va -> {
            float f = (float) va.getAnimatedValue();
            x = x0 + (nx - x0) * f;
            y = y0 + (ny - y0) * f;
            invalidate();
        });
        move.start();
    }

    void hide() {
        show = false;
        invalidate();
    }

    void startBreath() {
        if (breath != null) return;
        breath = ValueAnimator.ofFloat(0f, 1f);
        breath.setDuration(1800);
        breath.setRepeatCount(ValueAnimator.INFINITE);
        breath.setInterpolator(null);
        breath.addUpdateListener(va -> {
            float f = (float) va.getAnimatedValue();
            breathe = 0.575f + 0.225f * (float) Math.sin(f * 6.2831853);
            if (show) invalidate();
        });
        breath.start();
    }

    void stopBreath() {
        if (breath != null) {
            breath.cancel();
            breath = null;
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!show || art == null) return;
        c.drawBitmap(art.shadow, x - pad, y - pad, bmp);
        bmp.setAlpha((int) (breathe * 255));
        c.drawBitmap(art.glow, x - pad, y - pad, bmp);
        bmp.setAlpha(255);
        float s = line.getStrokeWidth() / 2f;
        rect.set(x + s, y + s, x + art.w - s, y + art.h - s);
        c.drawRoundRect(rect, Math.max(0, art.r - s), Math.max(0, art.r - s), line);
    }
}
