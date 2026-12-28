package com.codemors.nativeapp;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

/** CODE MORS - Graphene Tools.
 *  Lidhje opsionale me aplikacionet zyrtare open-source te GrapheneOS.
 *  Keto aplikacione NUK paketohen brenda CODE MORS dhe NUK perfshihen ne APK;
 *  perdoruesi i instalon vetem nga burimi zyrtar i GrapheneOS, pastaj paneli
 *  i hap ato. Vanadium dhe Seedvault jane te lidhura me sistemin GrapheneOS;
 *  ato nuk duhet te instalohen si APK te zakonshme jashte GrapheneOS.
 *  Paketat e verifikuara: app.grapheneos.camera, app.grapheneos.pdfviewer,
 *  app.attestation.auditor, org.torproject.android. */
public final class GrapheneTools {
    private GrapheneTools() {}

    public static class Tool {
        public final String name;
        public final String pkg;
        public final String purpose;
        public final String note;
        public final String url;
        public final boolean recommended;
        public Tool(String name, String pkg, String purpose, String note, String url, boolean rec) {
            this.name=name; this.pkg=pkg; this.purpose=purpose; this.note=note; this.url=url; this.recommended=rec;
        }
    }

    public static Tool[] tools() {
        return new Tool[] {
            new Tool("Graphene Camera", "app.grapheneos.camera",
                "Kamera + QR/barcode scan pa metadata te panevojshme.",
                "Instalo nga GrapheneOS App Store/GitHub releases ose Play Store (app.grapheneos.camera.play).",
                "https://github.com/GrapheneOS/Camera/releases", true),
            new Tool("Auditor", "app.attestation.auditor",
                "Verifikim pajisjeje me hardware attestation dhe QR.",
                "Per pajisjet GrapheneOS; ne Android stok perdoret si sinjal, jo si prove absolute.",
                "https://github.com/GrapheneOS/Auditor/releases", true),
            new Tool("PDF Viewer", "app.grapheneos.pdfviewer",
                "Hape PDF-ne ne sandbox te izoluar, pa parsime te rrezikshme ne aplikacion.",
                "Merr nga GrapheneOS App Store/GitHub ose Play Store (app.grapheneos.pdfviewer.play).",
                "https://github.com/GrapheneOS/PdfViewer/releases", false),
            new Tool("Orbot (Tor)", "org.torproject.android",
                "Rrjedhje e bounce-it permes Tor SOCKS, pa zbuluar IP-ne te peer-i/serveri.",
                "Opsionale; ISP ende sheh perdorimin e Tor-it.",
                "https://orbot.app/en/", true),
            new Tool("App Store (GrapheneOS)", "app.grapheneos.apps",
                "Klienti zyrtar i depozitave GrapheneOS ne GrapheneOS.",
                "Vetem ne GrapheneOS; mos e instalo si APK te rastesishem jashte tij.",
                "https://github.com/GrapheneOS/Apps/releases", false),
            new Tool("Vanadium", "app.vanadium.browser",
                "Browser/WebView i hardenuar i GrapheneOS.",
                "VETEM ne GrapheneOS; nuk ofrohet zyrtarisht per Android stok dhe ne stok nuk jep WebView as hardening-un e OS-it.",
                "https://grapheneos.org/source", false),
            new Tool("Info", "app.grapheneos.info",
                "Info rreth versionit te OS dhe perditesimeve GrapheneOS.",
                "Vetem ne GrapheneOS.",
                "https://github.com/GrapheneOS/Info/releases", false),
        };
    }

    public static boolean isInstalled(Context ctx, String pkg) {
        try { ctx.getPackageManager().getPackageInfo(pkg, 0); return true; }
        catch (PackageManager.NameNotFoundException e) { return false; }
        catch (Exception e) { return false; }
    }

    /** Hape aplikacionin e instaluar; kthen true nese u hap. */
    public static boolean open(Context ctx, String pkg) {
        Intent i = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i); return true; }
        catch (Exception e) { return false; }
    }

    /** Hape faqen zyrtare te shkarkimit ne browser. */
    public static boolean openUrl(Context ctx, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return true;
        } catch (ActivityNotFoundException e) { return false; }
        catch (Exception e) { return false; }
    }

    public static String statusLine(Context ctx, Tool t) {
        return (t.recommended ? "[REKOMANDUAR] " : "[opsionale] ") + t.name + " - "
            + (isInstalled(ctx, t.pkg) ? "i instaluar" : "mungon") + "  (" + t.pkg + ")";
    }
}
