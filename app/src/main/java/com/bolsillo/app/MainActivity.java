package com.bolsillo.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

/** Pantalla única: la interfaz es app.html (animaciones CSS) dentro de un WebView. Internet solo para actualizaciones. */
public class MainActivity extends Activity {
    private WebView web;
    private boolean loaded = false;
    private String pendingMode = "";
    private Updater.Release update;
    private volatile boolean downloading = false;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        pendingMode = modeOf(getIntent());

        web = new WebView(this);
        web.setBackgroundColor(0xFFF5F6F7);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100); // el diseño está medido; que el tamaño de letra del sistema no lo rompa
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { loaded = true; checkUpdate(); }
            @Override public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest r) { return true; }
        });
        web.loadUrl("file:///android_asset/app.html");
        setContentView(web);

        Reminder.schedule(this);
        UpdateJob.schedule(this);
        if (Build.VERSION.SDK_INT >= 33 && Reminder.enabled(this)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !Store.prefs(this).getBoolean("asked_notif", false)) {
            Store.prefs(this).edit().putBoolean("asked_notif", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    private static String modeOf(Intent i) {
        String m = i == null ? null : i.getStringExtra("mode");
        return m == null ? "" : m;
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String m = modeOf(i);
        getSystemService(NotificationManager.class).cancel(Reminder.NOTIF_ID);
        if (!m.isEmpty() && loaded) web.evaluateJavascript("window.launch&&launch('" + m + "')", null);
        else if (!m.isEmpty()) pendingMode = m;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Si el día cambió con la app abierta en segundo plano, recalcular.
        if (loaded) {
            web.evaluateJavascript("window.refresh&&refresh()", null);
            checkUpdate();
        }
    }

    /** Busca en GitHub si hay versión nueva y se la pasa a la interfaz (tarjeta «Hay una versión nueva»). */
    private void checkUpdate() {
        if (downloading) return;
        Updater.checkAsync(r -> runOnUiThread(() -> {
            update = r;
            if (!loaded || isFinishing()) return;
            String js = "null";
            if (r != null) {
                try {
                    js = new JSONObject().put("name", r.name).put("notes", r.notes).toString();
                } catch (Exception ignored) { }
            }
            web.evaluateJavascript("window.onUpdate&&onUpdate(" + js + ")", null);
        }));
    }

    private void js(String code) {
        runOnUiThread(() -> { if (!isFinishing()) web.evaluateJavascript(code, null); });
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.onBack?onBack():false", r -> {
            if (!"true".equals(r)) MainActivity.super.onBackPressed();
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }

    /** Lo que app.html puede pedirle al teléfono. */
    private class Bridge {
        @JavascriptInterface public String load() { return Store.load(MainActivity.this); }

        @JavascriptInterface public void save(String json) {
            Store.save(MainActivity.this, json);
            FinWidget.refresh(MainActivity.this);
        }

        @JavascriptInterface public String launchMode() {
            String m = pendingMode;
            pendingMode = "";
            return m;
        }

        @JavascriptInterface public void haptic() {
            runOnUiThread(() -> web.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP));
        }

        @JavascriptInterface public String getReminder() {
            try {
                return new JSONObject()
                        .put("on", Reminder.enabled(MainActivity.this))
                        .put("h", Store.prefs(MainActivity.this).getInt("rem_h", 20))
                        .put("m", Store.prefs(MainActivity.this).getInt("rem_m", 30)).toString();
            } catch (Exception e) { return "null"; }
        }

        @JavascriptInterface public void installUpdate() {
            runOnUiThread(() -> {
                if (update == null || downloading) return;
                if (!getPackageManager().canRequestPackageInstalls()) {
                    web.evaluateJavascript("window.onUpdateNeedsPermission&&onUpdateNeedsPermission()", null);
                    return;
                }
                downloading = true;
                Updater.Release r = update;
                new Thread(() -> Updater.downloadAndInstall(getApplicationContext(), r,
                        pct -> js("window.onUpdateProgress&&onUpdateProgress(" + pct + ")"),
                        err -> { downloading = false; js("window.onUpdateError&&onUpdateError(" + JSONObject.quote(err) + ")"); }),
                        "bolsillo-update").start();
            });
        }

        @JavascriptInterface public void openInstallSettings() {
            runOnUiThread(() -> startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:" + getPackageName()))));
        }

        /* ---------- detectar movimientos desde los avisos de los bancos ---------- */
        @JavascriptInterface public String detectState() {
            try {
                return new JSONObject().put("access", BankListener.hasAccess(MainActivity.this))
                        .put("on", Store.prefs(MainActivity.this).getBoolean("detect_on", true)).toString();
            } catch (Exception e) { return "null"; }
        }

        @JavascriptInterface public void setDetect(boolean on) {
            Store.prefs(MainActivity.this).edit().putBoolean("detect_on", on).apply();
        }

        @JavascriptInterface public void openNotifAccess() {
            runOnUiThread(() -> {
                Intent i;
                if (Build.VERSION.SDK_INT >= 30) {
                    i = new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                    new android.content.ComponentName(MainActivity.this, BankListener.class).flattenToString());
                } else i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
                try { startActivity(i); }
                catch (Exception e) { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
            });
        }

        /** Android 13+ bloquea ese permiso a apps instaladas fuera de Play Store hasta «Permitir ajustes restringidos» (menú ⋮ de aquí). */
        @JavascriptInterface public void openAppInfo() {
            runOnUiThread(() -> startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName()))));
        }

        @JavascriptInterface public String pending() { return Store.pending(MainActivity.this).toString(); }

        @JavascriptInterface public void dropPending(String id) {
            Store.dropPending(MainActivity.this, id);
            FinWidget.refresh(MainActivity.this);
        }

        @JavascriptInterface public void ignoreApp(String pkg) {
            Store.ignore(MainActivity.this, pkg);
            FinWidget.refresh(MainActivity.this);
        }

        @JavascriptInterface public void setReminder(boolean on, int h, int m) {
            Reminder.set(MainActivity.this, on, h, m);
            if (on && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1));
            }
        }
    }
}
