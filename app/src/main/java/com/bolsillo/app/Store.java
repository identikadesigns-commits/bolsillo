package com.bolsillo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Datos de la app (un JSON en SharedPreferences) y los cálculos que necesita el widget. */
final class Store {
    private Store() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("bolsillo", Context.MODE_PRIVATE);
    }

    static String load(Context c) { return prefs(c).getString("data", ""); }

    static void save(Context c, String json) { prefs(c).edit().putString("data", json).apply(); }

    static final String[] MES = {"ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"};
    static final Map<String, String> CAT = new HashMap<>();
    static {
        String[][] c = {{"comida", "Comida"}, {"mercado", "Mercado"}, {"transporte", "Transporte"}, {"hogar", "Hogar"},
                {"servicios", "Servicios"}, {"salud", "Salud"}, {"ocio", "Ocio"}, {"compras", "Compras"}, {"otros", "Otros"}};
        for (String[] p : c) CAT.put(p[0], p[1]);
    }

    static String iso(Calendar d) {
        return String.format(Locale.US, "%04d-%02d-%02d", d.get(Calendar.YEAR), d.get(Calendar.MONTH) + 1, d.get(Calendar.DAY_OF_MONTH));
    }

    static String money(long n) {
        String s = Long.toString(Math.abs(n));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) b.append('.');
            b.append(s.charAt(i));
        }
        return (n < 0 ? "− $ " : "$ ") + b;
    }

    /** Resumen del periodo actual para el widget. */
    static final class Summary {
        String label = "";
        long quincena, mes, ingresos;
        String topCat = null;
        long[] perDay = new long[0];
        int todayIndex = 0;
        boolean hasBanks = false;
    }

    static Summary summary(Context c) {
        Summary s = new Summary();
        Calendar now = Calendar.getInstance();
        int day = now.get(Calendar.DAY_OF_MONTH);
        int last = now.getActualMaximum(Calendar.DAY_OF_MONTH);
        int qStart = day <= 15 ? 1 : 16, qEnd = day <= 15 ? 15 : last;
        s.label = "Quincena · " + qStart + "–" + qEnd + " " + MES[now.get(Calendar.MONTH)];
        s.perDay = new long[qEnd - qStart + 1];
        s.todayIndex = day - qStart;
        String month = iso(now).substring(0, 7);
        Map<String, Long> byCat = new HashMap<>();
        try {
            String raw = load(c);
            if (raw.isEmpty()) return s;
            JSONObject d = new JSONObject(raw);
            JSONArray banks = d.optJSONArray("banks");
            s.hasBanks = banks != null && banks.length() > 0;
            JSONArray tx = d.optJSONArray("tx");
            if (tx == null) return s;
            for (int i = 0; i < tx.length(); i++) {
                JSONObject x = tx.optJSONObject(i);
                if (x == null) continue;
                String date = x.optString("d", "");
                if (date.length() < 10 || !date.startsWith(month)) continue;
                long a = x.optLong("a", 0);
                int dd = Integer.parseInt(date.substring(8, 10));
                if ("i".equals(x.optString("t"))) { s.ingresos += a; continue; }
                s.mes += a;
                String cat = x.optString("c", "otros");
                byCat.put(cat, byCat.getOrDefault(cat, 0L) + a);
                if (dd >= qStart && dd <= qEnd) {
                    s.quincena += a;
                    s.perDay[dd - qStart] += a;
                }
            }
        } catch (Exception ignored) { }
        long best = 0;
        for (Map.Entry<String, Long> e : byCat.entrySet()) {
            if (e.getValue() > best) { best = e.getValue(); s.topCat = CAT.getOrDefault(e.getKey(), "Otros"); }
        }
        return s;
    }

    /** ¿Hay algo registrado hoy? (para el recordatorio) */
    static boolean anythingToday(Context c) {
        String today = iso(Calendar.getInstance());
        try {
            String raw = load(c);
            if (raw.isEmpty()) return false;
            JSONArray tx = new JSONObject(raw).optJSONArray("tx");
            if (tx == null) return false;
            for (int i = 0; i < tx.length(); i++) {
                JSONObject x = tx.optJSONObject(i);
                if (x != null && today.equals(x.optString("d"))) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }
}
