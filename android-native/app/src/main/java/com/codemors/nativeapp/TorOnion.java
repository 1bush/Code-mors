package com.codemors.nativeapp;

import android.content.Context;
import java.security.MessageDigest;
import java.util.Base64;

/** SHTESE (2): TOR ONION TRANSPORT + START OFFLINE (Cwtch-style) - opt-in, bërthama e paprekur.
 *  - onionAddress(ed25519Pub): forma v3 pa ".onion"? --> base32(SHA3-256(pub)||pub||checksum||0x03) ne 56 karaktere.
 *    Kjo eshte adresa qe do te publikonin Cwtch/Ricochet nga celesi i tyre ed25519; pa Tor daemon ajo eshte
 *    VETEM nje adrese per t'u përdorur nga Orbot/Tor nese ai eshte i pranishem.
 *  - Start Offline (Cwtch): preferenca qe nuk hap listenerin/internet-in; mesh lokal mbetet i disponueshem.
 *    Kur ON: MtHybridMesh duhet lexuar nga UI ("TOR: OFFLINE") dhe asnje lidhje interneti nuk fillohet.
 *  - VINI RE: ky modul NUK perfshin daemon Tor dhe nuk pretendon anonimite te plote pa Orbot/Tor te instaluar;
 *    thjesht nxjerr adresen onion v3 nga celesi ed25519 ekzistues i aplikacionit (edpk) dhe menaxhon preferencen Offline.
 *  Realiteti: pa Tor te instaluar, "dark web" mbetet vetem nje etiketë - kete e themi sinqerisht ne UI.
 */
public final class TorOnion {
    private TorOnion() {}

    private static final String PREF = "cmhard"; // i njejti store si Hardening (bio/dm atje)

    // ---------- START OFFLINE ----------
    public static boolean startOffline(Context ctx) {
        try { return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("startOffline", false); }
        catch (Exception e) { return false; }
    }
    public static void setStartOffline(Context ctx, boolean v) {
        try { ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("startOffline", v).apply(); }
        catch (Exception ignored) {}
    }

    // ---------- ONION v3 ADDRESS ----------
    /** Adresa onion v3 (56 char, pa ".onion") nga ed25519 public key (32B ose X.509 DER). */
    public static String onionV3(String edPubHex) throws Exception {
        if (edPubHex == null || edPubHex.isEmpty()) return "";
        byte[] raw = Crypto.hexToBytes(edPubHex);
        // X.509 DER (272B) -> merr 32B e fundit (kyci bruto)
        byte[] pub;
        if (raw.length == 32) pub = raw;
        else if (raw.length > 32) pub = java.util.Arrays.copyOfRange(raw, raw.length - 32, raw.length);
        else throw new IllegalArgumentException("ed25519 pub too short");
        byte[] hash = sha3_256(pub);
        byte[] checksumInput = concat(".onion checksum".getBytes("UTF-8"), pub, new byte[]{3});
        byte[] csFull = sha3_256(checksumInput);
        byte[] checksum = java.util.Arrays.copyOfRange(csFull, 0, 2);
        byte[] payload = concat(hash, pub, checksum, new byte[]{3});
        String b32 = Base32.encodeLower(payload);
        // v3 payload = 35B -> 56 char base32
        return b32;
    }
    public static String onionFull(String edPubHex) throws Exception {
        String a = onionV3(edPubHex);
        return a.isEmpty() ? a : a + ".onion";
    }
    private static byte[] sha3_256(byte[] d) throws Exception {
        return MessageDigest.getInstance("SHA3-256").digest(d);
    }
    private static byte[] concat(byte[]... ps) {
        int n = 0; for (byte[] p : ps) n += p.length;
        byte[] o = new byte[n]; int at = 0;
        for (byte[] p : ps) { System.arraycopy(p, 0, o, at, p.length); at += p.length; }
        return o;
    }

    // ---------- BASE32 (RFC4648, lowercase pa padding) ----------
    static final class Base32 {
        private static final char[] ALPHABET = "abcdefghijklmnopqrstuvwxyz234567".toCharArray();
        private Base32() {}
        static String encodeLower(byte[] data) {
            StringBuilder sb = new StringBuilder((data.length * 8 + 4) / 5);
            int buffer = 0, bits = 0;
            for (byte b : data) {
                buffer = (buffer << 8) | (b & 0xff);
                bits += 8;
                while (bits >= 5) {
                    int idx = (buffer >> (bits - 5)) & 31;
                    sb.append(ALPHABET[idx]);
                    buffer &= (bits == 5) ? 0 : ((1 << (bits - 5)) - 1);
                    bits -= 5;
                }
            }
            if (bits > 0) sb.append(ALPHABET[(buffer << (5 - bits)) & 31]);
            return sb.toString();
        }
    }

    /** Status i sinqerte per UI: ka Orbot? StartOffline ON/OFF? Adresa? */
    public static String statusLine(Context ctx) {
        try {
            boolean off = startOffline(ctx);
            boolean orbot;
            try { orbot = MtHybridMesh.orbotPresent(ctx); } catch (Exception e) { orbot = false; }
            String addr = "";
            try {
                String edHex = Store.get("edpk");
                if (edHex != null) addr = onionFull(edHex);
            } catch (Exception ignored) {}
            StringBuilder sb = new StringBuilder();
            sb.append("Start Offline: ").append(off ? "ON (pa internet/listener)" : "OFF").append("\n");
            sb.append("Orbot/Tor: ").append(orbot ? "i pranishem" : "mungon (Tor nuk eshte aktiv)").append("\n");
            if (!addr.isEmpty()) sb.append("Adresa ime onion v3: ").append(addr).append("\n");
            else sb.append("Adresa onion: (gjenero edpk te jete QR sign aktiv)\n");
            sb.append("\nVini re: pa Orbot/Tor daemon, onion eshte vetem adrese; transporti mbetet mesh/relay ekzistues.");
            return sb.toString();
        } catch (Exception e) { return "TOR: gabim " + e.getMessage(); }
    }
}
