package com.codemors.nativeapp;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Pika 5: kontroll pasiv i postures se pajisjes (ne sfond, pa bllokim).
 *  Vetem sinjale: patch level, lock screen, emulator, rekomandim pajisjeje.
 *  Nuk eshte verdict sigurie — spyware ne kernel nuk detektohet nga ketu. */
public final class DevicePosture {
    public static final class Report {
        public final List<String> warnings = new ArrayList<>();
        public String patchLevel = "?";
        public int patchAgeDays = -1;
        public boolean lockscreen = true;
        public boolean emulator = false;
        public String device = "?";
        public String deviceAdvice = "";
    }

    public static Report check(Context ctx) {
        Report r = new Report();
        r.device = Build.MANUFACTURER + " " + Build.MODEL;

        // --- security patch level (Build.VERSION.SECURITY_PATCH, eshte publik) ---
        try {
            String sp = Build.VERSION.SECURITY_PATCH;
            r.patchLevel = sp != null ? sp : "?";
            if (sp != null && sp.length() >= 10) {
                Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(sp.substring(0, 10));
                r.patchAgeDays = (int) ((System.currentTimeMillis() - d.getTime()) / 86400000L);
            }
        } catch (Exception ignored) {}
        if (r.patchAgeDays > 90)
            r.warnings.add("Patch i vjeter (" + r.patchLevel + ", ~" + r.patchAgeDays + " dite) — perditeso OS-in sa me pare");
        else if (r.patchAgeDays > 60)
            r.warnings.add("Patch mbi 2 muaj i vjeter (" + r.patchLevel + ")");

        // --- lock screen? ---
        try {
            KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            r.lockscreen = km != null && km.isDeviceSecure();
        } catch (Exception ignored) {}
        if (!r.lockscreen)
            r.warnings.add("Pa lock-screen te sigurt (PIN/biometrik) — vendose nje te forte");

        // --- emulator? ---
        r.emulator = Build.FINGERPRINT.startsWith("generic")
                || Build.FINGERPRINT.toLowerCase(Locale.ROOT).contains("emulator")
                || Build.MODEL.contains("sdk")
                || Build.HARDWARE.contains("goldfish")
                || Build.HARDWARE.contains("ranchu");
        if (r.emulator)
            r.warnings.add("Mjedis emulator — mos perdor CodeMors per biseda reale ketu");

        // --- rooted / debuggable sinjale te buta ---
        String[] suPaths = {"/system/bin/su", "/system/xbin/su", "/sbin/su", "/vendor/bin/su"};
        for (String p : suPaths) {
            try { if (new java.io.File(p).exists()) { r.warnings.add("Gjurme root (su)"); break; } }
            catch (Exception ignored) {}
        }
        try {
            if ((ctx.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0)
                r.warnings.add("App i build-uar ne menyre debuggable");
        } catch (Exception ignored) {}

        // --- rekomandim pajisjeje (informues, jo bllokues) ---
        boolean pixel8plus = false;
        try {
            String m = (Build.MANUFACTURER + " " + Build.MODEL).toLowerCase(Locale.ROOT);
            pixel8plus = m.contains("pixel 8") || m.contains("pixel 9") || m.contains("pixel 10");
        } catch (Exception ignored) {}
        r.deviceAdvice = pixel8plus
                ? "Pajisje e rekomanduar (Pixel 8+): aktivizo Advanced Protection / GrapheneOS, MTE, auto-reboot"
                : "Per rrezik te larte: Pixel 8+ me GrapheneOS ose Android 16 Advanced Protection (auto-reboot 72h, USB lock, MTE)";
        return r;
    }

    /** Teksti i shkurtër për bannerin diskret (vetëm nëse ka warnings). */
    public static String bannerText(Report r) {
        if (r.warnings.isEmpty()) return null;
        return "🛡 Device: " + String.join(" · ", r.warnings);
    }

    /** Teksti i plotë për dialogun informues. */
    public static String fullText(Report r) {
        StringBuilder sb = new StringBuilder();
        sb.append("Pajisja: ").append(r.device).append("\n");
        sb.append("Security patch: ").append(r.patchLevel);
        if (r.patchAgeDays >= 0) sb.append(" (~").append(r.patchAgeDays).append(" dite te vjetra)");
        sb.append("\nLock-screen i sigurt: ").append(r.lockscreen ? "PO" : "JO");
        sb.append("\nEmulator: ").append(r.emulator ? "PO" : "jo");
        sb.append("\n\n");
        if (r.warnings.isEmpty()) sb.append("Pa paralajmerime.\n");
        else for (String w : r.warnings) sb.append("• ").append(w).append("\n");
        sb.append("\n").append(r.deviceAdvice);
        sb.append("\n\nKufizim: ky kontroll eshte sinjal, jo prove sigurie. Spyware ne kernel/baseband nuk detektohet nga app-i.");
        return sb.toString();
    }
}