package com.codemors.nativeapp;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** CODE MORS - PQ HARDENING (ML-KEM-768 hybrid) per Android.
 *  Rrjedha e çiftëzimit (e njejta logjike si mors-app.html):
 *   - Secila pajisje ka nje keypair ML-KEM-768 (1184/2400) te sajin.
 *   - QR pairing mbart pq=Base64(publicKeys).
 *   - Pala qe skanon bejn encap(pqPub) -> {ct, ssPQ}, e dergon ct si mesazh
 *     te pare te kanalit te ri ({"type":"pq","ct":...}) dhe aplikon pqRekey.
 *   - Pala tjeter decap(ct, sk) -> ssPQ -> pqRekey te dy drejtimeve.
 *  Nese njera pale nuk ka PQ, kanali mbetet klasik ECDH (i sigurte, jo i thyer).
 */
public final class PqKem {
    private PqKem() {}

    public static boolean pqAvailable() { return MlKem768.available(); }

    /** [pk(1184), sk(2400)] te reja ML-KEM-768. */
    public static byte[][] generateKeyPair() { return MlKem768.generateKeyPair(new SecureRandom()); }

    /** Encap ndaj public key-t te palit (1184B) -> [ct(1088B), ssPQ(32B)]. */
    public static byte[][] encap(byte[] peerPk) { return MlKem768.encap(peerPk, new SecureRandom()); }

    /** Decap me secret key-n tim (2400B) + ct(1088B) -> ssPQ(32B). */
    public static byte[] decap(byte[] ciphertext, byte[] mySk) { return MlKem768.decap(ciphertext, mySk); }

    /** HKDF-SHA256(ikm, salt=0^32, info, 32) — formulimi i JS. */
    public static byte[] hkdf32(byte[] ikm, String info) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        byte[] salt = new byte[32];
        mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        byte[] prk = mac.doFinal(ikm);
        mac.init(new SecretKeySpec(prk, "HmacSHA256"));
        mac.update(info.getBytes(StandardCharsets.UTF_8));
        mac.update((byte) 0x01);
        byte[] out = mac.doFinal();
        Crypto.zeroize(prk);
        return out;
    }

    /** Hybrid rekey: rk' = HKDF(rk || ssPQ, "GHOST-PQ-v1-hybrid"). */
    public static byte[] pqRekey(byte[] rk, byte[] ssPQ) throws Exception {
        byte[] ikm = new byte[rk.length + (ssPQ == null ? 0 : ssPQ.length)];
        System.arraycopy(rk, 0, ikm, 0, rk.length);
        if (ssPQ != null && ssPQ.length > 0) System.arraycopy(ssPQ, 0, ikm, rk.length, ssPQ.length);
        byte[] out = hkdf32(ikm, "GHOST-PQ-v1-hybrid");
        Crypto.zeroize(ikm);
        return out;
    }

    /** Dimensionet ML-KEM-768: pk=1184, sk=2400, ct=1088. */
    public static int[] mlkem768Sizes() { return new int[]{1184, 2400, 1088}; }
}
