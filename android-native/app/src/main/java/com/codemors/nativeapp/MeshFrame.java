package com.codemors.nativeapp;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** CODE MORS - Hybrid IP Mesh: MeshFrame.
 *  Kuptim: nje kornize (frame) qe transporton ciphertext-in e ratchet-it
 *  ekzistues pa ndryshuar logjiken kripto. Asnje fushë nuk permban IP, MAC,
 *  emër pajisjeje apo identifikues stabil; perveç kohës se dërgimit, çdo
 *  fushë eshte kriptografike ose e rastit. Wire format (nje rresht, UTF-8):
 *    CM1|<tagHex>|<dstPublicId>|<msgId>|<hopCount>|<ttl>|<ciphertextB64>
 *  - tag: shkurt 16 bajte te tag-ut efemer (MeshId) per zbulim pairuar
 *  - dstPublicId: SHA-256(pubkey) i marrësit, jo adrese rrjeti
 *  - msgId: 128 bit rastesi, per dedupim; nuk lidhet me asgjë tjetër
 *  - hopCount/ttl: per store-and-forward mes peers, max 8 hops (yngushton flood-in)
 *  - ciphertextB64: payload-i ekzistues i aplikacionit, ne base64 pad-filete
 *  Pure-Java, pa dependenca Android. */
public final class MeshFrame {
    public static final int MAX_HOPS = 8;
    private MeshFrame() {}

    public static class Frame {
        public String tagHex;
        public String dstPublicId;
        public String msgId;
        public int hopCount;
        public int ttl;
        /** ciphertext-i ekzistues i ratchet-it, si tekst (opsional: ne base64). */
        public String payload;
    }

    /** Nderto nje kornize te re per nje destinacion dhe payload ekzistues. */
    public static Frame build(String dstPublicId, String payload, byte[] pairingSecret, long unixSec, int ttl) {
        Frame f = new Frame();
        f.dstPublicId = dstPublicId == null ? "" : dstPublicId;
        f.msgId = MeshId.hex(MeshId.newPairingSecret()).substring(0, 32); // 128-bit id mesazhi
        f.hopCount = 0;
        f.ttl = (ttl <= 0 || ttl > MAX_HOPS) ? MAX_HOPS : ttl;
        f.payload = payload == null ? "" : payload;
        byte[] tg = pairingSecret != null ? MeshId.tag(pairingSecret, MeshId.bucketOf(unixSec)) : null;
        f.tagHex = tg != null ? MeshId.hex(tg).substring(0, 32) : "";
        return f;
    }

    /** Rrit hopCount për përçimin; kthen false kur ttl mbaron (mos percill). */
    public static boolean forward(Frame f) {
        if (f == null) return false;
        f.hopCount++;
        return f.hopCount <= f.ttl;
    }

    public static String encode(Frame f) {
        if (f == null) return "";
        String b64 = java.util.Base64.getEncoder().encodeToString(f.payload.getBytes(StandardCharsets.UTF_8));
        return "CM1|" + s(f.tagHex) + "|" + s(f.dstPublicId) + "|" + s(f.msgId)
                + "|" + f.hopCount + "|" + f.ttl + "|" + b64;
    }

    /** Lexo nje kornize nga wire-i. Kthen null nese formati eshte i pavlefshëm. */
    public static Frame decode(String wire) {
        if (wire == null) return null;
        String[] p = wire.trim().split("\\|", -1);
        if (p.length != 7 || !"CM1".equals(p[0])) return null;
        try {
            Frame f = new Frame();
            f.tagHex = p[1]; f.dstPublicId = p[2]; f.msgId = p[3];
            f.hopCount = Integer.parseInt(p[4]);
            f.ttl = Integer.parseInt(p[5]);
            f.payload = new String(java.util.Base64.getDecoder().decode(p[6]), StandardCharsets.UTF_8);
            return f;
        } catch (Exception e) { return null; }
    }

    private static String s(String v) { return v == null ? "" : v; }

    /** Dedupim: mbaj msgId-te e pare, me kufi 1024, FIFO. Vetem ne memorie. */
    public static final class SeenCache {
        private final Map<String, Long> seen = new HashMap<>();
        private final int max;
        public SeenCache() { this(1024); }
        public SeenCache(int max) { this.max = max; }
        /** true nese mesazhi shihet per here te pare. */
        public synchronized boolean firstTime(String msgId) {
            if (msgId == null || msgId.isEmpty()) return false;
            if (seen.containsKey(msgId)) return false;
            seen.put(msgId, System.currentTimeMillis());
            while (seen.size() > max) {
                Iterator<String> it = seen.keySet().iterator();
                if (it.hasNext()) { it.next(); it.remove(); }
                else break;
            }
                return true;
        }
        public synchronized void clear() { seen.clear(); }
        public synchronized int size() { return seen.size(); }
    }
}
