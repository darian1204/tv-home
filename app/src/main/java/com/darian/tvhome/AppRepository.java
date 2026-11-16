package com.darian.tvhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Lista de apps leanback, orden y ocultas (con override en files/config.json). */
final class AppRepository {
    static final String TAG = "TvHome";

    static final String[] DEFAULT_ORDER = {
            "com.google.android.youtube.tv", "com.netflix.ninja",
            "com.amazon.amazonvideo.livingroom", "com.disney.disneyplus",
            "com.crunchyroll.crunchyroid", "tv.twitch.android.app",
            "com.boost.airplay.receiver", "com.brkchen.music",
            "io.github.sumyabazar1.weather"};
    static final String[] DEFAULT_HIDDEN = {"com.android.tv.settings", "com.tcl.suspension"};
    static final Set<String> ALWAYS_HIDDEN = new HashSet<>(
            Arrays.asList("com.darian.tvhome", "com.gathin.tvhome"));

    static final class Result {
        String signature = "";
        List<AppEntry> all = new ArrayList<>();
        List<AppEntry> row = new ArrayList<>();
    }

    private final Context ctx;
    private final PackageManager pm;
    private final int iconPx;
    private final Map<String, AppEntry> cache = new HashMap<>();

    AppRepository(Context c) {
        ctx = c.getApplicationContext();
        pm = ctx.getPackageManager();
        iconPx = Ui.px(179 * 0.44f);
    }

    void clear() {
        cache.clear();
    }

    private List<ResolveInfo> query() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        return pm.queryIntentActivities(i, 0);
    }

    Result load() {
        Result r = new Result();
        List<ResolveInfo> list = query();
        Map<String, ResolveInfo> byPkg = new HashMap<>();
        StringBuilder sig = new StringBuilder();
        for (ResolveInfo ri : list) {
            String p = ri.activityInfo.packageName;
            if (ALWAYS_HIDDEN.contains(p) || byPkg.containsKey(p)) continue;
            byPkg.put(p, ri);
            long upd = 0;
            try {
                upd = pm.getPackageInfo(p, 0).lastUpdateTime;
            } catch (Exception ignored) {
            }
            sig.append(p).append(':').append(upd).append(';');
        }
        char[] sc = sig.toString().toCharArray();
        Arrays.sort(sc);
        r.signature = new String(sc);

        List<String> pins = new ArrayList<>();
        Set<String> hidden = new HashSet<>(Arrays.asList(DEFAULT_HIDDEN));
        try {
            File f = new File(ctx.getFilesDir(), "config.json");
            if (f.exists()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                FileInputStream in = new FileInputStream(f);
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                JSONObject o = new JSONObject(bo.toString("UTF-8"));
                JSONArray oa = o.optJSONArray("order");
                if (oa != null) {
                    for (int i = 0; i < oa.length(); i++) pins.add(oa.getString(i));
                }
                JSONArray ha = o.optJSONArray("hidden");
                if (ha != null) {
                    hidden.clear();
                    for (int i = 0; i < ha.length(); i++) hidden.add(ha.getString(i));
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "config.json inválido: " + e);
        }

        cache.keySet().retainAll(byPkg.keySet());
        List<AppEntry> all = new ArrayList<>();
        for (Map.Entry<String, ResolveInfo> e : byPkg.entrySet()) {
            AppEntry a = cache.get(e.getKey());
            if (a == null) {
                a = build(e.getValue());
                cache.put(e.getKey(), a);
            }
            all.add(a);
        }
        Collections.sort(all, (x, y) -> x.label.compareToIgnoreCase(y.label));
        r.all = all;

        // MRU: máximo entre UsageStats y nuestros lanzamientos; sin uso, orden por defecto y alfabético.
        Map<String, Long> times = usageTimes();
        android.content.SharedPreferences sp = ctx.getSharedPreferences("tvhome", Context.MODE_PRIVATE);
        for (String p : byPkg.keySet()) {
            long t = sp.getLong("t_" + p, 0);
            Long u = times.get(p);
            if (u != null && u > t) t = u;
            times.put(p, t);
        }
        Set<String> used = new HashSet<>();
        for (String p : pins) {
            AppEntry a = cache.get(p);
            if (a != null && !hidden.contains(p) && used.add(p)) r.row.add(a);
        }
        List<AppEntry> mru = new ArrayList<>();
        for (AppEntry a : all) if (!hidden.contains(a.pkg) && !used.contains(a.pkg) && times.get(a.pkg) > 0) mru.add(a);
        final Map<String, Long> tt = times;
        Collections.sort(mru, (x, y) -> Long.compare(tt.get(y.pkg), tt.get(x.pkg)));
        for (AppEntry a : mru) if (used.add(a.pkg)) r.row.add(a);
        for (String p : DEFAULT_ORDER) {
            AppEntry a = cache.get(p);
            if (a != null && !hidden.contains(p) && used.add(p)) r.row.add(a);
        }
        for (AppEntry a : all) {
            if (!hidden.contains(a.pkg) && used.add(a.pkg)) r.row.add(a);
        }
        AppEntry lib = new AppEntry();
        lib.pkg = "";
        lib.label = "Biblioteca";
        lib.library = true;
        lib.bg = 0x24FFFFFF;
        lib.accent = 0xFF8AA0FF;
        r.row.add(lib);
        StringBuilder os = new StringBuilder(r.signature).append('|');
        for (AppEntry a : r.row) os.append(a.pkg).append(',');
        r.signature = os.toString();
        return r;
    }

    private Map<String, Long> usageTimes() {
        Map<String, Long> m = new HashMap<>();
        try {
            android.app.AppOpsManager ao = (android.app.AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (ao.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(),
                    ctx.getPackageName()) != android.app.AppOpsManager.MODE_ALLOWED) return m;
            android.app.usage.UsageStatsManager u = (android.app.usage.UsageStatsManager)
                    ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            List<android.app.usage.UsageStats> l = u.queryUsageStats(
                    android.app.usage.UsageStatsManager.INTERVAL_YEARLY, now - 365L * 86400000L, now);
            if (l != null) {
                for (android.app.usage.UsageStats x : l) {
                    Long o = m.get(x.getPackageName());
                    if (o == null || x.getLastTimeUsed() > o) m.put(x.getPackageName(), x.getLastTimeUsed());
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "usageTimes: " + t);
        }
        return m;
    }

    private AppEntry build(ResolveInfo ri) {
        ActivityInfo ai = ri.activityInfo;
        AppEntry a = new AppEntry();
        a.pkg = ai.packageName;
        a.cn = new ComponentName(ai.packageName, ai.name);
        a.label = String.valueOf(ri.loadLabel(pm));
        Drawable d = null;
        try {
            Resources res = pm.getResourcesForApplication(ai.applicationInfo);
            int id = ai.getIconResource();
            if (id == 0) id = ai.applicationInfo.icon;
            if (id != 0) d = res.getDrawableForDensity(id, DisplayMetrics.DENSITY_XXXHIGH, null);
        } catch (Throwable ignored) {
        }
        if (d == null) d = ri.loadIcon(pm);
        a.icon = Colors.toBitmap(d, iconPx, iconPx);

        int bg = 0, accent = 0;
        try {
            Drawable bd = ai.loadBanner(pm);
            if (bd != null) {
                Bitmap bb = Colors.toBitmap(bd, 0, 0);
                bg = Colors.edge(bb);
                accent = Colors.dominant(bb);
            }
        } catch (Throwable t) {
            Log.w(TAG, "banner " + a.pkg + ": " + t);
        }
        if (bg == 0 || accent == 0) {
            int di = Colors.dominant(a.icon);
            if (bg == 0) bg = di != 0 ? di : 0xFF2A2D36;
            if (accent == 0) accent = di != 0 ? di : bg;
        }
        a.bg = bg;
        a.accent = Colors.vivid(accent);
        return a;
    }

    /** Banner a tamaño nativo (sin escalar), o null. */
    Bitmap loadBanner(AppEntry a) {
        try {
            ActivityInfo ai = pm.getActivityInfo(a.cn, 0);
            Drawable bd = ai.loadBanner(pm);
            if (bd == null) return null;
            return Colors.toBitmap(bd, 0, 0);
        } catch (Throwable t) {
            return null;
        }
    }
}
