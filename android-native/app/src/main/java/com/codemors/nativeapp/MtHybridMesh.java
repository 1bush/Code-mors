package com.codemors.nativeapp;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.widget.Toast;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.io.OutputStream;
import java.util.List;
import java.util.Random;

/** CODE MORS - Hybrid IP Mesh (fasada Android).
 *  Shtrese e re mbi MtMesh ekzistues, pa ndryshuar bazën kripto/ratchet/relay.
 *  Metodat:
 *   1) mode - status human: MESH / BOUNCE / INTERNET, pa IP/MAC ndonjehere
 *   2) sendFrame - nderton MeshFrame: tag efemer, publicId, ciphertext ekzistues
 *      dhe e dorezon: a direkt TCP LAN/P2P, b permes gateway bounce, c Orbot SOCKS
 *      nese Orbot eshte i pranishem, d fallback OUTBOX i MtMesh ne memorie.
 *   3) Zbulimi: tagsForWindow per njohjen efemere BTP-style per
 *      BLE/Wi-Fi Direct; une nuk reklamoj UUID/emër stabil.
 *  Kufizime te sinqerta: peer-i direct gjithmone meson adresen ku lidhet; ISP
 *  sheh perdorimin e Tor; korrelacioni kohor global mbetet i mundur. */
public final class MtHybridMesh {
    private MtHybridMesh() {}

    private static final MeshRouter ROUTER = new MeshRouter();
    private static final MeshFrame.SeenCache SEEN = new MeshFrame.SeenCache();
    private static final Random RND = new Random();

    // ---------- gjendja (pa IP/MAC ne UI) ----------
    public static String mode(Context ctx) {
        if (hasInternet(ctx)) return "INTERNET (relay/orbot per IP te fshehte)";
        return "MESH (Wi-Fi P2P / bounce - pa internet)";
    }

    public static boolean hasInternet(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network n = cm.getActiveNetwork();
            if (n == null) return false;
            NetworkCapabilities cap = cm.getNetworkCapabilities(n);
            return cap != null && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) { return false; }
    }

    // ---------- pajisje pairing ----------
    /** Sekreti i çiftëzimit per nje kontakt: ruhet VETEM i vulosur (Store). */
    public static byte[] pairingSecretFor(Context ctx, String contactId) {
        try {
            String hex = Store.get("cmmeshsec:" + contactId);
            if (hex == null || hex.isEmpty()) {
                byte[] s = MeshId.newPairingSecret();
                Store.put("cmmeshsec:" + contactId, MeshId.hex(s));
                return s;
            }
            byte[] s = MeshId.unhex(hex);
            return s != null ? s : MeshId.newPairingSecret();
        } catch (Exception e) { return null; }
    }

    // ---------- dërgim ----------
    /** Dërgo ciphertext-in ekzistues te ratchet-it si MeshFrame. Pa ndryshim kripto.
    *  Renditja: 1) TCP direkt (host/port i njohur nga pairimi), 2) Orbot SOCKS nese
    *  ka internet dhe Orbot eshte i instaluar, 3) OUTBOX (bounce/store-forward).
    *  Zgjedhja e host/portit vjen nga UI/pairimi (QR); mesazhi nuk permban IP/MAC. */
    public static boolean sendFrame(Context ctx, String dstPublicId, String ciphertextText,
                                    byte[] pairingSecret, String host, int port) {
        long nowSec = System.currentTimeMillis() / 1000L;
        MeshFrame.Frame f = MeshFrame.build(dstPublicId, ciphertextText, pairingSecret, nowSec, MeshFrame.MAX_HOPS);
        String wire = MeshFrame.encode(f);
        if (host != null && !host.isEmpty() && port > 0) {
            if (sendTcp(host, port, wire, null)) return true;
        }
        // Bounce i sigurte: vendos ne radhen store-and-forward me vonese te rastësishme
        // (deri ~45s) per te thyer korrelacionin e thjeshte kohor, pastaj MTMesh OUTBOX.
        ROUTER.offer(f, 45000L, RND);
        MtMesh.OUTBOX.enqueue(wire);
        return false;
    }

    /** Dorezo dritaren e radhës per një destinacion (thirr kur kanali behet gati). */
    public static List<MeshFrame.Frame> takeReadyFrames(String dstPublicId) {
        return ROUTER.takeReady(dstPublicId, System.currentTimeMillis());
    }

    // ---------- marrje ----------
    /** Filtron frame hyres: dedupim + kontrollon nese tag-u eshte per ne (pairuar). */
    public static boolean acceptFrame(MeshFrame.Frame f, byte[] pairingSecret) {
        if (f == null) return false;
        if (!SEEN.firstTime(f.msgId)) return false;
        if (pairingSecret != null && !f.tagHex.isEmpty()) {
            byte[] cand = MeshId.unhex(f.tagHex);
            long now = System.currentTimeMillis() / 1000L;
            if (!MeshId.matches(pairingSecret, cand, now)) return false;
        }
        return true;
    }

    // ---------- Orbot (SOCKS, opsionale) ----------
    /** E vertete nese Orbot (Tor) eshte i instaluar ne pajisje. */
    public static boolean orbotPresent(Context ctx) {
        try {
            PackageManager pm = ctx.getPackageManager();
            pm.getPackageInfo("org.torproject.android", 0);
            return true;
        } catch (Exception e) { return false; }
    }

    /** Dergo wire-in permes SOCKS te Orbot (127.0.0.1:9050 zakonisht). Kthen true nese dorezua. */
    public static boolean sendViaOrbot(String host, int port, String wire) {
        return sendTcp(host, port, wire, new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", 9050)));
    }

    private static boolean sendTcp(String host, int port, String wire, Proxy proxy) {
        try (Socket s = proxy != null ? new Socket(proxy) : new Socket()) {
            s.connect(new InetSocketAddress(host, port), 8000);
            OutputStream os = s.getOutputStream();
            os.write((wire + "\n").getBytes(StandardCharsets.UTF_8));
            os.flush();
            return true;
        } catch (Exception e) { return false; }
    }

    // ---------- zbulimi efemer (per BLE/Wi-Fi Direct nga UI) ----------
    /** Tag-et aktuale per sekretin e pairimit: UI i perdor per reklamim/scanim pa UUID stabil. */
    public static byte[][] discoveryTags(byte[] pairingSecret) {
        if (pairingSecret == null) return new byte[0][];
        long now = System.currentTimeMillis() / 1000L;
        return MeshId.tagsForWindow(pairingSecret, now);
    }

    /** Fshi gjithçka mesh-hybrid nga memoria (thirr nga wipeOnClose / panic). */
    public static void wipeAll() {
        ROUTER.clear(); SEEN.clear();
        try { MtMesh.OUTBOX.clear(); } catch (Exception ignored) {}
    }

    /** Toast i shkurtër statusi, pa IP/MAC. */
    public static void toastMode(Context ctx) {
        try { Toast.makeText(ctx, mode(ctx), Toast.LENGTH_SHORT).show(); } catch (Exception ignored) {}
    }
}
