package com.darian.tvhome;

import android.content.ContentResolver;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.util.Log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** "Continuar viendo" (WatchNext) y sugerencias (PreviewPrograms), por paquete. */
final class TvFeed {
    static final String TAG = "TvHome";

    static final class Item {
        String pkg, title, sub, intentUri;
        float progress = -1f;
        long engaged;
    }

    final Map<String, Item> watchNext = new HashMap<>();
    final Map<String, List<Item>> previews = new HashMap<>();

    static TvFeed load(ContentResolver cr) {
        TvFeed f = new TvFeed();
        f.queryWatchNext(cr);
        f.queryPreviews(cr);
        return f;
    }

    private void queryWatchNext(ContentResolver cr) {
        Cursor c = null;
        try {
            c = cr.query(TvContract.WatchNextPrograms.CONTENT_URI, null, null, null, null);
            if (c == null) {
                Log.w(TAG, "WatchNext: cursor null (proveedor no disponible)");
                return;
            }
            Log.i(TAG, "WatchNext: " + c.getCount() + " filas; columnas=" + Arrays.toString(c.getColumnNames()));
            while (c.moveToNext()) {
                Item it = read(c);
                if (it == null || it.pkg == null) continue;
                Item prev = watchNext.get(it.pkg);
                if (prev == null || it.engaged > prev.engaged) watchNext.put(it.pkg, it);
            }
            Log.i(TAG, "WatchNext por paquete: " + summary(watchNext.keySet()));
        } catch (SecurityException se) {
            Log.w(TAG, "WatchNext: SecurityException (" + se.getMessage() + ")");
        } catch (Throwable t) {
            Log.w(TAG, "WatchNext: error " + t);
        } finally {
            if (c != null) c.close();
        }
    }

    private void queryPreviews(ContentResolver cr) {
        Cursor c = null;
        try {
            c = cr.query(TvContract.PreviewPrograms.CONTENT_URI, null, null, null, null);
            if (c == null) {
                Log.w(TAG, "PreviewPrograms: cursor null (proveedor no disponible)");
                return;
            }
            Log.i(TAG, "PreviewPrograms: " + c.getCount() + " filas; columnas=" + Arrays.toString(c.getColumnNames()));
            int guard = 0;
            while (c.moveToNext() && guard++ < 500) {
                Item it = read(c);
                if (it == null || it.pkg == null || it.title == null) continue;
                List<Item> l = previews.get(it.pkg);
                if (l == null) {
                    l = new ArrayList<>();
                    previews.put(it.pkg, l);
                }
                if (l.size() < 6) l.add(it);
            }
            Log.i(TAG, "PreviewPrograms por paquete: " + summary(previews.keySet()));
        } catch (SecurityException se) {
            Log.w(TAG, "PreviewPrograms: SecurityException (" + se.getMessage() + ")");
        } catch (Throwable t) {
            Log.w(TAG, "PreviewPrograms: error " + t);
        } finally {
            if (c != null) c.close();
        }
    }

    private String summary(Iterable<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            int n = previews.containsKey(k) ? previews.get(k).size() : 1;
            sb.append(k).append('=').append(n).append(' ');
        }
        return sb.toString();
    }

    private static Item read(Cursor c) {
        Item it = new Item();
        it.pkg = str(c, "package_name");
        it.title = str(c, "title");
        it.sub = str(c, "episode_title");
        it.intentUri = str(c, "intent_uri");
        long dur = lng(c, "duration_millis"), pos = lng(c, "last_playback_position_millis");
        if (dur > 0 && pos > 0) it.progress = Math.min(1f, (float) pos / dur);
        it.engaged = lng(c, "last_engagement_time_utc_millis");
        return it;
    }

    private static String str(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0 || c.isNull(i)) return null;
        String s = c.getString(i);
        return s == null || s.isEmpty() ? null : s;
    }

    private static long lng(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0 || c.isNull(i)) return 0;
        try {
            return c.getLong(i);
        } catch (Throwable t) {
            return 0;
        }
    }
}
