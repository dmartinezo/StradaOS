package com.stradaos.launcher;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import java.util.Calendar;

/**
 * Brillo automático día/noche sobre todo el sistema (como Car Launcher Pro): escribe el brillo de Android con
 * WRITE_SETTINGS, así vale en cualquier app. Una alarma de 1 minuto lo revisa aunque StradaOS no esté al frente.
 */
public class BrightReceiver extends BroadcastReceiver {
    static final String TICK = "com.stradaos.launcher.BRIGHT_TICK";

    @Override public void onReceive(Context c, Intent i) {
        try {
            apply(c);
        } catch (Throwable ignored) { }
    }

    static boolean canWrite(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(c);
    }

    static boolean night(SharedPreferences p) {
        Calendar c = Calendar.getInstance();
        int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        int a = p.getInt("abr_start", 20 * 60), b = p.getInt("abr_end", 7 * 60);
        if ("sun".equals(p.getString("abr_mode", "fixed")) && p.contains("sun_lat")) {
            int[] sun = Main.sunTimes(p.getFloat("sun_lat", 0), p.getFloat("sun_lon", 0), c);
            if (sun != null) { a = sun[1]; b = sun[0]; }
        }
        if (a == b) return false;
        return a < b ? (m >= a && m < b) : (m >= a || m < b);
    }

    static int targetPct(SharedPreferences p, int force) {
        boolean n = force < 0 ? night(p) : force == 1;
        int pct = n ? p.getInt("abr_night", 20) : p.getInt("abr_day", 100);
        return Math.max(1, Math.min(100, pct));
    }

    static boolean overlayMode(SharedPreferences p) { return "overlay".equals(p.getString("abr_method", "system")); }

    /** Aplica el brillo que toca ahora y deja la alarma del minuto siguiente (o la quita si está apagado). */
    static void apply(Context c) { apply(c, -1); }

    /** force: -1 = según la hora, 0 = día, 1 = noche (para «Probar»). */
    static void apply(Context c, int force) {
        SharedPreferences p = c.getSharedPreferences("launcher", 0);
        if (!p.getBoolean("abr_on", false)) { schedule(c, false); DimService.sync(c, false); return; }
        schedule(c, true);
        if (overlayMode(p)) { DimService.sync(c, true); return; }
        DimService.sync(c, false);
        if (!canWrite(c)) return;
        write(c, targetPct(p, force));
    }

    /** Escribe el brillo del sistema; devuelve el valor que quedó (0–255) o -1 si falló. */
    static int write(Context c, int pct) {
        int v = Math.max(1, Math.min(255, Math.round(pct * 255f / 100f)));
        android.content.ContentResolver r = c.getContentResolver();
        try {
            if (Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) != Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            if (Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, -1) != v)
                Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, v);
            return Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, -1);
        } catch (Throwable e) { return -1; }
    }

    static int current(Context c) {
        try { return Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1); }
        catch (Throwable e) { return -1; }
    }

    static void schedule(Context c, boolean on) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            Intent in = new Intent(c, BrightReceiver.class).setAction(TICK);
            PendingIntent pi = PendingIntent.getBroadcast(c, 77, in,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
            if (!on) { am.cancel(pi); return; }
            long t = System.currentTimeMillis() + 60000;
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
            else am.set(AlarmManager.RTC_WAKEUP, t, pi);
        } catch (Throwable ignored) { }
    }
}
