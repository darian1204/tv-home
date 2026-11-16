package com.darian.tvhome;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** "Lo que usas a esta hora": apps más usadas en una ventana de +-1.5 h de la hora actual. */
final class Habits {
    static final String TAG = "TvHome";
    private static final long HOUR = 3600_000L, DAY = 24 * HOUR, WIN = 90 * 60_000L;

    /** Paquetes ordenados por relevancia y su texto de meta. */
    final List<String> order = new ArrayList<>();
    final Map<String, String> meta = new HashMap<>();
    final Map<String, Long> lastUsed = new HashMap<>();
    long builtAt;

    static Habits compute(Context ctx) {
        Habits h = new Habits();
        h.builtAt = System.currentTimeMillis();
        try {
            AppOpsManager ao = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (ao.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(),
                    ctx.getPackageName()) != AppOpsManager.MODE_ALLOWED) {
                Log.i(TAG, "UsageStats no concedido");
                return h;
            }
            UsageStatsManager u = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = h.builtAt;
            Calendar mid = Calendar.getInstance();
            mid.set(Calendar.HOUR_OF_DAY, 0);
            mid.set(Calendar.MINUTE, 0);
            mid.set(Calendar.SECOND, 0);
            mid.set(Calendar.MILLISECOND, 0);
            long midnight = mid.getTimeInMillis();
            long tod = now - midnight;

            Map<String, Long> win = new HashMap<>(), week = new HashMap<>(), today = new HashMap<>();
            Map<String, Long> start = new HashMap<>();
            String cur = null;
            long curStart = 0;
            UsageEvents ev = u.queryEvents(now - 14 * DAY, now);
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                int t = e.getEventType();
                long ts = e.getTimeStamp();
                if (t == UsageEvents.Event.ACTIVITY_RESUMED) {
                    if (cur != null && !cur.equals(e.getPackageName())) {
                        add(h, cur, curStart, ts, now, midnight, tod, win, week, today);
                    }
                    if (cur == null || !cur.equals(e.getPackageName())) {
                        cur = e.getPackageName();
                        curStart = ts;
                    }
                } else if (t == UsageEvents.Event.ACTIVITY_PAUSED || t == UsageEvents.Event.ACTIVITY_STOPPED) {
                    if (cur != null && cur.equals(e.getPackageName())) {
                        add(h, cur, curStart, ts, now, midnight, tod, win, week, today);
                        cur = null;
                    }
                }
            }
            if (cur != null) add(h, cur, curStart, now, now, midnight, tod, win, week, today);

            List<String> byWin = sorted(win), byWeek = sorted(week);
            for (String p : byWin) h.order.add(p);
            for (String p : byWeek) if (!h.order.contains(p)) h.order.add(p);
            // Respaldo: totales diarios de los últimos 7 días (el historial de eventos es corto).
            Map<String, Long> agg = new HashMap<>();
            java.util.List<android.app.usage.UsageStats> st =
                    u.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 7 * DAY, now);
            if (st != null) {
                for (android.app.usage.UsageStats x : st) {
                    String pk = x.getPackageName();
                    agg.put(pk, (agg.containsKey(pk) ? agg.get(pk) : 0L) + x.getTotalTimeInForeground());
                    Long l = h.lastUsed.get(pk);
                    if (x.getLastTimeUsed() > 0 && (l == null || x.getLastTimeUsed() > l)) h.lastUsed.put(pk, x.getLastTimeUsed());
                    if (x.getLastTimeUsed() >= midnight && x.getTotalTimeInForeground() > 0 && !today.containsKey(pk)
                            && x.getFirstTimeStamp() >= midnight) today.put(pk, x.getTotalTimeInForeground());
                }
            }
            for (String p : sorted(agg)) if (!h.order.contains(p)) h.order.add(p);
            SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.forLanguageTag("es-MX"));
            SimpleDateFormat dow = new SimpleDateFormat("EEE HH:mm", Locale.forLanguageTag("es-MX"));
            for (String p : h.order) {
                Long last = h.lastUsed.get(p);
                if (last == null) continue;
                String m;
                if (last >= midnight) {
                    long mins = today.containsKey(p) ? today.get(p) / 60000L : 0;
                    m = "Hoy · " + (mins >= 60 ? (mins / 60) + " h " + (mins % 60) + " min" : Math.max(1, mins) + " min");
                } else if (last >= midnight - DAY) {
                    m = "Ayer " + hm.format(new Date(last));
                } else {
                    String s = dow.format(new Date(last));
                    m = Character.toUpperCase(s.charAt(0)) + s.substring(1).replace(".", "");
                }
                h.meta.put(p, m);
            }
            Log.i(TAG, "Habitos: " + h.order.size() + " apps; top=" + (h.order.size() > 4 ? h.order.subList(0, 4) : h.order));
        } catch (Throwable t) {
            Log.w(TAG, "Habitos: " + t);
        }
        return h;
    }

    private static List<String> sorted(final Map<String, Long> m) {
        List<String> l = new ArrayList<>();
        for (Map.Entry<String, Long> e : m.entrySet()) if (e.getValue() > 0) l.add(e.getKey());
        Collections.sort(l, (a, b) -> Long.compare(m.get(b), m.get(a)));
        return l;
    }

    private static void add(Habits h, String pkg, long s, long e, long now, long midnight, long tod,
                            Map<String, Long> win, Map<String, Long> week, Map<String, Long> today) {
        if (e <= s) return;
        if (e - s > 6 * HOUR) e = s + 6 * HOUR; // sesiones sin cierre
        Long l = h.lastUsed.get(pkg);
        if (l == null || e > l) h.lastUsed.put(pkg, e);
        for (int k = 0; k <= 14; k++) {
            long c = midnight - k * DAY + tod;
            long o = Math.min(e, c + WIN) - Math.max(s, c - WIN);
            if (o > 0) win.put(pkg, (win.containsKey(pkg) ? win.get(pkg) : 0L) + o);
        }
        if (e > now - 7 * DAY) {
            long o = e - Math.max(s, now - 7 * DAY);
            week.put(pkg, (week.containsKey(pkg) ? week.get(pkg) : 0L) + o);
        }
        if (e > midnight) {
            long o = e - Math.max(s, midnight);
            today.put(pkg, (today.containsKey(pkg) ? today.get(pkg) : 0L) + o);
        }
    }
}
