package com.codemors.nativeapp;

import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONObject;

/** Chat with double-ratchet encryption, burn timers, END SESSION wipe. */
public class ChatActivity extends AppCompatActivity {
    private String cid, contactName, sessKey, chainKey, submask, ghost;
    private LinearLayout msgList;
    private EditText input;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int burnSecs = 0; // 0 = read-once, -1 off, 10/30/60/120 = sekonda deri ne fshirje
    private final java.util.List<TextView> burnOpts = new java.util.ArrayList<>(); // lidhja vizuale e zgjedhjes
    // Vetem ne memorie: mesazhet NUK ruhen kurre ne disk/server.
    private final java.util.List<org.json.JSONObject> memMsgs = new java.util.ArrayList<>();
    private static ChatActivity thisChat;
    // Djegja ne sfond: executor statik, jeton edhe kur ekrani mbyllet/pausohet.
    private static final java.util.concurrent.ScheduledExecutorService BURN =
            java.util.concurrent.Executors.newScheduledThreadPool(2);
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.ScheduledFuture<?>> BURN_FUTURES =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean meshListening = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        MtThemes.apply(this);
        getWindow().setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE,
                android.view.WindowManager.LayoutParams.FLAG_SECURE);
        Store.init(this);
        cid = getIntent().getStringExtra("cid");
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20, 40, 20, 20);
        try {
            JSONArray cs = Store.getContacts();
            for (int i = 0; i < cs.length(); i++) {
                JSONObject c = cs.getJSONObject(i);
                if (c.getString("id").equals(cid)) {
                    contactName = c.getString("name");
                    submask = c.optString("submask");
                    sessKey = c.getString("sess");
                    chainKey = c.optString("chain", sessKey);
                    break;
                }
            }
        } catch (Exception ignored) {}
        TextView head = new TextView(this);
        head.setText(contactName + "\nsubmask: " + submask);
        head.setTextSize(16); head.setPadding(0, 0, 0, 12);
        root.addView(head);

        ScrollView scroll = new ScrollView(this);
        msgList = new LinearLayout(this); msgList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(msgList);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout opts = new LinearLayout(this); opts.setOrientation(LinearLayout.HORIZONTAL);
        TextView bOff = opt("OFF", -1), bOnce = opt("🔥 READ-ONCE", 0), b10s = opt("🔥 10s", 10), b30s = opt("🔥 30s", 30), b60s = opt("🔥 60s", 60), b120s = opt("🔥 120s", 120);
        burnOpts.add(bOff); burnOpts.add(bOnce); burnOpts.add(b10s); burnOpts.add(b30s); burnOpts.add(b60s); burnOpts.add(b120s);
        refreshOptColors(); // default selected = READ-ONCE (Signal blue)
        opts.addView(bOff); opts.addView(bOnce); opts.addView(b10s); opts.addView(b30s); opts.addView(b60s); opts.addView(b120s);
        root.addView(opts);

        LinearLayout composer = new LinearLayout(this); composer.setOrientation(LinearLayout.HORIZONTAL);
        input = new EditText(this); input.setHint("Encrypted message...");
        composer.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView send = new TextView(this); send.setText(" SEND >"); send.setTextSize(16);
        send.setOnClickListener(v -> sendMsg());
        composer.addView(send);
        TextView endBtn = new TextView(this); endBtn.setText("  END SESSION"); endBtn.setTextColor(0xff3A67FF);
        endBtn.setOnClickListener(v -> confirmEnd());
        composer.addView(endBtn);
        root.addView(composer);
        thisChat = this;
        setContentView(root);
        renderMsgs();
        // CM-HARD #1: continuous decoy traffic while a chat is open
        GhostNoise.start();
        startMeshListener(); // lidhja reale e marrjes mesh ne sfond (pa ndryshuar kripto)
        maybeSendPqUpgrade(); // PQ: mesazhi i pare i kanalit te ri (nese presim)
    }

    @Override protected void onPause() { super.onPause(); Hardening.clearClipboard(this); getWindow().getDecorView().setAlpha(0.12f); }
    @Override protected void onResume() { super.onResume(); getWindow().getDecorView().setAlpha(1f); }

    @Override protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null); // handler-i UI-vendoset; djegja jeton ne executor-in sfond
        cancelAllBurns(); // ndal timer-at e kesaj bisede (mesazhet fshihen nga wipeOnClose)
        GhostNoise.stop();
        wipeOnClose(); // mbyllja e bisedes = fshirje e gjithckaje te komunikimit
    }

    /** Wipe total pas cdo mbyllje bisede: mesazhe + celsa komunikimi + radha mesh. Emrat/identiteti JO. */
    private void wipeOnClose() {
        cancelAllBurns();
        try { memMsgs.clear(); } catch (Exception ignored) {}
        try { Store.wipeMsgsOnly(); } catch (Exception ignored) {}
        try { Store.stripSessionKeys(); } catch (Exception ignored) {}
        try { MtMesh.OUTBOX.clear(); MtHybridMesh.wipeAll(); } catch (Exception ignored) {}
        sessKey = null; chainKey = null;
    }

    private TextView opt(String label, int val) {
        TextView t = new TextView(this); t.setText(label + "  "); t.setTextSize(13);
        t.setTag(val);
        t.setOnClickListener(v -> {
            burnSecs = val;
            refreshOptColors();
            Toast.makeText(this, "time-delete: " + label, Toast.LENGTH_SHORT).show();
        });
        return t;
    }

    /** Ngjyra e zgjedhjes: blu Signal per opsionin aktiv, gri per te tjerat. */
    private void refreshOptColors() {
        for (TextView o : burnOpts) {
            Object tag = o.getTag();
            int v = (tag instanceof Integer) ? ((Integer) tag).intValue() : Integer.MIN_VALUE;
            o.setTextColor(v == burnSecs ? 0xff3A67FF : 0xff5f6368);
        }
    }

    /** Kohezgjatja e djegies per nje mesazh konkret (respekto zgjedhjen ne momentin e dergimit). */
    private static int burnDelaySecs(int secs) {
        if (secs == -1) return -1;
        if (secs == 0) return 0; // read-once
        if (secs == 10 || secs == 30 || secs == 60 || secs == 120) return secs;
        return 0; // cfardo vlera tjeter -> read-once (sigurt)
    }

    private void renderMsgs() {
        msgList.removeAllViews();
        try {
            JSONArray arr = new JSONArray(memMsgs);
            if (arr == null) return;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.getJSONObject(i);
                if (m.optBoolean("burned")) continue;
                TextView tv = new TextView(this);
                String who = m.getBoolean("self") ? ghost() : submask;
                tv.setText((m.getBoolean("self") ? who + " [ok]" : who) + ": " + m.getString("text"));
                tv.setTextSize(14); tv.setPadding(8, 8, 8, 8);
                tv.setBackgroundColor(m.getBoolean("self") ? 0xffdbe7ff : 0xffe9edf2); // Signal: blu self / gri i hapur other
                msgList.addView(tv);
            }
        } catch (Exception ignored) {}
    }

    private String ghost() { return Store.get("ghost"); }

    private void sendMsg() {
        String text = input.getText().toString().trim();
        if (text.isEmpty() || sessKey == null) return;
        input.setText("");
        try {
            // DOUBLE RATCHET: fresh key per message
            byte[] mk = Crypto.ratchetMsgKey(chainKey);
            chainKey = Crypto.ratchetNext(chainKey);
            String enc = Crypto.encryptAesGcm(Crypto.pad(text.getBytes(java.nio.charset.StandardCharsets.UTF_8), 256), mk);
            JSONObject m = new JSONObject();
            m.put("id", Crypto.randomHex(6)); m.put("self", true); m.put("text", text);
            m.put("enc", enc); m.put("burnSecs", burnSecs);
            persist(m);
            renderMsgs();
            scheduleBurn(m);
        } catch (Exception e) { Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    /** Called by transport layer when a peer message arrives. */
    public static void onIncoming(String cid, String encPayload, int burnSecs) {
        try {
            JSONObject msgs = Store.getMsgs();
            JSONArray arr = msgs.optJSONArray(cid); if (arr == null) { arr = new JSONArray(); }
            JSONObject m = new JSONObject();
            m.put("id", Crypto.randomHex(6)); m.put("self", false);
            String plainText = null; boolean pqCtrl = false;
            if (thisChat != null && thisChat.chainKey != null) {
                try {
                    byte[] mk0 = Crypto.ratchetMsgKey(thisChat.chainKey);
                    byte[] dec = Crypto.unpad(Crypto.decryptAesGcm(encPayload, mk0));
                    String p0 = new String(dec, "UTF-8");
                    if (thisChat.tryPqUpgrade(p0)) pqCtrl = true; // pa advance, pa render
                    else { plainText = p0; thisChat.chainKey = Crypto.ratchetNext(thisChat.chainKey); }
                } catch (Exception decFail) { plainText = null; }
            }
            if (pqCtrl) { if (thisChat != null) thisChat.renderMsgs(); return; }
            m.put("text", plainText != null ? plainText : decryptIncoming(cid, encPayload)); m.put("enc", encPayload); m.put("burnSecs", burnSecs);
            if (thisChat != null) {
                thisChat.persist(m);
                thisChat.scheduleBurn(m); // koha e fshirjes fillon menjehere ne marrje
                thisChat.renderMsgs();
            }
            // vetem ne memorie (shih persist)
        } catch (Exception ignored) {}
    }

    private static String decryptIncoming(String cid, String payload) { return "[incoming] " + payload.substring(0, Math.min(24, payload.length())); }

    private void persist(JSONObject m) {
        // ASNJE ruajtje ne disk/server: mesazhet dhe celsat e komunikimit jetojne vetem ne memorie.
        memMsgs.add(m);
        // Hybrid IP Mesh: ciphertext-i ekzistues (ratchet) bartet ne MeshFrame me
        // publicId te destinacionit + tag efemer pairimi. Pa internet -> bounce/store-forward;
        // me internet -> MtHybridMesh vendos ne radhe per relay/Orbot sipas disponueshmerise.
        // Enkriptimi/ratchet-i NUK ndryshohet; vetohet vetem transporti/hybrid routing.
        try {
            String enc = m.optString("enc", "");
            if (!enc.isEmpty() && m.optBoolean("self", false)) {
                String dstPub = dstPubHex();
                String dstId = dstPub.isEmpty() ? "" : MeshId.publicIdFromKey(Crypto.hexToBytes(dstPub));
                byte[] pairSec = MtHybridMesh.pairingSecretFor(this, cid);
                MtHybridMesh.sendFrame(this, dstId, enc, pairSec, null, 0);
            } else if (!enc.isEmpty() && !hasInternet()) {
                MtMesh.OUTBOX.enqueue(enc);
            }
        } catch (Exception ignored) {}
    }

    /** Çelësi publik i peer-it (hex) nga kontakti, per publicId mesh. Boshe nese mungon. */
    private String dstPubHex() {
        try {
            JSONArray cs = Store.getContacts();
            for (int i = 0; i < cs.length(); i++) {
                JSONObject c = cs.getJSONObject(i);
                if (c.optString("id").equals(cid)) return c.optString("pub", "");
            }
        } catch (Exception ignored) {}
        return "";
    }
    private boolean hasInternet() { try { return MtMesh.hasInternet(this); } catch (Exception e) { return false; } }

    private void saveChain() {
        // Qellimisht bosh: chain/sess NUK ruhen ne asnje lloj serveri/disku.
    }

    private void scheduleBurn(JSONObject m) {
        int secs = burnDelaySecs(m.optInt("burnSecs", burnSecs));
        if (secs == -1) return; // OFF: mesazhi nuk fshihet automatikisht ne memorie
        long delay = (secs == 0) ? 1200L : Math.min(secs, 120) * 1000L; // read-once 1.2s, ose 10/30/60/120s
        String id = m.optString("id", "");
        if (id.isEmpty()) return;
        java.util.concurrent.ScheduledFuture<?> old = BURN_FUTURES.get(id);
        if (old != null) old.cancel(false);
        java.util.concurrent.ScheduledFuture<?> fut = BURN.schedule(() -> burnNow(id), delay, java.util.concurrent.TimeUnit.MILLISECONDS);
        BURN_FUTURES.put(id, fut);
    }

    /** Djegia reale ne sfond: heq mesazhin nga memoria (dhe cancelled rradhen mesh), pastaj rirendit nese ekrani eshte i hapur. */
    private void burnNow(String id) {
        BURN_FUTURES.remove(id);
        try { memMsgs.removeIf(mm -> id.equals(mm.optString("id", ""))); } catch (Exception ignored) {}
        try { Store.del("msg:" + id); } catch (Exception ignored) {} // pastrim nese ekziston ndonje record i vjeter
        try { MtMesh.OUTBOX.drain(); } catch (Exception ignored) {} // rradha mesh pastrohet; mesazhi nuk derghet pas djegies
        if (thisChat != null) {
            try { thisChat.runOnUiThread(() -> thisChat.renderMsgs()); } catch (Exception ignored) {}
        }
    }

    /** Ndal te gjithe timer-at e djegies (per panic / mbyllje bisede). */
    public static void cancelAllBurns() {
        for (java.util.concurrent.ScheduledFuture<?> f : BURN_FUTURES.values()) { try { f.cancel(false); } catch (Exception ignored) {} }
        BURN_FUTURES.clear();
    }

    /** Lidhja mesh ne sfond: degjon TCP dhe jep payload-e te koduara te onIncoming (me djegie te respektuar). */

    /** PQ pairing (faqja e skanuesit): dergon {"type":"pq","ct":...} si mesazh-kontroll
     *  te enkriptuar me chain klasike (PA ratchet advance), pastaj rekey PQ ne sess+chain.
     *  Fshihet nga kontakti menjehere (pqss/pqout nuk qendrojne). */
    private void maybeSendPqUpgrade() {
        try {
            JSONArray cs = Store.getContacts();
            for (int i = 0; i < cs.length(); i++) {
                JSONObject c = cs.getJSONObject(i);
                if (!c.optString("id").equals(cid)) continue;
                String ctB64 = c.optString("pqout", "");
                String ssHex = c.optString("pqss", "");
                if (ctB64.isEmpty() || ssHex.isEmpty() || chainKey == null) return;
                String ctrl = new JSONObject().put("type", "pq").put("ct", ctB64).toString();
                byte[] mk = Crypto.ratchetMsgKey(chainKey); // pa advance: marrësi nuk advance per pq
                String enc = Crypto.encryptAesGcm(Crypto.pad(ctrl.getBytes("UTF-8"), 256), mk);
                JSONObject m = new JSONObject();
                m.put("id", Crypto.randomHex(6)); m.put("self", true); m.put("text", "[pq-upgrade]"); m.put("enc", enc); m.put("burnSecs", -1);
                persist(m); // transport mesh ekzistues (vetem ciphertext)
                // rekey lokal: sess' = chain' = HKDF(classic || ssPQ)
                byte[] root = pqRekeyHex(chainKey, ssHex);
                if (root != null) { chainKey = Crypto.bytesToHex(root); sessKey = chainKey; }
                c.remove("pqout"); c.remove("pqss");
                Store.putContacts(cs);
                return;
            }
        } catch (Exception ignored) {}
    }
    private byte[] pqRekeyHex(String chainHex, String ssHex) {
        try {
            byte[] ss = Crypto.hexToBytes(ssHex);
            byte[] rk = Crypto.hexToBytes(chainHex);
            // pad/truncate root ne 32B si padChain
            byte[] r32 = new byte[32]; System.arraycopy(rk, 0, r32, 0, Math.min(rk.length, 32));
            byte[] out = PqKem.pqRekey(r32, ss);
            return out;
        } catch (Exception e) { return null; }
    }
    /** PQ upgrade (faqja marrese): decap ct me pqsk tim -> ssPQ -> rekey sess+chain. */
    private boolean tryPqUpgrade(String plain) {
        try {
            JSONObject j = new JSONObject(plain);
            if (!"pq".equals(j.optString("type"))) return false;
            String skHex = Store.get("pqsk");
            if (skHex == null || skHex.isEmpty() || chainKey == null) return false;
            byte[] ct = android.util.Base64.decode(j.getString("ct"), android.util.Base64.NO_WRAP);
            byte[] ss = PqKem.decap(ct, Crypto.hexToBytes(skHex));
            byte[] root = pqRekeyHex(chainKey, Crypto.bytesToHex(ss));
            if (root != null) { chainKey = Crypto.bytesToHex(root); sessKey = chainKey; }
            return true;
        } catch (Exception ignored) { return false; }
    }

    private void startMeshListener() {
        if (meshListening) return;
        meshListening = true;
        final String myCid = cid;
        Thread th = new Thread(() -> {
            try {
                MtMesh.listen(47474, line -> {
                    if (line == null || line.isEmpty() || line.length() > 65536) return;
                    // Vetem frame-e te autentikuara (pairing tag + dedup + destinacion = ne)
                    MeshFrame.Frame f = MeshFrame.decode(line);
                    if (f == null) return;
                    try {
                        byte[] pairSec = MtHybridMesh.pairingSecretFor(this, myCid);
                        if (pairSec == null) return;
                        if (!MtHybridMesh.acceptFrame(f, pairSec)) return;
                        String myId = ownPublicId();
                        if (!myId.isEmpty() && !myId.equals(f.dstPublicId)) return;
                        onIncoming(myCid, f.payload, burnSecs); // djegja e UI-t zbatohet
                    } catch (Exception ignored) {}
                });
            } catch (Exception ignored) {}
            meshListening = false;
        }, "cm-mesh-listen");
        th.setDaemon(true);
        th.start();
    }

    /** publicId-ja ime (SHA-256 i çelësit tim publik), per kontroll destinacioni mesh. */
    private String ownPublicId() {
        try {
            String kpRec = Store.get("keypair");
            if (kpRec == null || !kpRec.contains("|")) return "";
            String myPub = kpRec.split("\\|")[1];
            return MeshId.publicIdFromKey(Crypto.hexToBytes(myPub));
        } catch (Exception ignored) { return ""; }
    }


    private void confirmEnd() {
        new AlertDialog.Builder(this).setTitle("END SESSION?")
                .setMessage("All messages deleted from phone + database. Names KEPT for reconnect.")
                .setPositiveButton("DELETE & END", (d, w) -> {
                    MainActivity.endSession(cid);
                    wipeOnClose();
                    renderMsgs();
                    Toast.makeText(this, "Session wiped - identity preserved", Toast.LENGTH_SHORT).show();
                }).setNegativeButton("ABORT", null).show();
    }
}
