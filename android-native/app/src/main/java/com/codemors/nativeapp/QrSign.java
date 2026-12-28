package com.codemors.nativeapp;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import android.util.Base64;

/** (2) NENSHKRIMI ED25519 ne QR pairing (nga Session model):
 *  Lidhet ghost-name + ECDH-pub + PQ-pub me nje nenshkrim. QR qe nuk verifikohet -> MITM/zevendësim evident.
 *  Ruhet ne Store si pqsig/pqsk-sign equivalents (edpk/edsk). Pa ndryshuar bërthamën.
 */
public final class QrSign {
    private QrSign() {}
    public static boolean available() {
        try { KeyPairGenerator.getInstance("Ed25519"); return true; } catch (Exception e) { return false; }
    }
    public static KeyPair gen() throws Exception { return KeyPairGenerator.getInstance("Ed25519").generateKeyPair(); }
    public static byte[] sign(PrivateKey priv, String payloadStr) throws Exception {
        Signature s = Signature.getInstance("Ed25519"); s.initSign(priv); s.update(payloadStr.getBytes(StandardCharsets.UTF_8));
        return s.sign();
    }
    public static boolean verify(PublicKey pub, String payloadStr, byte[] sigBytes) {
        try { Signature s = Signature.getInstance("Ed25519"); s.initVerify(pub); s.update(payloadStr.getBytes(StandardCharsets.UTF_8)); return s.verify(sigBytes); }
        catch (Exception e) { return false; }
    }
    public static String canonical(String ghost, String ecdhPubHex, String pqB64) {
        return "CM-QR-SIGN-V1|" + (ghost==null?"":ghost) + "|" + (ecdhPubHex==null?"":ecdhPubHex) + "|" + (pqB64==null?"":pqB64);
    }
    public static String b64(byte[] b) { return Base64.encodeToString(b, Base64.NO_WRAP); }
    public static byte[] unb64(String s) { return Base64.decode(s, Base64.NO_WRAP); }
    public static String hex(byte[] b) { return Crypto.bytesToHex(b); }
    public static byte[] unhex(String h) { return Crypto.hexToBytes(h); }
}
