package com.codemors.nativeapp;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** (1) DH RATCHET (Signal-style) me PQ rekey opsional ne cdo hap - shtese, bërthama nuk preket.
 *  - RootK -> HKDF(ECDH + ssPQ optional) -> raketa te reja; chain i ri per drejtim.
 *  - Header i enkriptuar (header-key HMAC) per fshehjen e Nr/DH, deniability nuk pretendohet.
 *  - Përdorimi: Chat mund ta aktivizoje si layer shtese mbi chain klasike; fallback klasik nese mungon PQ.
 *  NOT bit-kompatibel me Signal/PQXDH - strukturë e ngjashme, implementim i pavarur.
 */
public final class DhRatchet {
    private DhRatchet() {}

    public static KeyPair newEphemeral() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        return g.generateKeyPair();
    }
    public static byte[] ecdh(PrivateKey priv, PublicKey pub) throws Exception {
        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(priv); ka.doPhase(pub, true);
        return ka.generateSecret();
    }
    /** rk' = HKDF(rk || dhOut || ssPQ?) — dominet e ndara. */
    public static byte[][] rootStep(byte[] rk, byte[] dhOut, byte[] ssPQ) throws Exception {
        byte[] ikm = concat(rk, dhOut);
        if (ssPQ != null && ssPQ.length == 32) ikm = concat(ikm, ssPQ);
        Mac mac = Mac.getInstance("HmacSHA256");
        byte[] salt = new byte[32]; mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        byte[] prk = mac.doFinal(ikm);
        byte[][] outs = new byte[2][];
        mac.init(new SecretKeySpec(prk, "HmacSHA256")); mac.update("CM-DHRATCHET-ROOT-v1".getBytes(StandardCharsets.UTF_8)); mac.update((byte)1);
        outs[0] = mac.doFinal(); // new rk
        mac.init(new SecretKeySpec(prk, "HmacSHA256")); mac.update("CM-DHRATCHET-CHAIN-v1".getBytes(StandardCharsets.UTF_8)); mac.update((byte)1);
        outs[1] = mac.doFinal(); // new ck
        Crypto.zeroize(ikm); Crypto.zeroize(prk);
        return outs; // [newRk, newCk]
    }
    /** Header i enkriptuar: encKey=HMAC(hk,"HDR"), mask = HMAC(encKey, dhPub||N). */
    public static byte[] headerKey(byte[] hk) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(hk, "HmacSHA256"));
        return mac.doFinal("CM-HDRK-v1".getBytes(StandardCharsets.UTF_8));
    }
    public static byte[] mixHeader(byte[] hk, byte[] dhPubBytes, int nr) throws Exception {
        byte[] ek = headerKey(hk);
        Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(ek, "HmacSHA256"));
        byte[] in = concat(dhPubBytes, intBE(nr));
        byte[] mask = mac.doFinal(in);
        Crypto.zeroize(ek);
        return mask;
    }
    public static byte[][] chainStep(byte[] ck) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(ck, "HmacSHA256"));
        byte[] mk = mac.doFinal("CM-RATCHET-MSG-V1".getBytes(StandardCharsets.UTF_8));
        mac.init(new SecretKeySpec(ck, "HmacSHA256"));
        byte[] nck = mac.doFinal("CM-RATCHET-NEXT-V1".getBytes(StandardCharsets.UTF_8));
        return new byte[][]{mk, nck};
    }
    private static byte[] concat(byte[]... ps) {
        int n = 0; for (byte[] p : ps) n += p.length;
        byte[] o = new byte[n]; int at = 0;
        for (byte[] p : ps) { System.arraycopy(p, 0, o, at, p.length); at += p.length; }
        return o;
    }
    private static byte[] intBE(int v) { return new byte[]{(byte)(v>>>24),(byte)(v>>>16),(byte)(v>>>8),(byte)v}; }
}
