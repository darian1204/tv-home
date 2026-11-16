package com.darian.tvhome;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;

/**
 * Solo debug: muestra el reloj del protector para capturarlo con am start.
 * Extras opcionales: --ei h 10 --ei m 59 (hora fija) y --ez demo true (avanza 1 min cada 3 s).
 */
public class ClockPreviewActivity extends Activity {
    private ClockView view;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int h, m;
    private boolean fixed;

    private final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (!fixed) view.setNow(true);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view = new ClockView(this);
        setContentView(view);
        Intent in = getIntent();
        fixed = in.hasExtra("h");
        if (fixed) {
            h = in.getIntExtra("h", 12);
            m = in.getIntExtra("m", 0);
            view.setTime(h, m, false);
        } else {
            view.setNow(false);
        }
        if (in.getBooleanExtra("demo", false)) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    m++;
                    if (m == 60) {
                        m = 0;
                        h = (h + 1) % 24;
                    }
                    view.setTime(h, m, true);
                    handler.postDelayed(this, 3000);
                }
            }, 3000);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        registerReceiver(tick, new IntentFilter(Intent.ACTION_TIME_TICK));
    }

    @Override
    protected void onStop() {
        unregisterReceiver(tick);
        super.onStop();
    }
}
