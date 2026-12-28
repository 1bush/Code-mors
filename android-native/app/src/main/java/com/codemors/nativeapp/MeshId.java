package com.codemors.nativeapp;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** CODE MORS - Hybrid IP Mesh: MeshId.
 *  Identiteti = celes publik, KURRE IP/MAC. Tag-et e zbulimit jane efemere
 *  rrotulluese (HMAC-SHA256 nga sekreti i pairimit + dritare kohe), te njohura
 *  vetem nga pajisjet e pairuara: te tjeret shohin vlera pa kuptim, te lidhura
 *  me asgje stabile. Modeli Briar/BTP. Pure-Java, pa dependenca Android. */
public final class MeshId {
    private MeshId() {}

    /** Gjatësia e dritares se tag-ut ne sekonda. 15 min pike e mire: mjaftueshem
     *  e shkurter per pa-lidhshmeri, mjaftueshem e gjate per tolerim te ores/kohe. */
    public static final long TAG_WINDOW_SEC = 900L;

    /** Gjenero sekret pairimi te ri per nje kontakt (256 bit). Ruaj vetem te
     *  vulosur ne Keystore (Store), asnjehere ne rrjet. */
    public static byte[] newPairingSecret() {
        byte[] s = new byte[32];
        new SecureRandom().nextBytes(s);
        return s;
    }

    /** Tag-u i zbulimit per nje dritare kohe: HMAC_SHA256(secret, "CMTAG1"||bucket). */
    public static byte[] tag(byte[] secret, long bucket) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            mac.update("CMTAG1".getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            mac.update(longBytes(bucket));
            return mac.doFinal();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    public static long bucketOf(long unixSec) { return unixSec / TAG_WINDOW_SEC; }

    /** Tag-u aktual + ai fqinjeve per tolerim oraresh: [bucket, bucket+1, bucket-1]. */
    public static byte[][] tagsForWindow(byte[] secret, long unixSec) {
        long b = bucketOf(unixSec);
        return new byte[][]{ tag(secret, b), tag(secret, b + 1), tag(secret, b - 1) };
    }

    /** A i perket ky tag sekretit tone, ne dritaren aktuale apo ngjitur? */
    public static boolean matches(byte[] secret, byte[] candidate, long unixSec) {
        if (secret == null || candidate == null) return false;
        for (byte[] t : tagsForWindow(secret, unixSec)) {
            if (MessageDigest.isEqual(t, candidate)) return true;
        }
        return false;
    }

    /** ID publike e pajisjes nga celesi i saj: SHA-256(pubkey) ne hex (64 shenja).
     *  Asnje adrese rrjeti; vetem identitet kriptografik. */
    public static String publicIdFromKey(byte[] pubKey) {
        if (pubKey == null || pubKey.length == 0) return "";
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(pubKey);
            StringBuilder sb = new StringBuilder(64);
            for (byte b : h) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    public static String hex(byte[] data) {
        if (data == null) return "";
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }

    public static byte[] unhex(String s) {
        try {
            if (s == null || (s.length() % 2) != 0) return null;
            byte[] out = new byte[s.length() / 2];
            for (int i = 0; i < out.length; i++)
                out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
            return out;
        } catch (Exception e) { return null; }
    }

    static byte[] longBytes(long v) {
        byte[] b = new byte[8];
        for (int i = 7; i >= 0; i--) { b[i] = (byte) (v & 0xff); v >>= 8; }
        return b;
    }
}
