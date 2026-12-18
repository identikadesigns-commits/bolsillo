package com.bolsillo.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.RemoteViews;

/** Widget 4×2: gastado en la quincena, mes, ingresos, en qué se fue más, y dos botones de registro. */
public class FinWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c));
    }

    /** Llamar cada vez que cambian los datos. */
    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, FinWidget.class));
        if (ids.length > 0) {
            RemoteViews v = build(c);
            for (int id : ids) m.updateAppWidget(id, v);
        }
    }

    static PendingIntent open(Context c, String mode, int req) {
        Intent i = new Intent(c, MainActivity.class)
                .putExtra("mode", mode)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static RemoteViews build(Context c) {
        Store.Summary s = Store.summary(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.w_label, s.label);
        v.setTextViewText(R.id.w_amount, Store.money(s.quincena));
        String info;
        if (!s.hasBanks) info = "Toca para empezar";
        else if (s.mes == 0 && s.ingresos == 0) info = "Nada este mes todavía";
        else {
            info = "Mes " + Store.money(s.mes);
            if (s.ingresos > 0) info += "  ·  Ingresos " + Store.money(s.ingresos);
            if (s.topCat != null) info += "  ·  Más en " + s.topCat;
        }
        // Avisos de bancos por confirmar: ocupan la línea de info y el toque lleva directo a confirmarlos.
        int pend = Store.pendingCount(c);
        if (pend > 0 && s.hasBanks) {
            String k = "● " + pend + (pend == 1 ? " movimiento por confirmar" : " movimientos por confirmar");
            SpannableString t = new SpannableString(k);
            t.setSpan(new ForegroundColorSpan(0xFFC8F03C), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setSpan(new ForegroundColorSpan(0xFFFFFFFF), 2, k.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setTextViewText(R.id.w_info, t);
        } else v.setTextViewText(R.id.w_info, info);
        // "Te queda": ingresos del mes menos gastos del mes (lo mismo que muestra la app).
        if (s.hasBanks && (s.mes > 0 || s.ingresos > 0)) {
            long left = s.ingresos - s.mes;
            String k = left < 0 ? "Te pasaste " : "Te queda ";
            String val = left < 0 ? Store.money(-left) : Store.money(left);
            SpannableString t = new SpannableString(k + val);
            t.setSpan(new ForegroundColorSpan(0xFFA3A9B5), 0, k.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), k.length(), t.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setSpan(new ForegroundColorSpan(left < 0 ? 0xFFFF9B8A : 0xFFC8F03C), k.length(), t.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setTextViewText(R.id.w_left, t);
            v.setViewVisibility(R.id.w_left, View.VISIBLE);
        } else {
            v.setViewVisibility(R.id.w_left, View.GONE);
        }
        v.setImageViewBitmap(R.id.w_bars, bars(c, s));
        v.setOnClickPendingIntent(R.id.w_root, open(c, pend > 0 ? "pend" : "", 1));
        v.setOnClickPendingIntent(R.id.w_add_g, open(c, "gasto", 2));
        v.setOnClickPendingIntent(R.id.w_add_i, open(c, "ingreso", 3));
        return v;
    }

    /** La tira de días de la quincena (misma idea que en la app). */
    static Bitmap bars(Context c, Store.Summary s) {
        float dp = c.getResources().getDisplayMetrics().density;
        int w = (int) (96 * dp), h = (int) (56 * dp);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int n = Math.max(1, s.perDay.length);
        float gap = 2 * dp;
        float bw = (w - gap * (n - 1)) / n;
        long max = 1;
        for (long x : s.perDay) max = Math.max(max, x);
        float r = Math.min(bw / 2, 2 * dp);
        for (int i = 0; i < n; i++) {
            long val = i < s.perDay.length ? s.perDay[i] : 0;
            float bh;
            if (i > s.todayIndex || val == 0) bh = 3 * dp;
            else bh = Math.max(4 * dp, h * (float) val / max);
            if (i == s.todayIndex) p.setColor(0xFFC8F03C);
            else if (i > s.todayIndex) p.setColor(0xFF2A2E37);
            else if (val > 0) p.setColor(0xFFE9EBEF);
            else p.setColor(0xFF3A3F4A);
            float x = i * (bw + gap);
            cv.drawRoundRect(new RectF(x, h - bh, x + bw, h), r, r, p);
        }
        return b;
    }
}
