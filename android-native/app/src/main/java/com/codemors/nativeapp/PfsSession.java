package com.codemors.nativeapp;

import java.security.KeyPair;
import java.security.PublicKey;
import java.util.Arrays;

/** SHTESE (1): SESION PFS EPHEMERAL (Ibex-style) me PQ opsional ne cdo hap DH.
 *  Modeli: si Threema Ibex / Signal DH-ratchet - sekrete ephemeral ECDH +
 *  rootStep(rk, dhOut, ssPQ?) -> rk'/ck' te reja; chain keys separate per drejtim.
 *  - initInitiator / initResponder jane simetrike: te dy palet nxjerrin te njejtin ck.
 *  - rotate(): thirret kur merret DH pub i ri nga pala tjeter -> rk dhe ckRecv te reja.
 *  - ssPQ (32B) eshte opsionale: kur ekziston (nga MlKem768 encap/decap), every DH step
 *    rekey-ohet edhe me PQ; pa te, mbetet klasik ECDH. Asnjë ndryshim i bërthamës ekzistuese:
 *  ky modul eshte opt-in dhe testohet veçmas (artifacts/AdvancedTest.java).
 *  NOTE: nuk eshte bit-kompatibel me Threema Ibex/Signal - strukture e ngjashme, implementim i pavarur.
 */
public final class PfsSession {
    private PfsSession() {}

    public static final class Session {
        public byte[] rk;          // root key aktual
        public byte[] ckSend;      // chain key per dergim
        public byte[] ckRecv;      // chain key per marrje
        public KeyPair dhSelf;     // ephemeral imi aktual
        public PublicKey dhPeer;   // ephemeral i palës
        public int ns, nr;
        private Session() {}
    }

    /** Alice (initiator): gjeneron ephemeral-in e saj, ben DH me dhPub te Bob-it, nxjerr ckSend. */
    public static Session initInitiator(byte[] root32, PublicKey peerDhPub, byte[] ssPQ) throws Exception {
        if (root32 == null || root32.length != 32) throw new IllegalArgumentException("root32");
        Session s = new Session();
        s.dhSelf = DhRatchet.newEphemeral();
        s.dhPeer = peerDhPub;
        byte[] dh = DhRatchet.ecdh(s.dhSelf.getPrivate(), peerDhPub);
        byte[][] out = DhRatchet.rootStep(root32, dh, ssPQ);
        s.rk = out[0]; s.ckSend = out[1]; s.ckRecv = null; // ckRecv vjen pas pergjigjes se Bob
        Crypto.zeroize(dh);
        return s;
    }

    /** Bob (responder): ben DH me ephemeral-in e Alice, nxjerr te njejtin ckRecv; pastaj gjeneron te tijin per pergjigje. */
    public static Session initResponder(byte[] root32, KeyPair ownDh, PublicKey peerDhPub, byte[] ssPQ) throws Exception {
        if (root32 == null || root32.length != 32) throw new IllegalArgumentException("root32");
        Session s = new Session();
        s.dhSelf = ownDh;
        s.dhPeer = peerDhPub;
        byte[] dh = DhRatchet.ecdh(ownDh.getPrivate(), peerDhPub);
        byte[][] out = DhRatchet.rootStep(root32, dh, ssPQ);
        s.rk = out[0]; s.ckRecv = out[1]; s.ckSend = null;
        Crypto.zeroize(dh);
        return s;
    }

    /** Rotacion DH: kur merret DH pub i ri, gjenero ephemeral te ri + rootStep -> rk/ck te reja per drejtimin e marrjes. */
    public static void rotateOnNewPeerKey(Session s, PublicKey newPeerDhPub, byte[] ssPQ) throws Exception {
        s.dhSelf = DhRatchet.newEphemeral();
        s.dhPeer = newPeerDhPub;
        byte[] dh = DhRatchet.ecdh(s.dhSelf.getPrivate(), newPeerDhPub);
        byte[][] out = DhRatchet.rootStep(s.rk, dh, ssPQ);
        s.rk = out[0]; s.ckRecv = out[1];
        Crypto.zeroize(dh);
        s.nr = 0;
    }

    /** Hapi i zinxhirit te dergimit: kthen [msgKey, newCkSend] dhe e ruan newCk. */
    public static byte[] nextSendKey(Session s) throws Exception {
        if (s.ckSend == null) throw new IllegalStateException("no send chain yet");
        byte[][] step = DhRatchet.chainStep(s.ckSend);
        s.ckSend = step[1]; s.ns++;
        return step[0];
    }
    /** Hapi i zinxhirit te marrjes: kthen [msgKey, newCkRecv] dhe e ruan newCk. */
    public static byte[] nextRecvKey(Session s) throws Exception {
        if (s.ckRecv == null) throw new IllegalStateException("no recv chain yet");
        byte[][] step = DhRatchet.chainStep(s.ckRecv);
        s.ckRecv = step[1]; s.nr++;
        return step[0];
    }

    /** Fshi materialin e sesionit nga RAM (best-effort ne Java). */
    public static void wipe(Session s) {
        if (s == null) return;
        Crypto.zeroize(s.rk); Crypto.zeroize(s.ckSend); Crypto.zeroize(s.ckRecv);
        s.rk = null; s.ckSend = null; s.ckRecv = null; s.dhSelf = null; s.dhPeer = null;
    }
}
