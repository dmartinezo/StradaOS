package com.stradaos.launcher;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.View;
import android.view.WindowManager;

/**
 * Brillo por «capa oscura»: una ventana negra translúcida sobre todas las apps (necesita «Mostrar sobre otras apps»).
 * Sirve en pantallas que ignoran el brillo del sistema. La opacidad sale del brillo de día o de noche elegido.
 */
public class DimService extends Service {
    private static View view;

    static void sync(Context c, boolean on) {
        try {
            if (on) c.startService(new Intent(c, DimService.class));
            else { c.stopService(new Intent(c, DimService.class)); remove(c); }
        } catch (Throwable ignored) { }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        try { show(getApplicationContext()); } catch (Throwable ignored) { }
        return START_STICKY;
    }

    @Override public void onDestroy() { remove(getApplicationContext()); super.onDestroy(); }

    static void show(Context c) { show(c, -1); }

    static void show(Context c, int force) {
        android.content.SharedPreferences p = c.getSharedPreferences("launcher", 0);
        int pct = BrightReceiver.targetPct(p, force);
        int alpha = Math.round((100 - pct) / 100f * 0.9f * 255);   // 100 % = sin capa; tope 90 % de negro
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        if (alpha <= 0 || !Modern.canOverlay(c)) { remove(c); return; }
        if (view == null) {
            view = new View(c);
            int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-1, -1, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
            wm.addView(view, lp);
        }
        view.setBackgroundColor(alpha << 24);
    }

    static void remove(Context c) {
        try {
            if (view != null) ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).removeView(view);
        } catch (Throwable ignored) { }
        view = null;
    }
}
