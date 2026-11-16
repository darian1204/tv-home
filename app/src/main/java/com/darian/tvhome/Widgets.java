package com.darian.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewOutlineProvider;

import static com.darian.tvhome.Ui.px;

/** Tile de app: cuadrado de 168 px (base) que se reduce a 112 px sin foco. */
final class TileView extends View {
    final AppEntry e;
    private boolean focus;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    TileView(Context c, AppEntry e) {
        super(c);
        this.e = e;
        final int rad = px(24);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad);
            }
        });
    }

    void setFocusRing(boolean f) {
        if (focus != f) {
            focus = f;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = px(24);
        r.set(0, 0, w, h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(e.bg);
        c.drawRoundRect(r, rad, rad, p);
        if (e.library) {
            Icons.draw(c, Icons.GRID, w / 2, h / 2, w * 0.44f, 0xFFFFFFFF);
        } else if (e.icon != null) {
            c.drawBitmap(e.icon, (w - e.icon.getWidth()) / 2f, (h - e.icon.getHeight()) / 2f, p);
        }
        if (focus) {
            float s = Math.max(1f, px(2));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s);
            p.setColor(0xFFFFFFFF);
            r.set(s / 2, s / 2, w - s / 2, h - s / 2);
            c.drawRoundRect(r, rad - s / 2, rad - s / 2, p);
        }
    }
}

/** Botón redondo de la barra superior. */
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
            p.setColor(0xFFFFFFFF);
            c.drawCircle(w / 2, h / 2, w / 2, p);
        }
        Icons.draw(c, kind, w / 2, h / 2, px(22), focus ? Ui.DARK_BLUE : 0xCCFFFFFF);
    }
}

/** Fila de texto (sugerencias, entradas). */
final class SugRow extends View {
    private final String title, meta;
    private boolean focus;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint mp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    SugRow(Context c, String title, String meta) {
        super(c);
        this.title = title;
        this.meta = meta == null ? "" : meta;
        tp.setTypeface(Ui.REGULAR);
        tp.setTextSize(px(17));
        mp.setTypeface(Ui.REGULAR);
        mp.setTextSize(px(13));
    }

    void setFocusState(boolean f) {
        if (focus != f) {
            focus = f;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), pad = px(20);
        if (focus) {
            bg.setColor(0xFFFFFFFF);
            r.set(0, 0, w, h);
            c.drawRoundRect(r, px(14), px(14), bg);
        }
        tp.setColor(focus ? Ui.DARK_BLUE : 0xE0FFFFFF);
        mp.setColor(focus ? 0x990D2A66 : 0x80FFFFFF);
        float mw = meta.isEmpty() ? 0 : mp.measureText(meta);
        float avail = w - 2 * pad - (mw > 0 ? mw + pad : 0);
        CharSequence t = TextUtils.ellipsize(title, tp, avail, TextUtils.TruncateAt.END);
        float base = h / 2 - (tp.ascent() + tp.descent()) / 2;
        c.drawText(t, 0, t.length(), pad, base, tp);
        if (mw > 0) c.drawText(meta, w - pad - mw, h / 2 - (mp.ascent() + mp.descent()) / 2, mp);
    }
}

/** Tarjeta grande de 576x324. */
final class CardView extends View {
    static final int BANNER = 0, CONTINUE = 1, LIBRARY = 2;
    private int mode = BANNER, accent = 0xFF7A8CFF, bgc = 0xFF2A2D36;
    private String title = "";
    private float progress = -1f;
    private Bitmap banner, icon;
    private boolean focus;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path clip = new Path();
    private Shader fill, shade;

    CardView(Context c) {
        super(c);
        tp.setTypeface(Ui.REGULAR);
        tp.setTextSize(px(20));
        tp.setColor(0xFFFFFFFF);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), px(20));
            }
        });
    }

    void set(int mode, int accent, int bg, Bitmap icon, String title, float progress) {
        this.mode = mode;
        this.accent = accent;
        this.bgc = bg;
        this.icon = icon;
        this.title = title == null ? "" : title;
        this.progress = progress;
        this.banner = null;
        fill = null;
        invalidate();
    }

    void setBanner(Bitmap b) {
        banner = b;
        invalidate();
    }

    void setFocusState(boolean f) {
        if (focus != f) {
            focus = f;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = px(20);
        r.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(r, rad, rad, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        if (fill == null) {
            // linear-gradient(135deg, accent cc, bg 75%)
            int a = (accent & 0x00FFFFFF) | 0xCC000000;
            int b = mode == LIBRARY ? 0xFF2A3F7A : (bgc | 0xFF000000);
            fill = new LinearGradient(0, 0, w, h, new int[]{a, b, b}, new float[]{0f, 0.75f, 1f},
                    Shader.TileMode.CLAMP);
        }
        p.setShader(fill);
        p.setStyle(Paint.Style.FILL);
        c.drawRect(r, p);
        p.setShader(null);

        if (mode == CONTINUE) {
            if (shade == null) {
                shade = new LinearGradient(0, h, 0, h * 0.45f, 0xB3000000, 0x00000000, Shader.TileMode.CLAMP);
            }
            p.setShader(shade);
            c.drawRect(r, p);
            p.setShader(null);
            float left = px(20);
            float barTop = h - px(18) - px(3);
            float titleBottom = progress >= 0 ? barTop - px(10) : h - px(18);
            float room = w - left - px(20) - px(48) - px(16);
            CharSequence t = TextUtils.ellipsize(title, tp, room, TextUtils.TruncateAt.END);
            c.drawText(t, 0, t.length(), left, titleBottom - tp.descent() - px(2), tp);
            if (progress >= 0) {
                p.setColor(0x40FFFFFF);
                r.set(left, barTop, left + px(240), barTop + px(3));
                c.drawRoundRect(r, px(2), px(2), p);
                p.setColor(0xFFFFFFFF);
                r.set(left, barTop, left + px(240) * progress, barTop + px(3));
                c.drawRoundRect(r, px(2), px(2), p);
            }
            float pc = px(48);
            p.setColor(focus ? 0xFFFFFFFF : 0x29FFFFFF);
            c.drawCircle(w - px(20) - pc / 2, h - px(20) - pc / 2, pc / 2, p);
            Icons.draw(c, Icons.PLAY, w - px(20) - pc / 2 + px(1.5f), h - px(20) - pc / 2, px(16),
                    focus ? Ui.DARK_BLUE : 0xFFFFFFFF);
        } else if (mode == LIBRARY) {
            Icons.draw(c, Icons.GRID, w / 2, h / 2, px(120), 0xFFFFFFFF);
        } else if (banner != null) {
            // Tamaño nativo (nunca se amplía); solo se reduce si no cabe.
            float bw = banner.getWidth(), bh = banner.getHeight();
            float s = Math.min(1f, Math.min(w / bw, h / bh));
            float dw = bw * s, dh = bh * s;
            r.set((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f);
            c.drawBitmap(banner, null, r, p);
        } else if (icon != null) {
            float d = px(96);
            r.set((w - d) / 2f, (h - d) / 2f, (w + d) / 2f, (h + d) / 2f);
            p.setFilterBitmap(true);
            c.drawBitmap(icon, null, r, p);
        }
        c.restore();
        if (focus) {
            float s = Math.max(1f, px(2));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s);
            p.setColor(0xFFFFFFFF);
            r.set(s / 2, s / 2, w - s / 2, h - s / 2);
            c.drawRoundRect(r, rad - s / 2, rad - s / 2, p);
        }
    }
}

/** Temperatura + reloj arriba a la derecha. */
final class StatusView extends View {
    private String temp, clock = "";
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    StatusView(Context c) {
        super(c);
        tp.setTypeface(Ui.LIGHT);
        tp.setTextSize(px(18));
        tp.setColor(0xFFFFFFFF);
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
        tp.setAlpha(255);
        c.drawText(clock, w, base, tp);
        if (temp != null) {
            float x = w - tp.measureText(clock) - px(18);
            tp.setAlpha(204);
            c.drawText(temp, x, base, tp);
            float tw = tp.measureText(temp);
            Icons.draw(c, Icons.SUN, x - tw - px(6) - px(9), h / 2, px(18), 0xCCFFFFFF);
        }
    }
}
