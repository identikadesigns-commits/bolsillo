package com.bolsillo.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.Calendar;

/**
 * Recordatorio diario: a la hora elegida, si ese día no se registró nada, avisa.
 * También refresca el widget (así la quincena cambia de 15 a 16 aunque no se abra la app).
 */
public class Reminder extends BroadcastReceiver {
    static final String FIRE = "com.bolsillo.app.REMINDER";
    static final String DISMISS = "com.bolsillo.app.DISMISS";
    static final String CHANNEL = "recordatorio";
    static final int NOTIF_ID = 7;

    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (DISMISS.equals(a)) {
            c.getSystemService(NotificationManager.class).cancel(NOTIF_ID);
            return;
        }
        if (FIRE.equals(a)) {
            FinWidget.refresh(c);
            if (enabled(c) && !Store.anythingToday(c)) notifyNow(c);
        }
        schedule(c); // reprogramar (también tras reiniciar o actualizar la app)
    }

    static boolean enabled(Context c) { return Store.prefs(c).getBoolean("rem_on", true); }

    static void set(Context c, boolean on, int h, int m) {
        Store.prefs(c).edit().putBoolean("rem_on", on).putInt("rem_h", h).putInt("rem_m", m).apply();
        schedule(c);
    }

    static void schedule(Context c) {
        SharedPreferences p = Store.prefs(c);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, Reminder.class).setAction(FIRE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        Calendar t = Calendar.getInstance();
        t.set(Calendar.HOUR_OF_DAY, p.getInt("rem_h", 20));
        t.set(Calendar.MINUTE, p.getInt("rem_m", 30));
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        if (t.getTimeInMillis() <= System.currentTimeMillis() + 1000) t.add(Calendar.DAY_OF_MONTH, 1);
        // Inexacta a propósito: no necesita permisos especiales y gasta menos batería (puede llegar unos minutos tarde).
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(), pi);
    }

    static void notifyNow(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Recordatorio diario", NotificationManager.IMPORTANCE_DEFAULT));
        }
        PendingIntent dismiss = PendingIntent.getBroadcast(c, 9, new Intent(c, Reminder.class).setAction(DISMISS),
                PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(0xFF111318)
                .setContentTitle("¿Gastaste algo hoy?")
                .setContentText("Anótalo ahora, son 5 segundos. Así la quincena te cuadra.")
                .setContentIntent(FinWidget.open(c, "gasto", 4))
                .addAction(new Notification.Action.Builder(null, "Registrar gasto", FinWidget.open(c, "gasto", 5)).build())
                .addAction(new Notification.Action.Builder(null, "Hoy no gasté", dismiss).build())
                .setAutoCancel(true)
                .build();
        nm.notify(NOTIF_ID, n);
    }
}
