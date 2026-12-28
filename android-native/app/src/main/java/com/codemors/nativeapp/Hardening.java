package com.codemors.nativeapp;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyInfo;
import android.security.keystore.KeyProperties;
import android.security.keystore.StrongBoxUnavailableException;
import android.view.WindowManager;
import java.security.KeyStore;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;

/** CODE MORS - HARDENING shtese (pa ndryshuar kripto/ratch-et ekzistuese):
 *  - EMCON: fik Wi-Fi me 1 buton (telefonia/NFC nuk preken, kerkon Android 10+ leje).
 *  - StrongBox: hermetizim i alias-it te ri cm_strongbox ne Secure Element kur eshte i disponueshem.
 *  - Dead-man switch: nese PIN-i nuk futet brenda X minutash nga hapja, panic wipe.
 *  - Maskim: pastrimi i clipboard-it + fshirja e preview-it ne Recents (FLAG_SECURE ekziston tashme).
 */
public final class Hardening {
    private Hardening() {}

    // ---------- EMCON ----------
    public static WifiManager wifi(Context ctx) {
        try { return (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE); }
        catch (Exception e) { return null; }
    }
    public static boolean wifiOn(Context ctx) {
        WifiManager wm = wifi(ctx);
        return wm != null && wm.isWifiEnabled();
    }
    /** Fik Wi-Fi-n (EMCON). Kthen true nese u fik ose ishte tashme i fikur. */
    public static boolean emconOff(Context ctx) {
        try {
            WifiManager wm = wifi(ctx);
            if (wm == null) return false;
            if (!wm.isWifiEnabled()) return true;
            return wm.setWifiEnabled(false);
        } catch (SecurityException se) {
            // Android 10+ (API 29+): setWifiEnabled pengohet per aplikacione te zakonshme.
            // Kthen false sinqerisht; UI e drejton te Settings manual.
            return false;
        } catch (Exception e) { return false; }
    }
    public static boolean emconPossible(Context ctx) {
        // API 29+ pengohet nga OS edhe me leje; API 24-28 me CHANGE_WIFI_STATE funksionon.
        return Build.VERSION.SDK_INT < 29 ? true : false;
    }
    public static boolean hasInternet(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            android.net.Network n = cm.getActiveNetwork();
            if (n == null) return false;
            NetworkCapabilities cap = cm.getNetworkCapabilities(n);
            return cap != null && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) { return false; }
    }

    // ---------- STRONGBOX ----------
    public static final class StrongBoxStatus {
        public final boolean available, created, hardwareBacked;
        public final String detail;
        StrongBoxStatus(boolean a, boolean c, boolean h, String d) { available=a; created=c; hardwareBacked=h; detail=d; }
    }
    /** Prova te hermetizoje celesin cm_strongbox ne Secure Element. Pa ndryshim te cm_native_master ekzistues. */
    public static StrongBoxStatus ensureStrongBox(Context ctx) {
        final String alias = "cm_strongbox";
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            SecretKey existing = (SecretKey) ks.getKey(alias, null);
            if (existing != null) {
                boolean hw = isHardwareBacked(existing);
                return new StrongBoxStatus(true, true, hw, hw ? "StrongBox aktiv (Secure Element)" : "Celese softueri i disponueshem");
            }
        } catch (Exception e) { return new StrongBoxStatus(false, false, false, "KeyStore i padisponueshem: " + e.getMessage()); }
        if (Build.VERSION.SDK_INT < 28) return new StrongBoxStatus(false, false, false, "StrongBox kerkon Android 9+ (API 28+)");
        try {
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            KeyGenParameterSpec.Builder b = new KeyGenParameterSpec.Builder(alias,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256);
            if (Build.VERSION.SDK_INT >= 28) b.setIsStrongBoxBacked(true);
            kg.init(b.build());
            SecretKey k = kg.generateKey();
            // Nese nuk eshte StrongBox por softuer, e pranojme ne menyre transparente.
            boolean hw = isHardwareBacked(k);
            return new StrongBoxStatus(hw, true, hw, hw ? "StrongBox aktiv (Secure Element)" : "Pa StrongBox ne kete pajisje (celesi softuer)");
        } catch (StrongBoxUnavailableException sb) {
            return new StrongBoxStatus(false, false, false, "Secure Element nuk eshte i disponueshem ne kete pajisje");
        } catch (Exception e) {
            return new StrongBoxStatus(false, false, false, "Nuk u krijua dot: " + e.getMessage());
        }
    }
    private static boolean isHardwareBacked(SecretKey k) {
        try {
            KeyInfo info = (KeyInfo) SecretKeyFactory.getInstance(k.getAlgorithm(), "AndroidKeyStore").getKeySpec(k, KeyInfo.class);
            // Kontrollojme isInsideSecureHardware (StrongBox/TEE)
            return info.isInsideSecureHardware();
        } catch (Exception e) { return false; }
    }

    // ---------- DEAD-MAN SWITCH ----------
    private static final String PREF = "cmhard";
    private static final long[] OPTIONS = {0L, 5L*60000L, 15L*60000L, 30L*60000L, 60L*60000L, 24L*3600000L};
    public static long getTimeoutMs(Context ctx) {
        try { return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong("dm", 0L); }
        catch (Exception e) { return 0L; }
    }
    public static void setTimeoutMs(Context ctx, long ms) {
        try { ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putLong("dm", ms).apply(); }
        catch (Exception ignored) {}
    }
    public static String timeoutLabel(long ms) {
        if (ms <= 0) return "OFF";
        if (ms == 5L*60000L) return "5 min";
        if (ms == 15L*60000L) return "15 min";
        if (ms == 30L*60000L) return "30 min";
        if (ms == 60L*60000L) return "1 ore";
        if (ms == 24L*3600000L) return "24 ore";
        return String.valueOf(ms/60000L)+" min";
    }
    public static long[] timeoutOptionsMs() { return OPTIONS.clone(); }
    private static final java.util.concurrent.ScheduledExecutorService DEADMAN =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "cm-deadman"); t.setDaemon(true); return t; });
    private static java.util.concurrent.ScheduledFuture<?> deadFuture;
    private static final Object DEAD_LOCK = new Object();
    /** Nis timer-in: nese PIN-i nuk konfirmohet brenda kohes, behet panic wipe. */
    public static void arm(Context ctx, Runnable onWipe) {
        disarm();
        long ms = getTimeoutMs(ctx);
        if (ms <= 0) return;
        Context app = ctx.getApplicationContext();
        synchronized (DEAD_LOCK) {
            deadFuture = DEADMAN.schedule(() -> {
                try { onWipe.run(); } catch (Exception ignored) {}
            }, ms, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
    }
    public static void disarm() {
        synchronized (DEAD_LOCK) {
            if (deadFuture != null) { deadFuture.cancel(false); deadFuture = null; }
        }
    }

    // ---------- MASKIM ----------
    /** Pastron clipboard-in (mesazhi LAN/ekziston ne clipboard). */
    public static void clearClipboard(Context ctx) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("", ""));
        } catch (Exception ignored) {}
    }
    /** Fsheh preview-in ne Recents (FLAG_SECURE e mbulon ekranin por jo thumbnail); perdor excludeFromRecents ne manifest per kete aktivitet. */
    public static void protectWindow(Activity a) {
        try { a.getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE); } catch (Exception ignored) {}
    }

    // ---------- BIO ----------
    /** Biometria eshte e disponueshme dhe regjistruar? (pa librari shtese: framework BiometricPrompt API 28+) */
    public static boolean biometricAvailable(Context ctx) {
        try {
            android.hardware.biometrics.BiometricManager bm =
                    (android.hardware.biometrics.BiometricManager) ctx.getSystemService(Context.BIOMETRIC_SERVICE);
            if (bm == null) return false;
            int r = bm.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG);
            return r == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Exception e) { return false; }
    }
    public static boolean biometricEnabled(Context ctx) {
        try { return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("bio", false); }
        catch (Exception e) { return false; }
    }
    public static void setBiometricEnabled(Context ctx, boolean v) {
        try { ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("bio", v).apply(); }
        catch (Exception ignored) {}
    }
}
