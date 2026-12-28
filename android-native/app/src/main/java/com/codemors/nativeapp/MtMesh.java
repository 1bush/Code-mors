package com.codemors.nativeapp;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.net.wifi.p2p.WifiP2pDevice;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Build;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Mesh Android: kur nuk ka internet:
 *  1) Wi-Fi P2P direkt peer-to-peer pa router/internet, rreth 100m)
 *  2) Bounce: nje pajisje ne mesh perdor internetin e saj si relay per tjetrin)
 *     store-and-forward permes komshijve, pa ndryshuar enkriptimin E2E
 *  Te gjitha payload-et jane ciphertext te ratchet-it; mesh-i nuk deshifron asgje.
 *  Kufizim: Wi-Fi P2P / hotspot kerkon leje NEARBY_WIFI_DEVICES / ACCESS_WIFI_STATE
 *  dhe pajisjet duhet te jene ne te njejten zone; nuk kalon mure/distance te madhe. */
public final class MtMesh {
    private MtMesh() {}

    // ---------- gjendja e rrjetit ----------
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

    public static String status(Context ctx) {
        if (hasInternet(ctx)) return "INTERNET OK (relay normal)";
        return "PA INTERNET -> MESH (Wi-Fi P2P / bounce)";
    }

    // ---------- Wi-Fi P2P ----------
    public static List<String> discoverPeers(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            WifiP2pManager mgr = (WifiP2pManager) ctx.getSystemService(Context.WIFI_P2P_SERVICE);
            if (mgr == null) { out.add("Wi-Fi P2P nuk mbeshtetet ne kete pajisje"); return out; }
            // Shenim: discoverPeers eshte asynkron; thirrja reale behet nga UI me Channel+Receiver.
            // Ketu kontrollojme vetem disponueshmerine e radios per te mos bllokuar thirrjesin.
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null && !wm.isWifiEnabled()) out.add("Wi-Fi eshte i fikur - ndez Wi-Fi per mesh");
            else out.add("Wi-Fi P2P gati (discover nga UI)");
        } catch (Exception e) {
            out.add("Wi-Fi P2P error: " + e.getMessage());
        }
        return out;
    }

    // ---------- Bounce / store-and-forward TCP direkt, LAN ose P2P ----------
    /** Dergo nje payload te koduar (ciphertext) te nje peer-i. Kthejn true nese u dorezua. */
    public static boolean sendToPeer(String host, int port, String payload) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(InetAddress.getByName(host), port), 4000);
            OutputStream os = s.getOutputStream();
            os.write((payload + "\n").getBytes(StandardCharsets.UTF_8));
            os.flush();
            return true;
        } catch (Exception e) { return false; }
    }

    /** Degjo per payload-e hyrese ne KH (thirr nga thread ne sfond). */
    public static void listen(int port, java.util.function.Consumer<String> onMsg) {
        try (ServerSocket ss = new ServerSocket(port)) {
            while (!ss.isClosed()) {
                try (Socket s = ss.accept();
                     BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        line = line.trim();
                        if (line.length() > 65536) continue; // guard: payload-e te medha refuzohen
                        if (onMsg != null) onMsg.accept(line);
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    /** Bounce: nese kem internet, dergo payload-in ne relay; nese jo, ruaj ne radhe
     *  ne memorie per ridorezim (peer tjeter me internet e merr). Kjo funksionon
     *  pa ruajtje ne disk: radha jeton vetem gjate funksionimit te app-it. */
    public static final class Outbox {
        private final List<String> queue = new ArrayList<>();
        public synchronized void enqueue(String payload) { if (payload != null && !payload.isEmpty()) queue.add(payload); }
        public synchronized List<String> drain() { List<String> r = new ArrayList<>(queue); queue.clear(); return r; }
        public synchronized int size() { return queue.size(); }
        public synchronized void clear() { queue.clear(); }
    }
    public static final Outbox OUTBOX = new Outbox();

    /** Mesh te jete per here te pare ne listen? ndreqje versioni Android (28+ kerkon leje runtime). */
    public static boolean needRuntimePerms() { return Build.VERSION.SDK_INT >= 28; }
}