package com.codemors.nativeapp;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** (5) XChaCha20-Poly1305 (version 2 opt-in, nga libsodium model) - implementim pure-Java HChaCha + ChaCha20-Poly1305 (RFC8439).
 *  - Nonce 24B random = e sigurt (192-bit), ne vend te AES-GCM 96-bit.
 *  - AEAD me AD domosdo: lidh ciphertext me metadata/identitet.
 *  - Bërthama ekzistuese AES-GCM NUK ndryshohet; ky është vetëm moduli v2.
 *  Perdorim: CryptoV2 me header "CM2|" kur aktivizohet.
 */
public final class XChaCha {
    private XChaCha() {}

    // --- ChaCha bloku (RFC8439) ---
    private static int rotl(int x, int n) { return (x << n) | (x >>> (32 - n)); }
    private static void qr(int[] st, int a, int b, int c, int d) {
        st[a] += st[b]; st[d] ^= st[a]; st[d] = rotl(st[d], 16);
        st[c] += st[d]; st[b] ^= st[c]; st[b] = rotl(st[b], 12);
        st[a] += st[b]; st[d] ^= st[a]; st[d] = rotl(st[d], 8);
        st[c] += st[d]; st[b] ^= st[c]; st[b] = rotl(st[b], 7);
    }
    private static byte[] chachaBlock(byte[] key32, byte[] nonce12, int counter) {
        int[] st = new int[16];
        st[0]=0x61707865; st[1]=0x3320646e; st[2]=0x79622d32; st[3]=0x6b206574;
        for (int i=0;i<8;i++) st[4+i]=le32(key32, i*4);
        st[12]=counter;
        for (int i=0;i<3;i++) st[13+i]=le32(nonce12, i*4);
        int[] w = st.clone();
        for (int r=0;r<10;r++) {
            qr(w,0,4,8,12); qr(w,1,5,9,13); qr(w,2,6,10,14); qr(w,3,7,11,15);
            qr(w,0,5,10,15); qr(w,1,6,11,12); qr(w,2,7,8,13); qr(w,3,4,9,14);
        }
        byte[] out = new byte[64];
        for (int i=0;i<16;i++) put32(out, i*4, w[i]+st[i]);
        return out;
    }
    private static int le32(byte[] b, int off) { return (b[off]&0xff)|((b[off+1]&0xff)<<8)|((b[off+2]&0xff)<<16)|((b[off+3]&0xff)<<24); }
    private static void put32(byte[] b, int off, int v) { b[off]=(byte)v; b[off+1]=(byte)(v>>>8); b[off+2]=(byte)(v>>>16); b[off+3]=(byte)(v>>>24); }

    // --- HChaCha20 (XChaCha) ---
    private static byte[] hchacha(byte[] key32, byte[] nonce16) {
        int[] st = new int[16];
        st[0]=0x61707865; st[1]=0x3320646e; st[2]=0x79622d32; st[3]=0x6b206574;
        for (int i=0;i<8;i++) st[4+i]=le32(key32, i*4);
        for (int i=0;i<4;i++) st[12+i]=le32(nonce16, i*4);
        for (int r=0;r<10;r++) {
            qr(st,0,4,8,12); qr(st,1,5,9,13); qr(st,2,6,10,14); qr(st,3,7,11,15);
            qr(st,0,5,10,15); qr(st,1,6,11,12); qr(st,2,7,8,13); qr(st,3,4,9,14);
        }
        byte[] out = new byte[32];
        put32(out,0,st[0]); put32(out,4,st[1]); put32(out,8,st[2]); put32(out,12,st[3]);
        put32(out,16,st[12]); put32(out,20,st[13]); put32(out,24,st[14]); put32(out,28,st[15]);
        return out;
    }

    private static byte[] chachaStream(byte[] key32, byte[] nonce12, int startCounter, int len) {
        byte[] out = new byte[len];
        int done=0, ctr=startCounter;
        while (done < len) {
            byte[] blk = chachaBlock(key32, nonce12, ctr++);
            int take = Math.min(64, len-done);
            System.arraycopy(blk,0,out,done,take); done+=take;
        }
        return out;
    }
    private static byte[] poly1305(byte[] msg, byte[] oneTimeKey32) throws Exception {
        // Poly1305 me BigInteger (e thjeshte, per mesazhe te shkurtra)
        java.math.BigInteger r = new java.math.BigInteger(1, Arrays.copyOfRange(oneTimeKey32,0,16));
        java.math.BigInteger s = new java.math.BigInteger(1, Arrays.copyOfRange(oneTimeKey32,16,32));
        r = r.and(new java.math.BigInteger("0ffffffc0ffffffc0ffffffc0fffffff",16));
        java.math.BigInteger p = java.math.BigInteger.ONE.shiftLeft(130).subtract(java.math.BigInteger.valueOf(3));
        java.math.BigInteger acc = java.math.BigInteger.ZERO;
        for (int off=0; off<msg.length; off+=16) {
            int take = Math.min(16, msg.length-off);
            byte[] blk = new byte[take+1]; System.arraycopy(msg,off,blk,0,take); blk[take]=(byte)1;
            java.math.BigInteger n = new java.math.BigInteger(blk);
            // little-endian: bytete interpretohen LE; BigInteger eshte BE -> konverto
            n = leToBe(n, take+1);
            acc = acc.add(n).multiply(r).mod(p);
        }
        java.math.BigInteger tag = acc.add(s).mod(java.math.BigInteger.ONE.shiftLeft(128));
        byte[] tb = tag.toByteArray(); byte[] out = new byte[16];
        // tag BE -> LE
        int src = Math.max(0, tb.length-16);
        for (int i=0;i<16;i++) { int idx = tb.length-1-i; out[i] = idx>=0 ? tb[idx] : 0; }
        return out;
    }
    private static java.math.BigInteger leToBe(java.math.BigInteger n, int bytes) {
        byte[] be = n.toByteArray(); byte[] le = new byte[bytes];
        for (int i=0;i<bytes;i++) { int idx = be.length-1-i; le[i] = idx>=0 ? be[idx] : 0; }
        return new java.math.BigInteger(1, le);
    }
    private static byte[] polyInput(byte[] ad, byte[] ct) {
        int padAd = (16 - (ad.length % 16)) % 16;
        int padCt = (16 - (ct.length % 16)) % 16;
        byte[] o = new byte[ad.length+padAd+ct.length+padCt+16];
        int at=0; System.arraycopy(ad,0,o,at,ad.length); at+=ad.length+padAd;
        System.arraycopy(ct,0,o,at,ct.length); at+=ct.length+padCt;
        long[] lens = {(long)ad.length, (long)ct.length};
        for (long L : lens) for (int i=0;i<8;i++) o[at++]=(byte)(L>>>(8*i));
        return o;
    }
    private static boolean eq(byte[] a, byte[] b) { return java.security.MessageDigest.isEqual(a,b); }

    /** AEAD encrypt -> nonce24||tag16||ct. key 32B, ad (mund null -> boshe). */
    public static byte[] encrypt(byte[] key32, byte[] plaintext, byte[] ad, SecureRandom rnd) throws Exception {
        if (key32.length != 32) throw new IllegalArgumentException("key32");
        byte[] nonce24 = new byte[24]; rnd.nextBytes(nonce24);
        byte[] sub = hchacha(key32, Arrays.copyOfRange(nonce24,0,16));
        byte[] nonce12 = new byte[12]; System.arraycopy(nonce24,16,nonce12,0,8); // 4 zero bajte cant
        byte[] nonce12full = new byte[12]; System.arraycopy(nonce24,16,nonce12full,4,8);
        byte[] block0 = chachaBlock(sub, nonce12full, 0);
        byte[] otk = Arrays.copyOfRange(block0,0,32);
        byte[] ks = chachaStream(sub, nonce12full, 1, plaintext.length);
        byte[] ct = new byte[plaintext.length];
        for (int i=0;i<plaintext.length;i++) ct[i]=(byte)(plaintext[i]^ks[i]);
        byte[] macData = polyInput(ad==null?new byte[0]:ad, ct);
        byte[] tag = poly1305(macData, otk);
        byte[] out = new byte[24+16+ct.length];
        System.arraycopy(nonce24,0,out,0,24); System.arraycopy(tag,0,out,24,16); System.arraycopy(ct,0,out,40,ct.length);
        return out;
    }
    /** AEAD decrypt -> plaintext ose null nese autentikimi deshton. */
    public static byte[] decrypt(byte[] key32, byte[] blob, byte[] ad) throws Exception {
        if (blob.length < 40) return null;
        byte[] nonce24 = Arrays.copyOfRange(blob,0,24);
        byte[] tag = Arrays.copyOfRange(blob,24,40);
        byte[] ct = Arrays.copyOfRange(blob,40,blob.length);
        byte[] sub = hchacha(key32, Arrays.copyOfRange(nonce24,0,16));
        byte[] nonce12full = new byte[12]; System.arraycopy(nonce24,16,nonce12full,4,8);
        byte[] otk = Arrays.copyOfRange(chachaBlock(sub, nonce12full, 0),0,32);
        byte[] macData = polyInput(ad==null?new byte[0]:ad, ct);
        byte[] expect = poly1305(macData, otk);
        if (!eq(expect, tag)) return null;
        byte[] ks = chachaStream(sub, nonce12full, 1, ct.length);
        byte[] pt = new byte[ct.length];
        for (int i=0;i<ct.length;i++) pt[i]=(byte)(ct[i]^ks[i]);
        return pt;
    }
}
