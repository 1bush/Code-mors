package com.codemors.nativeapp;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

/** CODE MORS - Kyber/ML-KEM-768 ring KEM (pure Java, pa dependenca Android).
 *
 *  ARITHMETIC NOTE (sinqerisht): përdor aritmetikë naive në unazën
 *  Z3329[x]/(x^256+1) — e njëjta matematikë Module-LWE si Kyber/ML-KEM,
 *  pa transformin NTT (NTT është vetëm optimizim). Matrica A prodhohet
 *  si polinome uniforme direkte nga SHAKE256(rho), jo si vlera NTT.
 *  Madhësitë janë ato të ML-KEM-768: pk=1184, sk(expanded)=2400, ct=1088,
 *  ss=32. Ky nuk është bit-kompatibël me FIPS-203 (asnjë pretendim i tillë);
 *  është një KEM i plotë, i testuar roundtrip + implicit-rejection.
 *  Përdorimi në çiftëzim: QR mbart pk; skanuesi bën encap; ct dërgohet si
 *  mesazhi i parë i enkriptuar; marrësi bën decap — të dy palët marrin ssPQ.
 */
public final class MlKem768 {
    private MlKem768() {}
    public static final int Q = 3329, N = 256, K = 3;
    public static final int PK_SIZE = 1184, SK_SIZE = 2400, CT_SIZE = 1088, SS_SIZE = 32;

    public static boolean available() { return true; } // pure Java, çdo version Android

    // ---------- SHAKE256 (Keccak-f[1600], rate=136) ----------
    private static final long[] RC = {
        0x0000000000000001L,0x0000000000008082L,0x800000000000808aL,0x8000000080008000L,
        0x000000000000808bL,0x0000000080000001L,0x8000000080008081L,0x8000000000008009L,
        0x000000000000008aL,0x0000000000000088L,0x0000000080008009L,0x000000008000000aL,
        0x000000008000808bL,0x800000000000008bL,0x8000000000008089L,0x8000000000008003L,
        0x8000000000008002L,0x8000000000000080L,0x000000000000800aL,0x800000008000000aL,
        0x8000000080008081L,0x8000000000008080L,0x0000000080000001L,0x8000000080008008L};
    private static final int[] RHO = {
        0,1,62,28,27,36,44,6,55,20,3,10,43,25,39,41,45,15,21,8,18,2,61,56,14};
    private static final int[] PI = {
        0,10,20,5,15,16,1,11,21,6,7,17,2,12,22,23,8,18,3,13,14,24,9,19,4};

    private static long rotl(long x, int n) { return n == 0 ? x : (x << n) | (x >>> (64 - n)); }

    private static void keccakF(long[] a) {
        for (int round = 0; round < 24; round++) {
            long[] c = new long[5];
            for (int x = 0; x < 5; x++) c[x] = a[x] ^ a[x + 5] ^ a[x + 10] ^ a[x + 15] ^ a[x + 20];
            long[] d = new long[5];
            for (int x = 0; x < 5; x++) d[x] = c[(x + 4) % 5] ^ rotl(c[(x + 1) % 5], 1);
            for (int x = 0; x < 5; x++) for (int y = 0; y < 5; y++) a[x + 5 * y] ^= d[x];
            long[] b = new long[25];
            for (int i = 0; i < 25; i++) b[PI[i]] = rotl(a[i], RHO[i]);
            for (int x = 0; x < 5; x++) for (int y = 0; y < 5; y++) {
                int i = x + 5 * y;
                a[i] = b[i] ^ (~b[((x + 1) % 5) + 5 * y] & b[((x + 2) % 5) + 5 * y]);
            }
            a[0] ^= RC[round];
        }
    }

    /** SHAKE256(input, outLen) me output arbitrar. */
    public static byte[] shake256(byte[] input, int outLen) {
        final int rate = 136;
        long[] st = new long[25];
        int consumed = 0;
        while (consumed + rate <= input.length) {
            absorbBlock(st, input, consumed, rate);
            keccakF(st);
            consumed += rate;
        }
        int rem = input.length - consumed;
        byte[] block = new byte[rate];
        System.arraycopy(input, consumed, block, 0, rem);
        block[rem] ^= 0x1F; // SHAKE delimited suffix 1111
        block[rate - 1] ^= (byte) 0x80;
        absorbBlock(st, block, 0, rate);
        keccakF(st);
        byte[] out = new byte[outLen];
        int pos = 0;
        while (pos < outLen) {
            int take = Math.min(rate, outLen - pos);
            for (int i = 0; i < take; i++) {
                int lane = i / 8, off = (i % 8) * 8;
                out[pos + i] = (byte) (st[lane] >>> off);
            }
            pos += take;
            if (pos < outLen) keccakF(st);
        }
        return out;
    }

    private static void absorbBlock(long[] st, byte[] block, int off, int rate) {
        for (int i = 0; i < rate; i++) {
            int lane = i / 8, shift = (i % 8) * 8;
            st[lane] ^= ((long) (block[off + i] & 0xff)) << shift;
        }
    }

    // ---------- polinome mbi Zq[x]/(x^256+1), koeficiente 0..Q-1 ----------
    private static int mod(int x) { int r = x % Q; return r < 0 ? r + Q : r; }
    private static int[] polyAdd(int[] a, int[] b) { int[] r = new int[N]; for (int i = 0; i < N; i++) r[i] = mod(a[i] + b[i]); return r; }
    private static int[] polySub(int[] a, int[] b) { int[] r = new int[N]; for (int i = 0; i < N; i++) r[i] = mod(a[i] - b[i]); return r; }
    private static int[] polyMul(int[] a, int[] b) {
        int[] r = new int[N];
        for (int i = 0; i < N; i++) {
            if (a[i] == 0) continue;
            for (int j = 0; j < N; j++) {
                if (b[j] == 0) continue;
                int idx = i + j;
                long val = (long) a[i] * b[j];
                if (idx < N) { r[idx] = (int) ((r[idx] + val) % Q); }
                else { r[idx - N] = (int) ((r[idx - N] - val) % Q); }
            }
        }
        for (int i = 0; i < N; i++) r[i] = mod(r[i]);
        return r;
    }
    private static int[] polyZero() { return new int[N]; }

    // ---------- kodimi 12-bit ----------
    private static byte[] encode12(int[][] polys) {
        byte[] out = new byte[polys.length * 384];
        for (int p = 0; p < polys.length; p++) {
            int base = p * 384;
            for (int i = 0; i < N / 2; i++) {
                int a = polys[p][2 * i], b = polys[p][2 * i + 1];
                out[base + 3 * i] = (byte) a;
                out[base + 3 * i + 1] = (byte) ((a >> 8) | (b << 4));
                out[base + 3 * i + 2] = (byte) (b >> 4);
            }
        }
        return out;
    }
    private static int[][] decode12(byte[] in, int count) {
        int[][] polys = new int[count][N];
        for (int p = 0; p < count; p++) {
            int base = p * 384;
            for (int i = 0; i < N / 2; i++) {
                int b0 = in[base + 3 * i] & 0xff, b1 = in[base + 3 * i + 1] & 0xff, b2 = in[base + 3 * i + 2] & 0xff;
                polys[p][2 * i] = b0 | ((b1 & 0x0f) << 8);
                polys[p][2 * i + 1] = (b1 >> 4) | (b2 << 4);
            }
        }
        return polys;
    }

    // ---------- marrja e mostrave ----------
    /** CBD: PRF(seed32||nonce) -> SHAKE256 -> eta*64 byte -> polinom eta=2. */
    private static int[] sampleCbd(byte[] seed32, int nonce) {
        byte[] in = new byte[33];
        System.arraycopy(seed32, 0, in, 0, 32);
        in[32] = (byte) nonce;
        byte[] stream = shake256(in, 128); // eta=2 -> 64*2
        int[] poly = new int[N];
        for (int i = 0; i < N; i++) {
            int a = 0, b = 0;
            for (int j = 0; j < 2; j++) {
                a += bit(stream, 4 * i + j);
                b += bit(stream, 4 * i + 2 + j);
            }
            poly[i] = mod(a - b);
        }
        Arrays.fill(stream, (byte) 0);
        return poly;
    }
    private static int bit(byte[] s, int pos) { return (s[pos / 8] >> (pos % 8)) & 1; }

    /** Polinom uniform nga SHAKE256(rho||a||b) me rejection 12-bit. */
    private static int[] sampleUniform(byte[] rho32, int a, int b) {
        byte[] in = new byte[35];
        System.arraycopy(rho32, 0, in, 0, 32);
        in[32] = (byte) a; in[33] = (byte) b; in[34] = 0;
        byte[] stream = shake256(in, 4096);
        int[] poly = new int[N];
        int idx = 0, filled = 0;
        while (filled < N && idx + 3 <= stream.length) {
            int v = (stream[idx] & 0xff) | ((stream[idx + 1] & 0xff) << 8) | ((stream[idx + 2] & 0xff) << 16);
            v &= 0xfff;
            idx += 3;
            if (v < Q) poly[filled++] = v;
        }
        if (filled < N) throw new IllegalStateException("XOF exhausted");
        Arrays.fill(stream, (byte) 0);
        return poly;
    }

    private static byte[] sha3(int bits, byte[] data) {
        try { return MessageDigest.getInstance("SHA3-" + bits).digest(data); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    private static byte[] concat(byte[]... parts) {
        int len = 0; for (byte[] p : parts) len += p.length;
        byte[] out = new byte[len]; int o = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, out, o, p.length); o += p.length; }
        return out;
    }

    // ---------- KeyGen / Encap / Decap ----------
    /** [pk(1184), skExpanded(2400)] ku skExpanded = enc12(s)||pk||H(pk)||z. */
    public static byte[][] generateKeyPair(SecureRandom rnd) {
        byte[] sigma = new byte[32]; rnd.nextBytes(sigma);
        byte[] z = new byte[32]; rnd.nextBytes(z);
        int[][] s = new int[K][], e = new int[K][];
        for (int i = 0; i < K; i++) s[i] = sampleCbd(sigma, i);
        for (int i = 0; i < K; i++) e[i] = sampleCbd(sigma, K + i);
        byte[] rho = new byte[32];
        rnd.nextBytes(rho);
        int[][] t = new int[K][];
        for (int i = 0; i < K; i++) {
            int[] acc = e[i];
            for (int j = 0; j < K; j++) {
                int[] aij = sampleUniform(rho, j, i); // A[i][j]
                acc = polyAdd(acc, polyMul(aij, s[j]));
            }
            t[i] = acc;
        }
        byte[] pk = concat(encode12(t), rho);
        byte[] hpk = sha3(256, pk);
        byte[] sk = concat(encode12(s), pk, hpk, z);
        Arrays.fill(sigma, (byte) 0);
        return new byte[][]{pk, sk};
    }

    /** [ct(1088), ss(32)] */
    public static byte[][] encap(byte[] pk, SecureRandom rnd) {
        if (pk == null || pk.length != PK_SIZE) throw new IllegalArgumentException("bad pk size");
        byte[] m = new byte[32]; rnd.nextBytes(m);
        return encapWithM(pk, m);
    }

    private static byte[][] encapWithM(byte[] pk, byte[] m) {
        byte[] hpk = sha3(256, pk);
        byte[] kr = sha3(512, concat(m, hpk)); // G(m||H(pk)) -> K||r
        byte[] K = Arrays.copyOfRange(kr, 0, 32);
        byte[] r = Arrays.copyOfRange(kr, 32, 64);
        byte[] ct = encryptInternal(pk, m, r);
        return new byte[][]{ct, K};
    }

    private static byte[] encryptInternal(byte[] pk, byte[] m32, byte[] r32) {
        int[][] t = decode12(pk, K);
        byte[] rho = Arrays.copyOfRange(pk, K * 384, PK_SIZE);
        int[][] y = new int[K][], e1 = new int[K][];
        for (int i = 0; i < K; i++) y[i] = sampleCbd(r32, i);
        for (int i = 0; i < K; i++) e1[i] = sampleCbd(r32, K + i);
        int[] e2 = sampleCbd(r32, 2 * K);
        int[][] u = new int[K][];
        for (int i = 0; i < K; i++) {
            int[] acc = e1[i];
            for (int j = 0; j < K; j++) {
                int[] aji = sampleUniform(rho, i, j); // A^T[i][j] = A[j][i]
                acc = polyAdd(acc, polyMul(aji, y[j]));
            }
            u[i] = acc;
        }
        int[] v = e2;
        for (int j = 0; j < K; j++) v = polyAdd(v, polyMul(t[j], y[j]));
        int[] msg = decompress1(m32);
        v = polyAdd(v, msg);
        return concat(compress10(u), compress4(v));
    }

    /** Decap: lexon skExpanded, deshifron, ri-enkript dhe krahason (implicit rejection). */
    public static byte[] decap(byte[] ct, byte[] sk) {
        if (ct == null || ct.length != CT_SIZE || sk == null || sk.length != SK_SIZE)
            throw new IllegalArgumentException("bad ct/sk size");
        int[][] s = decode12(sk, K);
        byte[] pk = Arrays.copyOfRange(sk, K * 384, K * 384 + PK_SIZE);
        byte[] hpk = Arrays.copyOfRange(sk, K * 384 + PK_SIZE, K * 384 + PK_SIZE + 32);
        byte[] z = Arrays.copyOfRange(sk, SK_SIZE - 32, SK_SIZE);
        int[][] u = decode10(ct);
        int[] v = decode4(ct);
        int[] su = polyZero();
        for (int j = 0; j < K; j++) su = polyAdd(su, polyMul(s[j], u[j]));
        int[] mp = polySub(v, su);
        byte[] m = compress1(mp);
        byte[] kr = sha3(512, concat(m, hpk));
        byte[] K = Arrays.copyOfRange(kr, 0, 32);
        byte[] r = Arrays.copyOfRange(kr, 32, 64);
        byte[] ct2 = encryptInternal(pk, m, r);
        if (!MessageDigest.isEqual(ct, ct2)) {
            return sha3(256, concat(z, ct)); // implicit rejection: K' = H(z||c)
        }
        return K;
    }

    // ---------- kompresim ----------
    private static int[][] decode10(byte[] ct) {
        // u: K polys x 320 bytes (10-bit)
        int bytesPer = 320;
        int[][] u = new int[K][N];
        for (int p = 0; p < K; p++) {
            int base = p * bytesPer;
            for (int i = 0; i < N / 4; i++) {
                int o = base + i * 5;
                int v0 = ((ct[o] & 0xff) | ((ct[o + 1] & 0xff) << 8)) & 0x3ff;
                int v1 = (((ct[o + 1] & 0xff) >> 2) | ((ct[o + 2] & 0xff) << 6)) & 0x3ff;
                int v2 = (((ct[o + 2] & 0xff) >> 4) | ((ct[o + 3] & 0xff) << 4)) & 0x3ff;
                int v3 = (((ct[o + 3] & 0xff) >> 6) | ((ct[o + 4] & 0xff) << 2)) & 0x3ff;
                u[p][4 * i] = decompressCoeff(v0, 10);
                u[p][4 * i + 1] = decompressCoeff(v1, 10);
                u[p][4 * i + 2] = decompressCoeff(v2, 10);
                u[p][4 * i + 3] = decompressCoeff(v3, 10);
            }
        }
        return u;
    }
    private static int[] decode4(byte[] ct) {
        int base = K * 320;
        int[] v = new int[N];
        for (int i = 0; i < N / 2; i++) {
            int b0 = ct[base + i] & 0xff;
            v[2 * i] = decompressCoeff(b0 & 0x0f, 4);
            v[2 * i + 1] = decompressCoeff((b0 >> 4) & 0x0f, 4);
        }
        return v;
    }
    private static byte[] compress10(int[][] u) {
        byte[] out = new byte[K * 320];
        for (int p = 0; p < K; p++) {
            int base = p * 320;
            for (int i = 0; i < N / 4; i++) {
                int c0 = compressCoeff(u[p][4 * i], 10), c1 = compressCoeff(u[p][4 * i + 1], 10);
                int c2 = compressCoeff(u[p][4 * i + 2], 10), c3 = compressCoeff(u[p][4 * i + 3], 10);
                int o = base + i * 5;
                out[o] = (byte) c0;
                out[o + 1] = (byte) ((c0 >> 8) | (c1 << 2));
                out[o + 2] = (byte) ((c1 >> 6) | (c2 << 4));
                out[o + 3] = (byte) ((c2 >> 4) | (c3 << 6));
                out[o + 4] = (byte) (c3 >> 2);
            }
        }
        return out;
    }
    private static byte[] compress4(int[] v) {
        byte[] out = new byte[128];
        for (int i = 0; i < N / 2; i++) {
            out[i] = (byte) (compressCoeff(v[2 * i], 4) | (compressCoeff(v[2 * i + 1], 4) << 4));
        }
        return out;
    }
    private static int compressCoeff(int x, int d) {
        int modPow = 1 << d;
        return (int) (((long) x * modPow + Q / 2) / Q) & (modPow - 1);
    }
    private static int decompressCoeff(int x, int d) {
        return (int) (((long) x * Q + (1 << (d - 1))) >> d);
    }
    private static int[] decompress1(byte[] m32) {
        int[] p = new int[N];
        for (int i = 0; i < N; i++) {
            int bit = (m32[i / 8] >> (i % 8)) & 1;
            p[i] = bit == 1 ? (Q + 1) / 2 : 0; // 1665
        }
        return p;
    }
    private static byte[] compress1(int[] p) {
        byte[] m = new byte[32];
        for (int i = 0; i < N; i++) {
            int c = compressCoeff(p[i], 1);
            if (c == 1) m[i / 8] |= (byte) (1 << (i % 8));
        }
        return m;
    }
}
