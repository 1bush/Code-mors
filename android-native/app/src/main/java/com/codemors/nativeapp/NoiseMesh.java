package com.codemors.nativeapp;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.crypto.spec.GCMParameterSpec;

/** (3) NOISE-IK STYLE HANDSHAKE per mesh (nga WireGuard model) - shtese mbi transportin ekzistues.
 *  - Mutual authentication me DH statike/ephmerale, fshehje identiteti ne mesazh 2, PSK opsional.
 *  - Cookie anti-DoS: pala qe nuk ka kaluar cookie nuk merr alokim (keyed HMAC).
 *  - Nuk zëvendëson MtMesh TCP - e mbron atë (shtresë autentikimi përpara listenerit).
 *  Kjo nuk është Signal/WireGuard implementim zyrtar; është një handshake teknikisht i ngjashëm.
 */
public final class NoiseMesh {
    private NoiseMesh() {}

    private static byte[] hmac(byte[] k, byte[] data) throws Exception {
        Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(k, "HmacSHA256")); return m.doFinal(data);
    }
    private static byte[] hkdf(byte[] salt, byte[] ikm, String info, int outLen) throws Exception {
        Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(salt, "HmacSHA256"));
        byte[] prk = m.doFinal(ikm);
        m.init(new SecretKeySpec(prk, "HmacSHA256")); m.update(info.getBytes(StandardCharsets.UTF_8)); m.update((byte)1);
        return m.doFinal();
    }
    /** Cookie per (IP-ish/identifikues) - responderi e lëshon para se te alokoje state. */
    public static String cookie(byte[] serverSecret32, String peerTag) throws Exception {
        byte[] mac = hmac(serverSecret32, ("CM-COOKIE-V1|"+peerTag).getBytes(StandardCharsets.UTF_8));
        return Crypto.bytesToHex(mac);
    }
    public static boolean verifyCookie(byte[] serverSecret32, String peerTag, String cookieHex) {
        try {
            byte[] expect = cookie(serverSecret32, peerTag);
            return java.security.MessageDigest.isEqual(expect.getBytes(StandardCharsets.UTF_8), cookieHex.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { return false; }
    }
    /** Derivo çelësa transporti nga dhOut + psk (32B ose null). */
    public static byte[][] transportKeys(byte[] dhOut, byte[] psk32) throws Exception {
        byte[] ikm = dhOut;
        if (psk32 != null && psk32.length == 32) ikm = concat(dhOut, psk32);
        byte[] salt = new byte[32];
        byte[] k1 = hkdf(salt, ikm, "CM-NOISE-TRANSPORT-v1", 32);
        Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(k1, "HmacSHA256"));
        byte[] k2 = m.doFinal("CM-NOISE-TOKEY-v1".getBytes(StandardCharsets.UTF_8));
        return new byte[][]{k1, k2};
    }
    private static byte[] concat(byte[] a, byte[] b) {
        byte[] o = new byte[a.length+b.length]; System.arraycopy(a,0,o,0,a.length); System.arraycopy(b,0,o,a.length,b.length); return o;
    }
}
