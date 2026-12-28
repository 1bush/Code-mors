package com.codemors.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;

/** PIN-i kryesor i app-it (jo Duress). Herën e parë ZGJIDH një PIN 4-shifër
 *  (formati “standard”: 4 shifra) — nuk ka PIN default të njëjtë për të gjithë,
 *  sepse ai do të ishte chiavë publike. Ruhet vetëm si PBKDF2-SHA512 hash me salt.
 *  Pastaj mund ta ndryshosh nga Settings. 5 përpjekje të gabuara = panic wipe. */
public final class MtPin {
    private static final String PREF = "cmpin";
    private static final int ITERS = 600_000; // OWASP PBKDF2-HMAC-SHA512
    public static final int MAX_FAILS = 5;

    private MtPin() {}

    public static boolean isSet(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("h", null) != null;
    }

    public static boolean set(Context ctx, String pin) {
        if (!valid(pin)) return false;
        try {
            byte[] salt = Crypto.randomBytes(16);
            byte[] h = Crypto.pbkdf2(("CM_PIN_V1:" + pin).toCharArray(), salt, ITERS, 256);
            String rec = Crypto.bytesToHex(salt) + ":" + Crypto.bytesToHex(h);
            Crypto.zeroize(h);
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("h", rec).apply();
            return true;
        } catch (Exception e) { return false; }
    }

    public static boolean matches(Context ctx, String pin) {
        String rec = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("h", null);
        if (rec == null || pin == null) return false;
        try {
            String[] p = rec.split(":");
            byte[] salt = Crypto.hexToBytes(p[0]);
            byte[] h = Crypto.pbkdf2(("CM_PIN_V1:" + pin).toCharArray(), salt, ITERS, 256);
            boolean ok = java.security.MessageDigest.isEqual(h, Crypto.hexToBytes(p[1])); // constant-time
            Crypto.zeroize(h);
            return ok;
        } catch (Exception e) { return false; }
    }

    public static boolean valid(String pin) {
        // PIN i ri: 6-12 shifra (legacy 4-shifer pranohet vetem per hapje via matches(), jo per vendosje te re)
        if (pin == null || pin.length() < 6 || pin.length() > 12) return false;
        for (int i = 0; i < pin.length(); i++) if (!Character.isDigit(pin.charAt(i))) return false;
        return true;
    }

    /** Formati i pranueshem per HYRJE (hapje aplikacioni): 4-12 shifra, per prapa-perputhshmeri me PIN-et e vjetra 4-shifer. */
    public static boolean validEntry(String pin) {
        if (pin == null || pin.length() < 4 || pin.length() > 12) return false;
        for (int i = 0; i < pin.length(); i++) if (!Character.isDigit(pin.charAt(i))) return false;
        return true;
    }

    static void wipe(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        sp.edit().clear().commit();
    }
}