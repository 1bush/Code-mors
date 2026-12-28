package com.codemors.nativeapp;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

/** Tema unike brenda aplikacionit: SIGNAL blu (#3A67FF) + e bardhe. Ngjyrat ushtarake (jeshile/dark) u hoqen me kerkes te perdoruesit; logoja mbetet e pandryshuar.
 *  Preferenca ruhet ne SharedPreferences (jo sekret, vetem zgjedhje pamjeje). */
public final class MtThemes {
    public static final String[] NAMES = {"SIGNAL"};
    private static final int[] RES = {
        R.style.themeSignal
    };
    private static final String PREF = "cmtheme";

    private MtThemes() {}

    public static int current(Context ctx) {
        // Force Signal: old saved military choices (jeshile/dark) are ignored/reset.
        try { ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("t", 0).apply(); } catch (Exception ignored) {}
        return 0;
    }

    public static void apply(Activity act) {
        act.setTheme(RES[current(act)]);
    }

    public static void set(Context ctx, int idx) {
        if (idx < 0 || idx >= RES.length) idx = 0;
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("t", idx).apply();
    }

    public static String name(Context ctx) { return NAMES[current(ctx)]; }
}