package com.bolsillo.app;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Busca la última versión publicada en GitHub Releases (etiqueta "v<versionCode>")
 * y la instala con PackageInstaller. Solo descarga: nunca envía datos de quien la usa.
 */
final class Updater {

    static final class Release {
        final int code;
        final String name, notes, apkUrl;

        Release(int code, String name, String notes, String apkUrl) {
            this.code = code;
            this.name = name;
            this.notes = notes;
            this.apkUrl = apkUrl;
        }
    }

    static boolean configured() {
        return !BuildConfig.UPDATE_REPO.startsWith("PENDIENTE");
    }

    /** Llamada bloqueante: usar fuera del hilo principal. Devuelve null si no hay nada nuevo. */
    static Release fetchNewer() {
        if (!configured()) return null;
        try {
            HttpURLConnection c = open("https://api.github.com/repos/" + BuildConfig.UPDATE_REPO + "/releases/latest");
            c.setRequestProperty("Accept", "application/vnd.github+json");
            if (c.getResponseCode() != 200) return null;
            JSONObject o = new JSONObject(readAll(c.getInputStream()));
            int code = Integer.parseInt(("0" + o.optString("tag_name", "v0").replaceAll("[^0-9]", "")));
            if (code <= BuildConfig.VERSION_CODE) return null;
            JSONArray assets = o.optJSONArray("assets");
            if (assets == null) return null;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                if (a.optString("name").endsWith(".apk")) {
                    String name = o.optString("name", "v" + code).replace("Bolsillo ", "");
                    return new Release(code, name, o.optString("body", ""), a.optString("browser_download_url"));
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Llamada asíncrona; el resultado llega en un hilo de fondo. */
    static void checkAsync(Consumer<Release> cb) {
        new Thread(() -> cb.accept(fetchNewer()), "bolsillo-update-check").start();
    }

    /**
     * Descarga e instala. progress recibe 0–100; onError recibe un mensaje. Bloqueante: usar en un hilo.
     * Android muestra su diálogo de confirmación salvo que permita actualizar sin preguntar (Android 12+).
     */
    static void downloadAndInstall(Context ctx, Release r, IntConsumer progress, Consumer<String> onError) {
        try {
            HttpURLConnection c = open(r.apkUrl);
            if (c.getResponseCode() != 200) {
                onError.accept("No se pudo descargar la actualización.");
                return;
            }
            long total = c.getContentLengthLong();
            PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params =
                    new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(ctx.getPackageName());
            if (Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            }
            int id = pi.createSession(params);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                try (InputStream in = c.getInputStream(); OutputStream out = s.openWrite("bolsillo.apk", 0, total)) {
                    byte[] buf = new byte[64 * 1024];
                    long done = 0;
                    int n, last = -1;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        done += n;
                        int pct = total > 0 ? (int) (done * 100 / total) : 0;
                        if (pct != last) {
                            progress.accept(pct);
                            last = pct;
                        }
                    }
                    s.fsync(out);
                }
                Intent i = new Intent(ctx, InstallReceiver.class);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT
                        | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                PendingIntent pIntent = PendingIntent.getBroadcast(ctx, id, i, flags);
                s.commit(pIntent.getIntentSender());
            }
        } catch (Exception e) {
            onError.accept("No se pudo instalar la actualización. Revisa tu conexión e inténtalo otra vez.");
        }
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Bolsillo-Android");
        return c;
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }
}
