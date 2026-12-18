package com.bolsillo.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** Comprueba actualizaciones en segundo plano unas dos veces al día y avisa con una notificación. */
public class UpdateJob extends JobService {

    private static final int JOB_ID = 7101;
    private static final String CHANNEL = "updates";

    static void schedule(Context c) {
        if (!Updater.configured()) return;
        // Nunca debe impedir que la app abra: si el sistema rechaza el trabajo, solo se pierde el aviso en segundo plano.
        try {
            JobScheduler js = c.getSystemService(JobScheduler.class);
            if (js == null || js.getPendingJob(JOB_ID) != null) return;
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, UpdateJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(12L * 60 * 60 * 1000)
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        Updater.checkAsync(r -> {
            if (r != null) notifyOnce(this, r);
            jobFinished(params, false);
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    static void notifyOnce(Context c, Updater.Release r) {
        SharedPreferences p = c.getSharedPreferences("bolsillo", MODE_PRIVATE);
        if (p.getInt("notified_code", 0) >= r.code) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Actualizaciones",
                NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 2, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Bolsillo tiene una versión nueva")
                .setContentText("Toca para actualizar a la versión " + r.name)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(JOB_ID, n);
            p.edit().putInt("notified_code", r.code).apply();
        } catch (SecurityException ignored) {
            // Sin permiso de notificaciones: el aviso aparecerá igualmente al abrir la app.
        }
    }
}
