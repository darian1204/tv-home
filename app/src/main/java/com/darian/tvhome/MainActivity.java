package com.darian.tvhome;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.darian.tvhome.Ui.px;

/** Home estilo PS4: carrusel de apps, barra superior, vista previa de hábitos y panel de opciones. */
public class MainActivity extends Activity {
    static final String TAG = "TvHome";
    static final int ZCAR = 0, ZTOP = 1, ZCHIP = 2;
    static final int OV_NONE = 0, OV_LIB = 1, OV_INPUTS = 2, OV_OPT = 3;
    // geometría del carrusel (canvas 1280x720)
    static final float AX = 136, AY = 153, ACT = 179, IDLE = 120, IDLE_Y = 212, IDLE_X0 = 330, PITCH = 129;
    static final float ICON = 43, ICON_PITCH = 78, BAR_B_Y = 36, BAR_A_Y = 93, BAR_B_SCALE = 27f / 43f;
    static final float PREV_Y = 387, CHIP_W = 240, CHIP_H = 64, CHIP_PITCH = 253;
    static final int FN_COUNT = 4;
    static final String[] FN_NAMES = {"Entradas", "Wi-Fi", "Ajustes", "Protector"};
    static final int[] FN_ICONS = {Icons.INPUT, Icons.WIFI, Icons.GEAR, Icons.POWER};
    static final String WEATHER_PKG = "io.github.sumyabazar1.weather";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private boolean destroyed;
    private SharedPreferences prefs;

    // datos
    private AppRepository repo;
    private List<AppEntry> apps = new ArrayList<>();
    private List<AppEntry> allApps = new ArrayList<>();
    private String appsSig = "", lastPkg;
    private Habits habits = new Habits();
    private Weather weather;
    private boolean weatherBusy, focusFirst = true;
    private final LruCache<String, Bitmap> heroCache = new LruCache<>(6);

    // vistas
    private FrameLayout root, bar, car, preview, chipsBox;
    private WaveView waves;
    private HeroView hero;
    private FocusRing ring;
    private TileView[] tiles = new TileView[0];
    private TextView title, fnLabel, header;
    private ActionBar actionBar;
    private FooterView footer;
    private StatusView status;
    private final FnButton[] fns = new FnButton[FN_COUNT];
    private final List<ChipView> chipViews = new ArrayList<>();
    private final List<String[]> chipData = new ArrayList<>(); // {nombre, meta}
    private final List<AppEntry> chipApps = new ArrayList<>();

    // estado
    private int idx = 0, zone = ZCAR, fidx = 0, cidx = 0, overlay = OV_NONE;
    private boolean fast, longHandled;

    // overlays
    private FrameLayout libView, libContent, inpView, optView;
    private final List<TileView> libTiles = new ArrayList<>();
    private List<AppEntry> libApps = new ArrayList<>();
    private int libIdx, libScroll;
    private final List<OptRow> inpRows = new ArrayList<>(), optRows = new ArrayList<>();
    private final List<TvInputInfo> inpList = new ArrayList<>();
    private final List<Integer> optIds = new ArrayList<>();
    private int inpIdx, optIdx;
    private AppEntry optApp;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_PACKAGE_ADDED.equals(a) || Intent.ACTION_PACKAGE_REMOVED.equals(a)
                    || Intent.ACTION_PACKAGE_REPLACED.equals(a)) {
                reloadApps();
            } else {
                updateClock();
                maybeFetchWeather();
            }
        }
    };
    private boolean receiverOn;

    private final Runnable settleRun = new Runnable() {
        @Override
        public void run() {
            settle();
        }
    };

    // ------------------------------------------------------------ ciclo

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        prefs = getSharedPreferences("tvhome", MODE_PRIVATE);
        repo = new AppRepository(this);
        weather = Weather.cached(this);
        buildUi();
        setContentView(root);
        updateClock();
        reloadApps();
    }

    private TextView text(float sizePx, android.graphics.Typeface tf, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(sizePx));
        t.setTypeface(tf);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        return t;
    }

    private static FrameLayout.LayoutParams lp(int w, int h, int l, int t) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h);
        p.leftMargin = l;
        p.topMargin = t;
        return p;
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000B21);
        waves = new WaveView(this);
        root.addView(waves, new FrameLayout.LayoutParams(-1, -1));
        hero = new HeroView(this);
        root.addView(hero, new FrameLayout.LayoutParams(-1, -1));

        // barra superior (estado B por defecto)
        bar = new FrameLayout(this);
        bar.setPivotX(0);
        bar.setPivotY(0);
        for (int i = 0; i < FN_COUNT; i++) {
            fns[i] = new FnButton(this, FN_ICONS[i]);
            bar.addView(fns[i], lp(px(ICON), px(ICON), px(i * ICON_PITCH), 0));
        }
        fnLabel = text(19, Ui.LIGHT, 0xFFFFFFFF);
        fnLabel.setAlpha(0f);
        bar.addView(fnLabel, lp(px(220), px(26), 0, px(ICON + 8)));
        root.addView(bar, lp(px(420), px(90), px(AX), 0));

        // carrusel
        car = new FrameLayout(this);
        car.setPivotX(px(AX));
        car.setPivotY(px(AY));
        title = text(25, Ui.LIGHT, 0xFFFFFFFF);
        title.setLetterSpacing(-0.015f);
        title.setShadowLayer(px(4), 0, px(1), 0xBF000000);
        title.setEllipsize(TextUtils.TruncateAt.END);
        car.addView(title, lp(px(520), px(32), px(IDLE_X0), px(180)));
        actionBar = new ActionBar(this);
        car.addView(actionBar, lp(px(ACT), px(32), px(AX), px(AY + ACT)));
        root.addView(car, new FrameLayout.LayoutParams(-1, -1));

        // vista previa
        preview = new FrameLayout(this);
        header = text(13, Ui.MEDIUM, 0x8CFFFFFF);
        header.setLetterSpacing(0.06f);
        preview.addView(header, lp(px(600), px(20), 0, 0));
        chipsBox = new FrameLayout(this);
        preview.addView(chipsBox, lp(px(1008), px(CHIP_H), 0, px(24)));
        root.addView(preview, lp(px(1008), px(100), px(AX), px(PREV_Y)));

        footer = new FooterView(this);
        root.addView(footer, lp(px(500), px(24), px(AX), px(673)));

        ring = new FocusRing(this);
        root.addView(ring, new FrameLayout.LayoutParams(-1, -1));

        status = new StatusView(this);
        root.addView(status, lp(px(300), px(27), px(1144 - 300), px(36)));
        applyState(false);
    }

    // ------------------------------------------------------------ datos

    private void reloadApps() {
        bg.execute(() -> {
            try {
                AppRepository.Result r = repo.load();
                handler.post(() -> {
                    if (destroyed || root == null) return;
                    if (r.signature.equals(appsSig) && !apps.isEmpty()) return;
                    appsSig = r.signature;
                    onApps(r);
                });
            } catch (Throwable t) {
                Log.e(TAG, "reloadApps: " + t);
            }
        });
    }

    private void onApps(AppRepository.Result r) {
        String cur = idx < apps.size() ? apps.get(idx).pkg : lastPkg;
        apps = r.row;
        allApps = r.all;
        int n = 0;
        if (!focusFirst && cur != null) {
            for (int i = 0; i < apps.size(); i++) if (apps.get(i).pkg.equals(cur)) n = i;
        }
        idx = n;
        focusFirst = false;
        buildTiles();
        layoutCar(false);
        title.setText(apps.get(idx).label);
        settle();
        updateRing(false);
    }

    private void buildTiles() {
        for (TileView t : tiles) car.removeView(t);
        tiles = new TileView[apps.size()];
        for (int i = 0; i < tiles.length; i++) {
            TileView t = new TileView(this, apps.get(i));
            t.setPivotX(0);
            t.setPivotY(0);
            car.addView(t, i, lp(px(ACT), px(ACT), 0, 0));
            tiles[i] = t;
        }
    }

    private void loadUsage() {
        if (habits.builtAt > 0 && System.currentTimeMillis() - habits.builtAt < 10 * 60_000L) return;
        bg.execute(() -> {
            Habits hb = Habits.compute(this);
            handler.post(() -> {
                if (destroyed || root == null) return;
                habits = hb;
                if (!apps.isEmpty()) fillPreview(false);
            });
        });
    }

    private void maybeFetchWeather() {
        if (weatherBusy) return;
        if (weather != null && System.currentTimeMillis() - weather.fetchedAt < Weather.TTL) return;
        weatherBusy = true;
        bg.execute(() -> {
            Weather w = Weather.fetch(this);
            handler.post(() -> {
                weatherBusy = false;
                if (destroyed) return;
                if (w != null) weather = w;
                updateClock();
                if (root != null && !apps.isEmpty()) fillPreview(false);
            });
        });
    }

    private void updateClock() {
        if (status == null) return;
        String clock = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        boolean ok = weather != null && System.currentTimeMillis() - weather.fetchedAt < 6 * 3600 * 1000L;
        status.set(ok ? weather.temp + "°" : null, clock);
    }

    // ---------------------------------------------------------- layout

    private long dur() {
        return fast ? 90 : 180;
    }

    /** Carrusel: activo anclado en (136,153), inactivos alineados abajo a la derecha. */
    private void layoutCar(boolean anim) {
        float scIdle = IDLE / ACT;
        for (int j = 0; j < tiles.length; j++) {
            int k = j - idx;
            float x, y, s, a;
            if (k == 0) {
                x = AX;
                y = AY;
                s = 1f;
                a = 1f;
            } else {
                y = IDLE_Y;
                s = scIdle;
                x = k > 0 ? IDLE_X0 + (k - 1) * PITCH : AX - 15 - IDLE + (k + 1) * PITCH;
                a = x + IDLE <= 0 || x > 1290 ? 0f : 0.92f;
            }
            TileView t = tiles[j];
            t.setIdle(k != 0);
            t.animate().cancel();
            if (anim) {
                t.animate().translationX(px(x)).translationY(px(y)).scaleX(s).scaleY(s).alpha(a)
                        .setDuration(dur()).setInterpolator(Ui.CAM).start();
            } else {
                t.setTranslationX(px(x));
                t.setTranslationY(px(y));
                t.setScaleX(s);
                t.setScaleY(s);
                t.setAlpha(a);
            }
        }
    }

    private void animTo(View v, float ty, float sc, float al, boolean anim) {
        v.animate().cancel();
        if (anim) {
            v.animate().translationY(ty).scaleX(sc).scaleY(sc).alpha(al).setDuration(260)
                    .setInterpolator(Ui.CAM).start();
        } else {
            v.setTranslationY(ty);
            v.setScaleX(sc);
            v.setScaleY(sc);
            v.setAlpha(al);
        }
    }

    /** Estado A (barra arriba enfocada) o B (carrusel enfocado). */
    private void applyState(boolean anim) {
        boolean a = zone == ZTOP;
        animTo(bar, px(a ? BAR_A_Y : BAR_B_Y), a ? 1f : BAR_B_SCALE, a ? 1f : 0.75f, anim);
        animTo(car, a ? px(127) : 0f, a ? 0.78f : 1f, a ? 0.40f : 1f, anim);
        animTo(preview, a ? px(80) : 0f, 1f, a ? 0f : 1f, anim);
        animTo(footer, 0f, 1f, a ? 0f : 1f, anim);
        fnLabel.animate().cancel();
        fnLabel.setText(FN_NAMES[fidx]);
        fnLabel.setTranslationX(px(fidx * ICON_PITCH));
        if (anim) fnLabel.animate().alpha(a ? 1f : 0f).setDuration(200).start();
        else fnLabel.setAlpha(a ? 1f : 0f);
    }

    private void updateFocusViews() {
        for (int j = 0; j < FN_COUNT; j++) fns[j].setFocusState(zone == ZTOP && j == fidx);
        for (int j = 0; j < chipViews.size(); j++) chipViews.get(j).setFocusState(zone == ZCHIP && j == cidx);
    }

    private void updateRing(boolean anim) {
        if (ring == null) return;
        if (overlay == OV_LIB) {
            ring.hide();
        } else if (zone == ZCAR) {
            ring.setShape(px(AX), px(AY), px(ACT), px(ACT), px(2), anim);
        } else if (zone == ZTOP) {
            ring.setShape(px(AX) + fidx * px(ICON_PITCH), px(BAR_A_Y), px(ICON), px(ICON), px(ICON) / 2f, anim);
        } else {
            ring.setShape(px(AX) + cidx * px(CHIP_PITCH), px(PREV_Y + 24), px(CHIP_W), px(CHIP_H), px(3), anim);
        }
    }

    private void refreshAll(boolean animRing) {
        applyState(true);
        updateFocusViews();
        updateRing(animRing);
    }

    // ----------------------------------------------- hero + vista previa

    private void onFocusChanged() {
        AppEntry a = apps.get(idx);
        title.setText(a.label);
        layoutCar(true);
        chipsBox.animate().cancel();
        chipsBox.animate().alpha(0f).setDuration(fast ? 40 : 80).start();
        header.animate().cancel();
        header.animate().alpha(0f).setDuration(fast ? 40 : 80).start();
        handler.removeCallbacks(settleRun);
        handler.postDelayed(settleRun, 220);
    }

    /** Tras 220 ms en reposo: arte de fondo y chips (nada pesado mientras se mueve el d-pad). */
    private void settle() {
        handler.removeCallbacks(settleRun);
        if (apps.isEmpty() || root == null) return;
        final AppEntry a = apps.get(idx);
        fillPreview(true);
        if (a.library) {
            hero.setArt(null, 1f);
            return;
        }
        Bitmap cached = heroCache.get(a.pkg);
        if (cached != null) {
            hero.setArt(cached, artK(cached));
            return;
        }
        bg.execute(() -> {
            Bitmap small;
            Bitmap full = repo.loadBanner(a);
            if (full != null) {
                small = Bitmap.createScaledBitmap(full, 160, 90, true);
            } else {
                small = Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888);
                small.eraseColor(a.bg | 0xFF000000);
            }
            final Bitmap sm = small;
            handler.post(() -> {
                if (destroyed || root == null) return;
                heroCache.put(a.pkg, sm);
                if (idx < apps.size() && apps.get(idx) == a) hero.setArt(sm, artK(sm));
            });
        });
    }

    /** Imágenes claras (banner blanco) se atenúan para que el fondo no se vea lavado. */
    private static float artK(Bitmap b) {
        long sum = 0;
        int n = 0;
        for (int y = 0; y < b.getHeight(); y += 4) {
            for (int x = 0; x < b.getWidth(); x += 4) {
                int c = b.getPixel(x, y);
                sum += (((c >> 16) & 255) * 299 + ((c >> 8) & 255) * 587 + (c & 255) * 114) / 1000;
                n++;
            }
        }
        float lum = n == 0 ? 0 : sum / (255f * n);
        return lum > 0.45f ? Math.max(0.3f, 1f - (lum - 0.45f) * 1.6f) : 1f;
    }

    private void fillPreview(boolean fade) {
        if (apps.isEmpty() || chipsBox == null) return;
        AppEntry a = apps.get(idx);
        chipsBox.removeAllViews();
        chipViews.clear();
        chipData.clear();
        chipApps.clear();
        boolean clima = WEATHER_PKG.equals(a.pkg);
        header.setText(clima ? "PRONÓSTICO" : "LO QUE USAS A ESTA HORA");
        if (clima) {
            if (weather != null) {
                for (String[] f : weather.forecast) {
                    chipData.add(new String[]{f[0], f[1]});
                    chipApps.add(null);
                }
            }
        } else {
            for (String p : habits.order) {
                if (chipData.size() >= 4) break;
                if (p.equals(a.pkg) || AppRepository.ALWAYS_HIDDEN.contains(p)
                        || Arrays.asList(AppRepository.DEFAULT_HIDDEN).contains(p)) continue;
                AppEntry t = null;
                for (AppEntry x : allApps) if (x.pkg.equals(p)) t = x;
                if (t == null) continue;
                chipData.add(new String[]{t.label, habits.meta.get(p)});
                chipApps.add(t);
            }
        }
        for (int i = 0; i < chipData.size(); i++) {
            ChipView v = new ChipView(this, chipData.get(i)[0], chipData.get(i)[1]);
            chipsBox.addView(v, lp(px(CHIP_W), px(CHIP_H), (int) (i * px(CHIP_PITCH)), 0));
            chipViews.add(v);
        }
        boolean has = !chipData.isEmpty();
        header.setVisibility(has ? View.VISIBLE : View.INVISIBLE);
        if (cidx >= chipData.size()) cidx = Math.max(0, chipData.size() - 1);
        if (zone == ZCHIP && !has) {
            zone = ZCAR;
            refreshAll(true);
        }
        updateFocusViews();
        chipsBox.animate().cancel();
        header.animate().cancel();
        if (fade) {
            chipsBox.setAlpha(0f);
            header.setAlpha(0f);
            chipsBox.animate().alpha(1f).setDuration(120).start();
            header.animate().alpha(1f).setDuration(120).start();
        } else {
            chipsBox.setAlpha(1f);
            header.setAlpha(1f);
        }
    }

    // ------------------------------------------------------------ teclas

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
        boolean dir = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (e.getAction() == KeyEvent.ACTION_UP) onBack();
            return true;
        }
        if (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_INFO) {
            if (e.getAction() == KeyEvent.ACTION_UP) openOptionsForFocus();
            return true;
        }
        if (ok) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) longHandled = false;
                else if (e.isLongPress() && !longHandled) {
                    longHandled = true;
                    onLongOk();
                }
            } else if (e.getAction() == KeyEvent.ACTION_UP) {
                if (!longHandled) onOk();
                longHandled = false;
            }
            return true;
        }
        if (dir) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                fast = e.getRepeatCount() > 0;
                move(code);
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private void onBack() {
        if (overlay != OV_NONE) {
            closeOverlays();
        } else if (zone != ZCAR) {
            zone = ZCAR;
            refreshAll(true);
        }
    }

    /** Estado del foco; si cambia al mover, suena el clic de navegación del sistema (como el launcher anterior). */
    private long focusKey() {
        return ((long) overlay << 56) ^ ((long) zone << 48) ^ ((long) idx << 36) ^ ((long) fidx << 30)
                ^ ((long) cidx << 24) ^ ((long) libIdx << 12) ^ ((long) inpIdx << 6) ^ optIdx;
    }

    private AudioManager audio;

    private void move(int code) {
        long before = focusKey();
        moveInner(code);
        if (focusKey() != before) {
            if (audio == null) audio = (AudioManager) getSystemService(AUDIO_SERVICE);
            int fx = code == KeyEvent.KEYCODE_DPAD_LEFT ? AudioManager.FX_FOCUS_NAVIGATION_LEFT
                    : code == KeyEvent.KEYCODE_DPAD_RIGHT ? AudioManager.FX_FOCUS_NAVIGATION_RIGHT
                    : code == KeyEvent.KEYCODE_DPAD_UP ? AudioManager.FX_FOCUS_NAVIGATION_UP
                    : AudioManager.FX_FOCUS_NAVIGATION_DOWN;
            audio.playSoundEffect(fx); // respeta "Sonidos del sistema" en Ajustes
        }
    }

    private void moveInner(int code) {
        if (overlay == OV_LIB) {
            moveLib(code);
            return;
        }
        if (overlay == OV_INPUTS) {
            moveInputs(code);
            return;
        }
        if (overlay == OV_OPT) {
            moveOpt(code);
            return;
        }
        if (apps.isEmpty()) return;
        boolean l = code == KeyEvent.KEYCODE_DPAD_LEFT, r = code == KeyEvent.KEYCODE_DPAD_RIGHT,
                u = code == KeyEvent.KEYCODE_DPAD_UP, d = code == KeyEvent.KEYCODE_DPAD_DOWN;
        if (zone == ZCAR) {
            if (r && idx < apps.size() - 1) {
                idx++;
                onFocusChanged();
            } else if (l && idx > 0) {
                idx--;
                onFocusChanged();
            } else if (u) {
                zone = ZTOP;
                refreshAll(true);
            } else if (d) {
                if (handler.hasCallbacks(settleRun)) settle();
                if (!chipViews.isEmpty()) {
                    zone = ZCHIP;
                    cidx = 0;
                    refreshAll(true);
                }
            }
        } else if (zone == ZTOP) {
            if (r && fidx < FN_COUNT - 1) {
                fidx++;
                applyState(true);
                updateFocusViews();
                updateRing(true);
            } else if (l && fidx > 0) {
                fidx--;
                applyState(true);
                updateFocusViews();
                updateRing(true);
            } else if (d) {
                zone = ZCAR;
                refreshAll(true);
            }
        } else {
            if (r && cidx < chipViews.size() - 1) {
                cidx++;
                updateFocusViews();
                updateRing(true);
            } else if (l && cidx > 0) {
                cidx--;
                updateFocusViews();
                updateRing(true);
            } else if (u) {
                zone = ZCAR;
                refreshAll(true);
            }
        }
    }

    private void onOk() {
        if (overlay == OV_LIB) {
            if (libIdx < libApps.size()) launch(libApps.get(libIdx));
            return;
        }
        if (overlay == OV_INPUTS) {
            if (inpIdx < inpList.size()) selectInput(inpList.get(inpIdx));
            return;
        }
        if (overlay == OV_OPT) {
            optOk();
            return;
        }
        if (apps.isEmpty()) return;
        AppEntry a = apps.get(idx);
        if (zone == ZCAR) {
            if (a.library) openLibrary();
            else launch(a);
        } else if (zone == ZTOP) {
            runFn(fidx);
        } else {
            AppEntry t = cidx < chipApps.size() ? chipApps.get(cidx) : null;
            launch(t != null ? t : a);
        }
    }

    private void onLongOk() {
        if (overlay == OV_LIB && libIdx < libApps.size()) {
            details(libApps.get(libIdx));
        } else {
            openOptionsForFocus();
        }
    }

    // ----------------------------------------------------------- acciones

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void launch(AppEntry a) {
        if (a == null || a.library) return;
        try {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(a.pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(a.pkg);
            if (i == null && a.cn != null) {
                i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                        .setComponent(a.cn);
            }
            if (i == null) {
                toast("No se pudo abrir " + a.label);
                return;
            }
            prefs.edit().putLong("t_" + a.pkg, System.currentTimeMillis()).commit();
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Log.w(TAG, "launch " + a.pkg + ": " + t);
            toast("No se pudo abrir " + a.label);
        }
    }

    private void details(AppEntry a) {
        if (a == null || a.library) return;
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.pkg, null));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast("No se pudo abrir los detalles de la app");
        }
    }

    private void runFn(int f) {
        try {
            Intent i;
            switch (f) {
                case 0:
                    openInputs();
                    return;
                case 1:
                    i = new Intent(Settings.ACTION_WIFI_SETTINGS);
                    break;
                case 2:
                    i = new Intent(Settings.ACTION_SETTINGS);
                    break;
                default:
                    startDream();
                    return;
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Log.w(TAG, "fn " + f + ": " + t);
            toast("No se pudo abrir " + FN_NAMES[f]);
        }
    }

    private void startDream() {
        try {
            Intent i = new Intent().setClassName("com.android.systemui", "com.android.systemui.Somnambulator");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Settings.ACTION_DREAM_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable t2) {
                toast("No se pudo abrir el protector de pantalla");
            }
        }
    }

    // --------------------------------------------------------- Entradas

    private void openInputs() {
        inpList.clear();
        try {
            TvInputManager tm = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
            for (TvInputInfo info : tm.getTvInputList()) if (info.isPassthroughInput()) inpList.add(info);
        } catch (Throwable t) {
            Log.w(TAG, "TvInputManager: " + t);
        }
        if (inpList.isEmpty()) {
            try {
                Intent i = new Intent(Settings.ACTION_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable t) {
                toast("No hay entradas disponibles");
            }
            return;
        }
        overlay = OV_INPUTS;
        inpIdx = 0;
        int n = inpList.size();
        inpView = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFA0A1222);
        g.setCornerRadius(px(3));
        inpView.setBackground(g);
        inpRows.clear();
        for (int i = 0; i < n; i++) {
            TvInputInfo info = inpList.get(i);
            CharSequence lbl = info.loadCustomLabel(this);
            if (lbl == null || lbl.length() == 0) lbl = info.loadLabel(this);
            OptRow r = new OptRow(this, String.valueOf(lbl));
            inpView.addView(r, lp(px(224), px(40), px(8), px(8) + i * px(44)));
            inpRows.add(r);
        }
        root.addView(inpView, lp(px(240), px(16) + n * px(44) - px(4), px(AX), px(BAR_A_Y + ICON + 40)));
        inpView.setAlpha(0f);
        inpView.animate().alpha(1f).setDuration(120).start();
        focusInput();
    }

    private void focusInput() {
        for (int i = 0; i < inpRows.size(); i++) inpRows.get(i).setFocusState(i == inpIdx);
    }

    private void moveInputs(int code) {
        if (code == KeyEvent.KEYCODE_DPAD_DOWN && inpIdx < inpRows.size() - 1) inpIdx++;
        else if (code == KeyEvent.KEYCODE_DPAD_UP && inpIdx > 0) inpIdx--;
        else if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
            closeOverlays();
            return;
        }
        focusInput();
    }

    private void selectInput(TvInputInfo info) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(info.getId()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            closeOverlays();
        } catch (Throwable t) {
            Log.w(TAG, "entrada " + info.getId() + ": " + t);
            toast("No se pudo abrir la entrada");
        }
    }

    // ------------------------------------------------------- Opciones

    private void openOptionsForFocus() {
        if (overlay != OV_NONE || zone != ZCAR || apps.isEmpty()) return;
        AppEntry a = apps.get(idx);
        if (a.library) return;
        openOptions(a);
    }

    private void openOptions(AppEntry a) {
        optApp = a;
        overlay = OV_OPT;
        optIds.clear();
        optIds.add(0);
        optIds.add(1);
        boolean system = false;
        try {
            ApplicationInfo ai = getPackageManager().getApplicationInfo(a.pkg, 0);
            system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
        } catch (Throwable ignored) {
        }
        if (!system) optIds.add(2);
        optIds.add(3);
        String[] names = {"Abrir", "Información de la app", "Desinstalar", "Mover al inicio"};
        optView = new FrameLayout(this);
        optView.setBackgroundColor(0xE60A1222);
        TextView t = text(19, Ui.LIGHT, 0xFFFFFFFF);
        t.setText(a.label);
        t.setEllipsize(TextUtils.TruncateAt.END);
        optView.addView(t, lp(px(232), px(26), px(24), px(32)));
        optRows.clear();
        for (int i = 0; i < optIds.size(); i++) {
            OptRow r = new OptRow(this, names[optIds.get(i)]);
            optView.addView(r, lp(px(232), px(40), px(24), px(88) + i * px(44)));
            optRows.add(r);
        }
        optIdx = 0;
        focusOpt();
        root.addView(optView, lp(px(280), px(720), px(1000), 0));
        optView.setTranslationX(px(280));
        optView.animate().translationX(0f).setDuration(180).setInterpolator(Ui.CAM).start();
    }

    private void focusOpt() {
        for (int i = 0; i < optRows.size(); i++) optRows.get(i).setFocusState(i == optIdx);
    }

    private void moveOpt(int code) {
        if (code == KeyEvent.KEYCODE_DPAD_DOWN && optIdx < optRows.size() - 1) optIdx++;
        else if (code == KeyEvent.KEYCODE_DPAD_UP && optIdx > 0) optIdx--;
        else if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
            closeOverlays();
            return;
        }
        focusOpt();
    }

    private void optOk() {
        AppEntry a = optApp;
        int id = optIdx < optIds.size() ? optIds.get(optIdx) : 0;
        closeOverlays();
        if (a == null) return;
        if (id == 0) {
            launch(a);
        } else if (id == 1) {
            details(a);
        } else if (id == 2) {
            try {
                Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pkg));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable t) {
                toast("No se pudo desinstalar");
            }
        } else {
            prefs.edit().putLong("t_" + a.pkg, System.currentTimeMillis()).commit();
            appsSig = "";
            focusFirst = true;
            reloadApps();
        }
    }

    // -------------------------------------------------------- Biblioteca

    private void openLibrary() {
        overlay = OV_LIB;
        libApps = new ArrayList<>(allApps);
        libIdx = 0;
        libScroll = 0;
        libView = new FrameLayout(this);
        libView.setBackground(new ColorDrawable(0xF5000B21));
        TextView t = text(24, Ui.LIGHT, 0xFFFFFFFF);
        t.setText("Biblioteca");
        libView.addView(t, lp(px(400), px(32), px(48), px(30)));
        libContent = new FrameLayout(this);
        libView.addView(libContent, new FrameLayout.LayoutParams(-1, -1));
        libTiles.clear();
        final int cols = 8;
        for (int i = 0; i < libApps.size(); i++) {
            AppEntry a = libApps.get(i);
            int cx = px(48 + (i % cols) * 148 + 56), cy = px(104 + (i / cols) * 156 + 56);
            TileView tv = new TileView(this, a);
            tv.setScaleX(112f / ACT);
            tv.setScaleY(112f / ACT);
            tv.setIdle(true);
            libContent.addView(tv, lp(px(ACT), px(ACT), cx - px(ACT) / 2, cy - px(ACT) / 2));
            libTiles.add(tv);
            TextView l = text(14, Ui.REGULAR, 0xCCFFFFFF);
            l.setGravity(Gravity.CENTER);
            l.setEllipsize(TextUtils.TruncateAt.END);
            l.setText(a.label);
            libContent.addView(l, lp(px(140), px(20), cx - px(70), cy + px(68)));
        }
        root.addView(libView, new FrameLayout.LayoutParams(-1, -1));
        libView.setAlpha(0f);
        libView.animate().alpha(1f).setDuration(160).setInterpolator(Ui.CAM).start();
        ring.hide();
        focusLib(false);
    }

    private void focusLib(boolean anim) {
        float base = 112f / ACT;
        for (int i = 0; i < libTiles.size(); i++) {
            TileView t = libTiles.get(i);
            boolean f = i == libIdx;
            t.setFocusRing(f);
            float s = f ? base * 1.12f : base;
            t.animate().cancel();
            if (anim) t.animate().scaleX(s).scaleY(s).setDuration(fast ? 70 : 140).setInterpolator(Ui.CAM).start();
            else {
                t.setScaleX(s);
                t.setScaleY(s);
            }
        }
        int rowN = libIdx / 8;
        if (rowN < libScroll) libScroll = rowN;
        else if (rowN > libScroll + 2) libScroll = rowN - 2;
        float ty = -libScroll * px(156);
        libContent.animate().cancel();
        if (anim) libContent.animate().translationY(ty).setDuration(fast ? 90 : 180).setInterpolator(Ui.CAM).start();
        else libContent.setTranslationY(ty);
    }

    private void moveLib(int code) {
        int n = libApps.size();
        if (n == 0) return;
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT && libIdx < n - 1) libIdx++;
        else if (code == KeyEvent.KEYCODE_DPAD_LEFT && libIdx > 0) libIdx--;
        else if (code == KeyEvent.KEYCODE_DPAD_DOWN) libIdx = Math.min(n - 1, libIdx + 8);
        else if (code == KeyEvent.KEYCODE_DPAD_UP) libIdx = Math.max(0, libIdx - 8);
        else return;
        focusLib(true);
    }

    private void closeOverlays() {
        if (libView != null) {
            root.removeView(libView);
            libView = null;
            libContent = null;
            libTiles.clear();
        }
        if (inpView != null) {
            root.removeView(inpView);
            inpView = null;
            inpRows.clear();
        }
        if (optView != null) {
            root.removeView(optView);
            optView = null;
            optRows.clear();
        }
        overlay = OV_NONE;
        if (ring != null) updateRing(false);
    }

    // --------------------------------------------------------- ciclo de vida

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        focusFirst = true;
        zone = ZCAR;
        if (root == null) return;
        closeOverlays();
        if (!apps.isEmpty()) {
            idx = 0;
            layoutCar(true);
            title.setText(apps.get(0).label);
            settle();
        }
        refreshAll(false);
        appsSig = "";
        reloadApps();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (root == null) {
            focusFirst = true;
            buildUi();
            setContentView(root);
            updateClock();
            reloadApps();
        }
        loadUsage();
        if (!receiverOn) {
            IntentFilter pf = new IntentFilter();
            pf.addAction(Intent.ACTION_PACKAGE_ADDED);
            pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
            pf.addAction(Intent.ACTION_PACKAGE_REPLACED);
            pf.addDataScheme("package");
            registerReceiver(receiver, pf);
            IntentFilter tf = new IntentFilter(Intent.ACTION_TIME_TICK);
            tf.addAction(Intent.ACTION_TIME_CHANGED);
            tf.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            registerReceiver(receiver, tf);
            receiverOn = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (root == null) return;
        waves.start();
        ring.startBreath();
        updateClock();
        reloadApps();
        maybeFetchWeather();
    }

    @Override
    protected void onPause() {
        if (waves != null) waves.stop();
        if (ring != null) ring.stopBreath();
        super.onPause();
    }

    /** Suelta vistas y cachés al pasar a segundo plano (se reconstruye en onStart). */
    private void tearDown() {
        handler.removeCallbacks(settleRun);
        closeOverlays();
        if (idx < apps.size()) lastPkg = apps.get(idx).pkg;
        setContentView(new View(this));
        root = null;
        waves = null;
        hero = null;
        ring = null;
        car = null;
        bar = null;
        preview = null;
        chipsBox = null;
        status = null;
        tiles = new TileView[0];
        chipViews.clear();
        apps = new ArrayList<>();
        allApps = new ArrayList<>();
        appsSig = "";
        zone = ZCAR;
        heroCache.evictAll();
        bg.execute(() -> repo.clear());
        handler.postDelayed(() -> Runtime.getRuntime().gc(), 600);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN) heroCache.evictAll();
    }

    /** true cuando abrimos otra app: al pasar a segundo plano cerramos el proceso para no ocupar RAM. */
    private boolean exitOnStop;

    @Override
    public void startActivity(Intent intent) {
        String target = intent.getComponent() != null ? intent.getComponent().getPackageName() : intent.getPackage();
        if (target == null || !target.equals(getPackageName())) exitOnStop = true;
        super.startActivity(intent);
    }

    @Override
    protected void onStop() {
        if (waves != null) waves.stop();
        tearDown();
        if (receiverOn) {
            unregisterReceiver(receiver);
            receiverOn = false;
        }
        super.onStop();
        if (exitOnStop && !isChangingConfigurations()) {
            exitOnStop = false;
            // Cerrar el proceso un momento después; el Home se vuelve a crear (~1.3 s) al regresar.
            handler.postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 400);
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        handler.removeCallbacksAndMessages(null);
        bg.shutdown();
        super.onDestroy();
    }
}
