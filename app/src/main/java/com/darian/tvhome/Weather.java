package com.darian.tvhome;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Clima de Chihuahua con Open-Meteo; caché de 30 min en files/weather.json. */
final class Weather {
    static final String TAG = "TvHome";
    static final long TTL = 30 * 60 * 1000L;
    private static final String URL_S = "https://api.open-meteo.com/v1/forecast?latitude=28.632&longitude=-106.069"
            + "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,weather_code"
            + "&timezone=auto&forecast_days=5";
    private static final String[] DIAS = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};

    int temp;
    String desc;
    final List<String[]> forecast = new ArrayList<>(); // {día, "máx° · mín°"}
    long fetchedAt;

    static Weather cached(Context c) {
        try {
            File f = new File(c.getFilesDir(), "weather.json");
            if (!f.exists()) return null;
            Weather w = parse(read(new FileInputStream(f)));
            w.fetchedAt = f.lastModified();
            return w;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Descarga y guarda en caché; null si falla. */
    static Weather fetch(Context c) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(URL_S).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            String body = read(con.getInputStream());
            Weather w = parse(body);
            FileOutputStream o = new FileOutputStream(new File(c.getFilesDir(), "weather.json"));
            o.write(body.getBytes("UTF-8"));
            o.close();
            w.fetchedAt = System.currentTimeMillis();
            return w;
        } catch (Throwable t) {
            Log.w(TAG, "Clima: fallo " + t);
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    private static Weather parse(String s) throws Exception {
        JSONObject o = new JSONObject(s);
        Weather w = new Weather();
        JSONObject cur = o.getJSONObject("current");
        w.temp = (int) Math.round(cur.getDouble("temperature_2m"));
        w.desc = describe(cur.getInt("weather_code"));
        JSONObject d = o.getJSONObject("daily");
        JSONArray t = d.getJSONArray("time"), mx = d.getJSONArray("temperature_2m_max"),
                mn = d.getJSONArray("temperature_2m_min");
        for (int i = 1; i < t.length() && i <= 4; i++) {
            String name;
            if (i == 1) name = "Mañana";
            else name = DIAS[LocalDate.parse(t.getString(i)).getDayOfWeek().getValue() - 1];
            w.forecast.add(new String[]{name,
                    Math.round(mx.getDouble(i)) + "° · " + Math.round(mn.getDouble(i)) + "°"});
        }
        return w;
    }

    static String describe(int code) {
        if (code == 0) return "Despejado";
        if (code == 1) return "Mayormente despejado";
        if (code == 2) return "Parcialmente nublado";
        if (code == 3) return "Nublado";
        if (code == 45 || code == 48) return "Niebla";
        if (code >= 51 && code <= 57) return "Llovizna";
        if (code >= 61 && code <= 67) return "Lluvia";
        if (code >= 71 && code <= 77) return "Nieve";
        if (code >= 80 && code <= 82) return "Chubascos";
        if (code >= 95) return "Tormenta";
        return "Variable";
    }
}
