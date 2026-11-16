package com.darian.tvhome;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.LruCache;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.darian.tvhome.Ui.px;

/** Home propio: fila de apps, barra superior, tarjeta y sugerencias. */
public class MainActivity extends Activity {
    static final String TAG = "TvHome";
    static final int ZROW = 0, ZTOP = 1, ZPANEL = 2;
    static final int OV_NONE = 0, OV_LIB = 1, OV_INPUTS = 2;
    static final float W = 112, GAP = 4, STEP = W + GAP, BIG = 168, EXTRA = BIG - W;
    static final int FN_COUNT = 4;
    static final String[] FN_NAMES = {"Entradas", "Wi-Fi", "Ajustes", "Protector"};
    static final int[] FN_ICONS = {Icons.INPUT, Icons.WIFI, Icons.GEAR, Icons.POWER};
    static final String WEATHER_PKG = "io.github.sumyabazar1.weather";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private boolean destroyed;
    private String lastPkg;

    // datos
    private AppRepository repo;
    private List<AppEntry> apps = new ArrayList<>();
    private List<AppEntry> allApps = new ArrayList<>();
    private String appsSig = "";
    private Habits habits = new Habits();
    private Weather weather;
    private boolean weatherBusy;
    private Map<String, Long> usage = new HashMap<>();
    private final LruCache<String, Bitmap> banners = new LruCache<>(3);

    // vistas
    private FrameLayout root, row, panel;
    private WaveView waves;
    private TintView tint;
    private TileView[] tiles = new TileView[0];
    private TextView label, sub, fnLabel, sugHeader;
    private FnButton[] fns = new FnButton[FN_COUNT];
    private StatusView status;
    private CardView card;
    private FrameLayout sugList;
    private final List<SugRow> sugRows = new ArrayList<>();
    private final List<AppEntry> sugItems = new ArrayList<>();
    private final List<String> sugTitles = new ArrayList<>();

    // estado
    private int idx = 0, zone = ZROW, fidx = 0, pidx = 0, overlay = OV_NONE;
    private boolean fast, longHandled;

    // overlays
    private FrameLayout libView, libContent, inpView;
    private final List<TileView> libTiles = new ArrayList<>();
    private List<AppEntry> libApps = new ArrayList<>();
    private int libIdx, libScroll;
    private final List<SugRow> inpRows = new ArrayList<>();
    private final List<TvInputInfo> inpList = new ArrayList<>();
    private int inpIdx;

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

    private final Runnable swapRun = new Runnable() {
        @Override
        public void run() {
            if (apps.isEmpty()) return;
            fillPanel();
            panel.animate().alpha(1f).translationY(0f).setDuration(fast ? 100 : 180)
                    .setInterpolator(Ui.EASE).start();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        repo = new AppRepository(this);
        weather = Weather.cached(this);
        buildUi();
        setContentView(root);
        updateClock();
        reloadApps();
    }

    // ---------------------------------------------------------------- UI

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
        root.setBackgroundColor(0xFF061A48);
        waves = new WaveView(this);
        root.addView(waves, new FrameLayout.LayoutParams(-1, -1));
        tint = new TintView(this);
        root.addView(tint, new FrameLayout.LayoutParams(-1, -1));

        // barra superior
        for (int i = 0; i < FN_COUNT; i++) {
            fns[i] = new FnButton(this, FN_ICONS[i]);
            root.addView(fns[i], lp(px(40), px(40), px(48 + i * 48), px(20)));
        }
        fnLabel = text(14, Ui.MEDIUM, 0xFFFFFFFF);
        fnLabel.setAlpha(0f);
        root.addView(fnLabel, lp(px(200), px(20), px(48), px(66)));
        status = new StatusView(this);
        root.addView(status, lp(px(400), px(40), px(1280 - 48 - 400), px(20)));

        // fila de apps
        row = new FrameLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int rp = TileView.pad();
        root.addView(row, lp(px(1232) + rp, px(170) + 2 * rp, px(48) - rp, px(80) - rp));
        label = text(24, Ui.LIGHT, 0xFFFFFFFF);
        sub = text(15, Ui.REGULAR, 0x99FFFFFF);
        row.addView(label, lp(px(520), px(30), rp, px(122) + rp));
        row.addView(sub, lp(px(520), px(20), rp, px(154) + rp));

        // panel
        panel = new FrameLayout(this);
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        root.addView(panel, lp(px(576 + 32 + 560) + rp, px(324) + 2 * rp, px(48) - rp, px(290) - rp));
        card = new CardView(this);
        panel.addView(card, lp(px(576) + 2 * rp, px(324) + 2 * rp, 0, 0));
        sugHeader = text(13, Ui.MEDIUM, 0x8CFFFFFF);
        sugHeader.setText("SUGERENCIAS");
        sugHeader.setLetterSpacing(0.06f);
        sugHeader.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(sugHeader, lp(px(500), px(24), px(576 + 32 + 20) + rp, rp));
        sugList = new FrameLayout(this);
        sugList.setClipChildren(false);
        panel.addView(sugList, lp(px(560), px(300), px(576 + 32) + rp, px(24) + rp));
    }

    private void buildTiles() {
        for (TileView t : tiles) row.removeView(t);
        tiles = new TileView[apps.size()];
        for (int i = 0; i < tiles.length; i++) {
            TileView t = new TileView(this, apps.get(i));
            t.setPivotX(0);
            t.setPivotY(0);
            row.addView(t, i, lp(px(BIG) + 2 * TileView.pad(), px(BIG) + 2 * TileView.pad(), 0, 0));
            tiles[i] = t;
        }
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
        idx = 0;
        if (cur != null) {
            for (int i = 0; i < apps.size(); i++) {
                if (apps.get(i).pkg.equals(cur)) idx = i;
            }
        }
        buildTiles();
        layoutAll(false);
        fillPanel();
        tint.setColor(apps.get(idx).accent);
    }

    private void loadUsage() {
        if (habits.builtAt > 0 && System.currentTimeMillis() - habits.builtAt < 10 * 60_000L) return;
        bg.execute(() -> {
            Habits hb = Habits.compute(this);
            handler.post(() -> {
                if (destroyed) return;
                habits = hb;
                refreshPanel();
            });
        });
        bg.execute(() -> {
            Map<String, Long> m = new HashMap<>();
            try {
                AppOpsManager ao = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
                int mode = ao.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                        android.os.Process.myUid(), getPackageName());
                if (mode == AppOpsManager.MODE_ALLOWED) {
                    UsageStatsManager u = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
                    long now = System.currentTimeMillis();
                    List<UsageStats> l = u.queryUsageStats(UsageStatsManager.INTERVAL_YEARLY,
                            now - 365L * 86400000L, now);
                    if (l != null) {
                        for (UsageStats s : l) {
                            long t = s.getLastTimeUsed();
                            Long o = m.get(s.getPackageName());
                            if (t > 0 && (o == null || t > o)) m.put(s.getPackageName(), t);
                        }
                    }
                } else {
                    Log.i(TAG, "UsageStats no concedido (appops set com.darian.tvhome GET_USAGE_STATS allow)");
                }
            } catch (Throwable t) {
                Log.w(TAG, "usage: " + t);
            }
            handler.post(() -> {
                if (destroyed) return;
                usage = m;
                if (!apps.isEmpty()) sub.setText(subFor(apps.get(idx)));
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
                refreshPanel();
            });
        });
    }

    private String subFor(AppEntry a) {
        if (a.library) return allApps.size() + " apps";
        if (WEATHER_PKG.equals(a.pkg) && weather != null) return weather.temp + "° · " + weather.desc;
        Long t = usage.get(a.pkg);
        return t == null ? "" : ago(System.currentTimeMillis() - t);
    }

    static String ago(long ms) {
        long min = ms / 60000;
        if (min < 1) return "Ahora";
        if (min < 60) return "Hace " + min + " min";
        long h = min / 60;
        if (h < 24) return "Hace " + h + " h";
        long d = h / 24;
        if (d == 1) return "Ayer";
        if (d < 7) return "Hace " + d + " días";
        if (d < 30) {
            long w = d / 7;
            return "Hace " + w + (w == 1 ? " semana" : " semanas");
        }
        long mo = d / 30;
        return "Hace " + mo + (mo == 1 ? " mes" : " meses");
    }

    private void updateClock() {
        if (status == null) return;
        String clock = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        boolean ok = weather != null && System.currentTimeMillis() - weather.fetchedAt < 6 * 3600 * 1000L;
        status.set(ok ? weather.temp + "°" : null, clock);
    }

    // ----------------------------------------------------------- layout

    private long dur() {
        return fast ? 70 : 140;
    }

    private void layoutAll(boolean anim) {
        layoutRow(anim);
        layoutFocus();
    }

    private void layoutRow(boolean anim) {
        int n = tiles.length;
        if (n == 0) return;
        float off = Math.max(0, idx - 1) * STEP;
        float pd = TileView.pad();
        for (int j = 0; j < n; j++) {
            float x = j * STEP + (j > idx ? EXTRA : 0) - off;
            float s = j == idx ? 1f : W / BIG;
            float a = x < -W ? 0f : 1f;
            float z = 0f;
            TileView t = tiles[j];
            t.setFocusRing(j == idx && zone == ZROW);
            t.animate().cancel();
            if (anim) {
                t.animate().translationX(px(x) - pd * s + pd).translationY(-pd * s + pd).scaleX(s).scaleY(s).alpha(a).translationZ(z)
                        .setDuration(dur()).setInterpolator(Ui.EASE).start();
            } else {
                t.setTranslationX(px(x) - pd * s + pd);
                t.setTranslationY(-pd * s + pd);
                t.setScaleX(s);
                t.setScaleY(s);
                t.setAlpha(a);
                t.setTranslationZ(z);
            }
        }
        float lx = px(idx * STEP - off + BIG + 16);
        float la = zone == ZTOP ? 0f : 1f;
        label.animate().cancel();
        sub.animate().cancel();
        if (anim) {
            label.animate().translationX(lx).alpha(la).setDuration(fast ? 90 : 160).setInterpolator(Ui.EASE).start();
            sub.animate().translationX(lx).alpha(la).setDuration(fast ? 90 : 160).setInterpolator(Ui.EASE).start();
        } else {
            label.setTranslationX(lx);
            sub.setTranslationX(lx);
            label.setAlpha(la);
            sub.setAlpha(la);
        }
        float ra = zone == ZTOP ? 0.55f : 1f;
        row.animate().cancel();
        if (anim) row.animate().alpha(ra).setDuration(160).setInterpolator(Ui.EASE).start();
        else row.setAlpha(ra);
    }

    private void layoutFocus() {
        for (int j = 0; j < FN_COUNT; j++) fns[j].setFocusState(zone == ZTOP && j == fidx);
        if (zone == ZTOP) {
            fnLabel.setText(FN_NAMES[fidx]);
            fnLabel.setTranslationX(px(fidx * 48));
            fnLabel.animate().alpha(1f).setDuration(120).start();
        } else {
            fnLabel.animate().alpha(0f).setDuration(120).start();
        }
        boolean cf = zone == ZPANEL && pidx == 0;
        card.setFocusState(cf);
        card.animate().cancel();
        card.animate().translationZ(0f).setDuration(120).start();
        for (int j = 0; j < sugRows.size(); j++) {
            sugRows.get(j).setFocusState(zone == ZPANEL && pidx == j + 1);
        }
    }

    // ------------------------------------------------------------ panel

    private void onFocusedAppChanged(boolean animate) {
        AppEntry a = apps.get(idx);
        tint.setColor(a.accent);
        label.setText(a.label);
        sub.setText(subFor(a));
        handler.removeCallbacks(swapRun);
        if (!animate) {
            swapRun.run();
            return;
        }
        panel.animate().cancel();
        panel.animate().alpha(0f).translationY(px(8)).setDuration(fast ? 60 : 100)
                .setInterpolator(Ui.EASE).start();
        handler.postDelayed(swapRun, fast ? 120 : 110);
    }

    /** Re-llena el panel sin animación de cambio (llegaron datos nuevos). */
    private void refreshPanel() {
        if (apps.isEmpty()) return;
        sub.setText(subFor(apps.get(idx)));
        fillPanel();
    }

    private void fillPanel() {
        if (apps.isEmpty()) return;
        final AppEntry a = apps.get(idx);
        label.setText(a.label);
        sub.setText(subFor(a));

        if (a.library) {
            card.set(CardView.LIBRARY, a.accent, a.bg, null, "", -1f);
        } else {
            card.set(CardView.BANNER, a.accent, a.bg, a.icon, "", -1f);
            Bitmap cached = banners.get(a.pkg);
            if (cached != null) {
                card.setBanner(cached);
            } else {
                bg.execute(() -> {
                    Bitmap bm = repo.loadBanner(a);
                    if (bm == null) return;
                    banners.put(a.pkg, bm);
                    handler.post(() -> {
                        if (!destroyed && idx < apps.size() && apps.get(idx) == a) card.setBanner(bm);
                    });
                });
            }
        }

        // sugerencias
        sugList.removeAllViews();
        sugRows.clear();
        sugItems.clear();
        sugTitles.clear();
        boolean clima = WEATHER_PKG.equals(a.pkg);
        sugHeader.setText(clima ? "PRONÓSTICO" : "LO QUE USAS A ESTA HORA");
        if (clima) {
            if (weather != null) for (String[] f : weather.forecast) addSug(f[0], f[1], null);
        } else {
            for (String p : habits.order) {
                if (sugRows.size() >= 4) break;
                if (p.equals(a.pkg)) continue;
                AppEntry t = null;
                for (AppEntry x : allApps) if (x.pkg.equals(p)) t = x;
                if (t == null || AppRepository.ALWAYS_HIDDEN.contains(p)
                        || java.util.Arrays.asList(AppRepository.DEFAULT_HIDDEN).contains(p)) continue;
                addSug(t.label, habits.meta.get(p), t);
            }
        }
        boolean has = !sugRows.isEmpty();
        sugHeader.setVisibility(has ? View.VISIBLE : View.INVISIBLE);
        if (pidx > sugRows.size()) pidx = sugRows.size();
        if (zone == ZPANEL && pidx > 0 && !has) pidx = 0;
        layoutFocus();
    }

    private void addSug(String title, String meta, AppEntry it) {
        SugRow r = new SugRow(this, title, meta);
        int i = sugRows.size();
        sugList.addView(r, lp(px(560), px(52), 0, i * px(58)));
        sugRows.add(r);
        sugItems.add(it);
        sugTitles.add(title);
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
        } else if (zone != ZROW) {
            zone = ZROW;
            layoutAll(true);
        }
    }

    private void move(int code) {
        if (overlay == OV_LIB) {
            moveLib(code);
            return;
        }
        if (overlay == OV_INPUTS) {
            moveInputs(code);
            return;
        }
        if (apps.isEmpty()) return;
        boolean l = code == KeyEvent.KEYCODE_DPAD_LEFT, r = code == KeyEvent.KEYCODE_DPAD_RIGHT,
                u = code == KeyEvent.KEYCODE_DPAD_UP, d = code == KeyEvent.KEYCODE_DPAD_DOWN;
        int n = sugRows.size();
        if (zone == ZROW) {
            if (r && idx < apps.size() - 1) {
                idx++;
                layoutAll(true);
                onFocusedAppChanged(true);
            } else if (l && idx > 0) {
                idx--;
                layoutAll(true);
                onFocusedAppChanged(true);
            } else if (u) {
                zone = ZTOP;
                layoutAll(true);
            } else if (d) {
                zone = ZPANEL;
                pidx = 0;
                layoutAll(true);
            }
        } else if (zone == ZTOP) {
            if (r && fidx < FN_COUNT - 1) {
                fidx++;
                layoutFocus();
            } else if (l && fidx > 0) {
                fidx--;
                layoutFocus();
            } else if (d) {
                zone = ZROW;
                layoutAll(true);
            }
        } else {
            if (pidx == 0) {
                if (u) {
                    zone = ZROW;
                    layoutAll(true);
                } else if (r && n > 0) {
                    pidx = 1;
                    layoutFocus();
                }
            } else {
                if (l) {
                    pidx = 0;
                    layoutFocus();
                } else if (d && pidx < n) {
                    pidx++;
                    layoutFocus();
                } else if (u) {
                    if (pidx > 1) pidx--;
                    else zone = ZROW;
                    layoutAll(true);
                }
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
        if (apps.isEmpty()) return;
        AppEntry a = apps.get(idx);
        if (zone == ZROW) {
            if (a.library) openLibrary();
            else launch(a);
        } else if (zone == ZTOP) {
            runFn(fidx);
        } else if (pidx == 0) {
            if (a.library) {
                openLibrary();
                return;
            }
            launch(a);
        } else {
            int i = pidx - 1;
            AppEntry t = i < sugItems.size() ? sugItems.get(i) : null;
            launch(t != null ? t : a);
        }
    }

    private void onLongOk() {
        AppEntry a = null;
        if (overlay == OV_LIB && libIdx < libApps.size()) a = libApps.get(libIdx);
        else if (overlay == OV_NONE && zone == ZROW && idx < apps.size()) a = apps.get(idx);
        if (a == null || a.library) return;
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", a.pkg, null));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast("No se pudo abrir los detalles de la app");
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
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Log.w(TAG, "launch " + a.pkg + ": " + t);
            toast("No se pudo abrir " + a.label);
        }
    }

    private void launchUri(String uri, AppEntry fallback) {
        try {
            Intent i = Intent.parseUri(uri, 0);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Log.w(TAG, "intent_uri falló (" + t + "), abro la app");
            launch(fallback);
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
            for (TvInputInfo info : tm.getTvInputList()) {
                if (info.isPassthroughInput()) inpList.add(info);
            }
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
        g.setColor(0xFA102E70);
        g.setCornerRadius(px(20));
        inpView.setBackground(g);
        inpView.setElevation(px(16));
        inpRows.clear();
        for (int i = 0; i < n; i++) {
            TvInputInfo info = inpList.get(i);
            CharSequence lbl = info.loadCustomLabel(this);
            if (lbl == null || lbl.length() == 0) lbl = info.loadLabel(this);
            SugRow r = new SugRow(this, String.valueOf(lbl), null);
            inpView.addView(r, lp(px(296), px(52), px(12), px(12) + i * px(58)));
            inpRows.add(r);
        }
        root.addView(inpView, lp(px(320), px(24) + n * px(58) - px(6), px(48), px(100)));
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

    // -------------------------------------------------------- Biblioteca

    private void openLibrary() {
        overlay = OV_LIB;
        libApps = new ArrayList<>(allApps);
        libIdx = 0;
        libScroll = 0;
        libView = new FrameLayout(this);
        libView.setBackground(new ColorDrawable(0xF5061A48));
        TextView title = text(24, Ui.LIGHT, 0xFFFFFFFF);
        title.setText("Biblioteca");
        libView.addView(title, lp(px(400), px(32), px(48), px(30)));
        libContent = new FrameLayout(this);
        libContent.setClipChildren(false);
        libView.addView(libContent, new FrameLayout.LayoutParams(-1, -1));
        libTiles.clear();
        final int cols = 8;
        for (int i = 0; i < libApps.size(); i++) {
            AppEntry a = libApps.get(i);
            int cx = px(48 + (i % cols) * 148 + W / 2), cy = px(104 + (i / cols) * 156 + W / 2);
            TileView t = new TileView(this, a);
            float base = W / BIG;
            t.setScaleX(base);
            t.setScaleY(base);
            libContent.addView(t, lp(px(BIG) + 2 * TileView.pad(), px(BIG) + 2 * TileView.pad(), cx - px(BIG) / 2 - TileView.pad(), cy - px(BIG) / 2 - TileView.pad()));
            libTiles.add(t);
            TextView l = text(14, Ui.REGULAR, 0xCCFFFFFF);
            l.setGravity(Gravity.CENTER);
            l.setEllipsize(android.text.TextUtils.TruncateAt.END);
            l.setText(a.label);
            libContent.addView(l, lp(px(140), px(20), cx - px(70), cy + px(W / 2 + 12)));
        }
        root.addView(libView, new FrameLayout.LayoutParams(-1, -1));
        libView.setAlpha(0f);
        libView.animate().alpha(1f).setDuration(160).setInterpolator(Ui.EASE).start();
        focusLib(false);
    }

    private void focusLib(boolean anim) {
        float base = W / BIG;
        for (int i = 0; i < libTiles.size(); i++) {
            TileView t = libTiles.get(i);
            boolean f = i == libIdx;
            t.setFocusRing(f);
            float s = f ? base * 1.12f : base;
            t.animate().cancel();
            if (anim) {
                t.animate().scaleX(s).scaleY(s).translationZ(f ? px(12) : 0f)
                        .setDuration(fast ? 70 : 140).setInterpolator(Ui.EASE).start();
            } else {
                t.setScaleX(s);
                t.setScaleY(s);
                t.setTranslationZ(f ? px(12) : 0f);
            }
        }
        int rowN = libIdx / 8;
        if (rowN < libScroll) libScroll = rowN;
        else if (rowN > libScroll + 2) libScroll = rowN - 2;
        float ty = -libScroll * px(156);
        libContent.animate().cancel();
        if (anim) libContent.animate().translationY(ty).setDuration(fast ? 90 : 180).setInterpolator(Ui.EASE).start();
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
        overlay = OV_NONE;
    }

    /** Suelta vistas, bitmaps y cachés al pasar a segundo plano (se reconstruye en onStart). */
    private void tearDown() {
        handler.removeCallbacks(swapRun);
        closeOverlays();
        if (idx < apps.size()) lastPkg = apps.get(idx).pkg;
        setContentView(new View(this));
        root = null;
        waves = null;
        tint = null;
        row = null;
        panel = null;
        card = null;
        sugList = null;
        status = null;
        tiles = new TileView[0];
        sugRows.clear();
        sugItems.clear();
        apps = new ArrayList<>();
        allApps = new ArrayList<>();
        appsSig = "";
        banners.evictAll();
        bg.execute(() -> repo.clear());
        handler.postDelayed(() -> Runtime.getRuntime().gc(), 600);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN) banners.evictAll();
    }

    // --------------------------------------------------------- ciclo de vida

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (root == null) {
            zone = ZROW;
            return;
        }
        closeOverlays();
        if (zone != ZROW) {
            zone = ZROW;
            layoutAll(true);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (root == null) {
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
        updateClock();
        reloadApps();
        maybeFetchWeather();
    }

    @Override
    protected void onPause() {
        if (waves != null) waves.stop();
        super.onPause();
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
