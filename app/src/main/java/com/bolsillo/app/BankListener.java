package com.bolsillo.app;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Escucha los avisos de los bancos (con el permiso «Acceso a notificaciones» que da la persona).
 * Aquí solo se hace un filtro grueso: ¿trae un monto y una palabra de movimiento? Si sí, el aviso se guarda
 * como «por confirmar» (Store.addPending). Quién, cuánto y de qué tipo lo decide la app (bloque DETECT de app.html),
 * y nada se anota sin que la persona lo confirme. El texto nunca sale del teléfono.
 */
public class BankListener extends NotificationListenerService {

    /** Chats: un «te envié $20.000» de un amigo no es un movimiento del banco. */
    static final Set<String> SKIP = new HashSet<>(Arrays.asList(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms",
            "com.facebook.orca", "com.facebook.katana", "com.instagram.android", "com.discord", "com.Slack",
            "com.google.android.apps.dynamite", "com.microsoft.teams", "com.snapchat.android", "com.zhiliaoapp.musically"));

    static final Pattern AMOUNT = Pattern.compile("(?:\\$|\\bcop\\b)\\s?(\\d{1,3}(?:[.,\\u00a0 ]\\d{3})+|\\d+)", Pattern.CASE_INSENSITIVE);
    static final Pattern MOVE = Pattern.compile(
            "recibi|te (enviaron|transfirieron|consignaron|pagaron|llego|llegaron|abonaron|devolvieron)|abono|consignacion|deposito|"
            + "ingreso a tu|te entro|reembolso|devolucion|enviaste|pagaste|compr|transfer|retir|debit|descont|\\bpago\\b|cobro|enviado");
    static final Pattern NO = Pattern.compile(
            "clave|codigo de (verificacion|seguridad|confirmacion)|\\botp\\b|descuento|promo|oferta|gana hasta|ganate|te regalamos|cupon|sorteo|participa");

    static String norm(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    /** El primer monto si el texto parece un movimiento; 0 si no. (Filtro grueso; el fino está en app.html.) */
    static long gate(String text) {
        String low = norm(text);
        if (NO.matcher(low).find() || !MOVE.matcher(low).find()) return 0;
        Matcher m = AMOUNT.matcher(text);
        while (m.find()) {
            String before = norm(text.substring(Math.max(0, m.start() - 22), m.start()));
            if (before.contains("saldo") || before.contains("disponible") || before.contains("cupo")) continue;
            try { return Long.parseLong(m.group(1).replaceAll("[.,\\u00a0 ]", "")); } catch (NumberFormatException e) { return 0; }
        }
        return 0;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (!Store.prefs(this).getBoolean("detect_on", true)) return;
            String pkg = sbn.getPackageName();
            if (pkg.equals(getPackageName()) || SKIP.contains(pkg) || Store.isIgnored(this, pkg)) return;
            Notification n = sbn.getNotification();
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            Bundle e = n.extras;
            if (e == null) return;
            String title = str(e.getCharSequence(Notification.EXTRA_TITLE));
            String text = str(e.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (text.isEmpty()) text = str(e.getCharSequence(Notification.EXTRA_TEXT));
            long a = gate(title + " " + text);
            if (a <= 0) return;
            if (Store.addPending(this, pkg, label(pkg), title, text, sbn.getPostTime(), a)) FinWidget.refresh(this);
        } catch (Exception ignored) { }
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }

    private String label(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Exception e) { return pkg; }
    }

    /** ¿La persona le dio a Bolsillo el acceso a notificaciones? (funciona desde Android 8) */
    static boolean hasAccess(Context c) {
        String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        String me = new ComponentName(c, BankListener.class).flattenToString();
        for (String s : flat.split(":")) if (s.equals(me)) return true;
        return false;
    }
}
