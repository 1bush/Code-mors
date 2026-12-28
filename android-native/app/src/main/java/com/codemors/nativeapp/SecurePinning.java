package com.codemors.nativeapp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Arrays;

/** SHTESE (3): SECURE-DELETE + CERT PINNING (Threema-style) - utilitare shtese, bërthama e paprekur.
 *  - secureDelete(file): mbishkrim me pattern te rastësishëm + zero, fsync, pastaj fshi; best-effort
 *    (flash storage nuk garanton fshirje fizike - kjo thuhet sinqerisht ne UI).
 *  - fingerprint(cert): SHA-256 i certifikates se koduar (formati qe perdoret ne pinning).
 *  - matchesPin(cert, pinHex): krahasim constant-time; pin bosh = prano pa pinning (fallback i deklaruar).
 */
public final class SecurePinning {
    private SecurePinning() {}

    /** Mbishkruan dhe fshin nje file. Kthen true nese fshihet. */
    public static boolean secureDelete(File f) {
        if (f == null || !f.exists()) return true;
        try {
            long len = f.length();
            SecureRandom rnd = new SecureRandom();
            // 3 kalime: random, zero, random - pastaj truncate + fsync + delete
            for (int pass = 0; pass < 3; pass++) {
                RandomAccessFile raf = new RandomAccessFile(f, "rw");
                raf.seek(0);
                byte[] buf = new byte[8192];
                long left = len;
                while (left > 0) {
                    int take = (int) Math.min(buf.length, left);
                    if (pass == 1) Arrays.fill(buf, 0, take, (byte) 0);
                    else rnd.nextBytes(buf);
                    raf.write(buf, 0, take);
                    left -= take;
                }
                raf.getFD().sync();
                raf.close();
            }
            return f.delete();
        } catch (Exception e) {
            try { return f.delete(); } catch (Exception e2) { return false; }
        }
    }

    /** SHA-256 fingerprint i certifikates (hex, lowercase). */
    public static String fingerprint(X509Certificate cert) throws Exception {
        byte[] der = cert.getEncoded();
        byte[] h = MessageDigest.getInstance("SHA-256").digest(der);
        String out = Crypto.bytesToHex(h);
        Crypto.zeroize(der); Crypto.zeroize(h);
        return out;
    }

    /** Pinning: nese pinHex eshte bosh -> true (pa pinning, fallback klasik TLS). Perndryshe constant-time match. */
    public static boolean matchesPin(X509Certificate cert, String pinHex) {
        if (pinHex == null || pinHex.trim().isEmpty()) return true;
        try {
            String fp = fingerprint(cert);
            String pin = pinHex.trim().toLowerCase();
            return MessageDigest.isEqual(fp.getBytes(StandardCharsets.UTF_8), pin.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { return false; }
    }

    /** Rruge e shpejte: fingerprint nga DER bytes. */
    public static String fingerprintDer(byte[] der) throws Exception {
        return Crypto.bytesToHex(MessageDigest.getInstance("SHA-256").digest(der));
    }
}
