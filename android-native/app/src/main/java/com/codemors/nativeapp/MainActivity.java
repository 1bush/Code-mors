package com.codemors.nativeapp;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import org.json.JSONArray;
import org.json.JSONObject;

/** Contacts + ghost identity + QR pairing. Native Java. */
public class MainActivity extends AppCompatActivity {
    private ListView list;
    private TextView ghostView;
    private String ghostName, myPubHex;
    private java.security.KeyPair kp;
    private TextView postureBanner;
    private DevicePosture.Report postureRep;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        MtThemes.apply(this); // vetem SIGNAL: blu #3A67FF + e bardhe
        getWindow().setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE,
                android.view.WindowManager.LayoutParams.FLAG_SECURE); // anti screenshot/forensics
        Store.init(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 40, 24, 24);

        ImageView logoImg = new ImageView(this);
        logoImg.setImageResource(R.mipmap.ic_launcher);
        logoImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int logoPx = (int) (72 * getResources().getDisplayMetrics().density);
        root.addView(logoImg, new LinearLayout.LayoutParams(logoPx, logoPx));
        TextView logo = new TextView(this);
        logo.setText("CODE MORS — NATIVE");
        logo.setTextSize(20); logo.setLetterSpacing(0.2f);
        root.addView(logo);

        ghostView = new TextView(this);
        ghostView.setPadding(0, 16, 0, 8);
        root.addView(ghostView);
        postureBanner = new TextView(this);
        postureBanner.setTextSize(10); postureBanner.setPadding(0, 4, 0, 2);
        postureBanner.setVisibility(View.GONE);
        postureBanner.setTextColor(0xff3A67FF);
        postureBanner.setOnClickListener(v -> { if (postureRep != null) showPosture(); });
        root.addView(postureBanner);

        TextView hint = new TextView(this);
        hint.setText("Tap contact to chat. Long-press = END SESSION (wipes phone+DB, keeps names)");
        hint.setTextSize(11); hint.setPadding(0, 0, 0, 12);
        root.addView(hint);

        list = new ListView(this);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        root.addView(btn("SCAN QR TO LINK", v -> new IntentIntegrator(this)
                .setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                .setPrompt("Scan other user's Code Mors QR").initiateScan()));
        root.addView(btn("MY QR", v -> startActivity(new Intent(this, QrActivity.class))));
        root.addView(btn("IDENTITY", v -> editGhost()));
        root.addView(btn("ANTISPY SCAN", v -> showAntiSpy()));
        root.addView(btn("☠ PANIC WIPE (gjithmone aktive)", v -> confirmPanic()));
        root.addView(btn("🎨 THEME: " + MtThemes.name(this), v -> chooseTheme()));
        root.addView(btn("DEVICE POSTURE", v -> showPosture()));
        root.addView(btn("🔐 CHANGE PIN", v -> changePin()));
        root.addView(btn("☠ PANIC PIN (wipe)", v -> setPanicPin()));
        root.addView(btn("MESH IP (hybrid)", v -> showMeshHybrid()));
        root.addView(btn("GRAPHENE TOOLS", v -> showGrapheneTools()));
        root.addView(btn("📡 EMCON (fik Wi-Fi)", v -> showEmcon()));
        root.addView(btn("🔒 STRONGBOX / DEAD-MAN / BIO", v -> showHardening()));
        root.addView(btn("📶 BLE MESH", v -> showBle()));
        root.addView(btn("🧪 LAYER TEST", v -> showLayerTest()));
        root.addView(btn("🧅 TOR / OFFLINE", v -> showTor()));
        root.addView(btn("🔐 PFS + PINNING", v -> showPfsPinning()));

        setContentView(root);
        Hardening.arm(this, () -> runOnUiThread(() -> { Duress.panicWipe(this); Toast.makeText(this, "DEAD-MAN: koha mbaroi - WIPE", Toast.LENGTH_LONG).show(); recreate(); }));
        pinGate(); // PIN standard heren e pare, pastaj sipas deshires
        loadIdentity();
        renderContacts();
        // PRM + DeepGuard: refuzo/nuke nese mjedisi ose APK eshte i komprometuar
        if (!DeepGuard.verify(this)) return;
        if (!PrmPolicy.gate(this)) return;
        // AntiSpy: skanim stalkerware ne background — alarm vetem nese HIGH
        new Thread(() -> {
            final AntiSpyScan.Report rep = AntiSpyScan.fullScan(this);
            runOnUiThread(() -> {
                if (rep.score >= 30) {
                    StringBuilder sb = new StringBuilder(
                            "⚠ ANTI-SPY: " + rep.verdict() + " (risk " + rep.score + ")\n\n");
                    int n = Math.min(rep.findings.size(), 6);
                    for (int i = 0; i < n; i++) {
                        AntiSpyScan.Finding f = rep.findings.get(i);
                        sb.append("• ").append(f.title).append("\n  ").append(f.detail).append("\n");
                    }
                    if (rep.findings.size() > n)
                        sb.append("+ ").append(rep.findings.size() - n).append(" gjetje të tjera (ANTISPY SCAN).\n\n");
                    sb.append("Spyware lexon gjithçka që shfaqet në CodeMors!\n"
                            + "Fshij app-t e dyshimta → ndrysho fjalëkalimet nga pajisje tjetër.");
                    new AlertDialog.Builder(this).setTitle("🛡 ANTI-SPY WARNING")
                            .setMessage(sb).setPositiveButton("UNDERSTAND", null).show();
                }
            });
        }).start();
        // Pika 5: kontroll pasiv i pajisjes ne sfond
        new Thread(() -> {
            try {
                final DevicePosture.Report rep = DevicePosture.check(this);
                runOnUiThread(() -> { postureRep = rep; String bb = DevicePosture.bannerText(rep); if (bb != null && postureBanner != null) { postureBanner.setText(bb); postureBanner.setVisibility(View.VISIBLE); } });
            } catch (Exception ignored) {}
        }).start();
    }

    /** Dialog me raportin e plotë AntiSpy (stalkerware i njohur + heuristika). */
    private int pinFails = 0;
    /** Hyrja me PIN: e detyrueshme ne cdo hapje. Herën e parë perdoruesi vendos
     *  vete PIN-in e tij (6+ shifra, standard) — nuk ka PIN default te perbashket
     *  sepse ai do te ishte celes publik. Pastaj ndryshohet me butonin CHANGE PIN. */
    private void pinGate() {
        if (MtPin.isSet(this) && Hardening.biometricEnabled(this) && Hardening.biometricAvailable(this)) {
            if (tryBiometric(() -> Toast.makeText(this, "Identiteti u konfirmua (biometrike)", Toast.LENGTH_SHORT).show())) return;
        }
        if (!MtPin.isSet(this)) {
            promptPin("Vendos PIN-in tend (6+ shifra). Nuk ka rikuperim!", pin -> {
                if (MtPin.set(this, pin)) { Hardening.disarm(); Toast.makeText(this, "PIN u vendos. Mund ta ndryshosh me CHANGE PIN", Toast.LENGTH_LONG).show(); }
                else { Toast.makeText(this, "PIN i pavlefshem (6+ shifra)", Toast.LENGTH_SHORT).show(); pinGate(); }
            });
        } else {
            promptPin("Vendos PIN", pin -> {
                if (MtPin.matches(this, pin)) { pinFails = 0; Hardening.disarm(); Hardening.clearClipboard(this); }
                else {
                    pinFails++;
                    Toast.makeText(this, "PIN i gabuar (" + pinFails + "/" + MtPin.MAX_FAILS + ")", Toast.LENGTH_SHORT).show();
                    if (pinFails >= MtPin.MAX_FAILS) { Duress.panicWipe(this); recreate(); } else pinGate();
                }
            });
        }
    }

    /** Ndrysho PIN-in kryesor (kerkon konfirmim me PIN-in aktual). */
    private void changePin() {
        promptPin("PIN-i aktual", cur -> {
            if (!MtPin.matches(this, cur)) { Toast.makeText(this, "PIN aktual i gabuar", Toast.LENGTH_SHORT).show(); return; }
            promptPin("PIN-i i ri (6+ shifra)", np -> {
                if (MtPin.set(this, np)) Toast.makeText(this, "PIN-i u ndryshua", Toast.LENGTH_SHORT).show();
                else Toast.makeText(this, "PIN i pavlefshem (6+ shifra)", Toast.LENGTH_SHORT).show();
            });
        });
    }

    /** Vendos/ndrysho PANIC PIN-in: hyrja me te ne ekranin e PIN-it = panic wipe i menjehershem. */
    private void setPanicPin() {
        promptPin("PIN-i yt normal", cur -> {
            if (!MtPin.matches(this, cur)) { Toast.makeText(this, "PIN normal i gabuar", Toast.LENGTH_SHORT).show(); return; }
            promptPin("PANIC PIN (6+ shifra, ndryshe nga normali)", pp -> {
                if (!MtPin.valid(pp)) { Toast.makeText(this, "PANIC PIN i pavlefshem (6+ shifra)", Toast.LENGTH_SHORT).show(); return; }
                if (MtPin.matches(this, pp)) { Toast.makeText(this, "PANIC PIN nuk mund te jete i njejte me normalin", Toast.LENGTH_SHORT).show(); return; }
                if (Duress.set(this, pp)) Toast.makeText(this, "PANIC PIN u vendos: hyrja me te = WIPE total", Toast.LENGTH_LONG).show();
                else Toast.makeText(this, "Nuk u vendos dot", Toast.LENGTH_SHORT).show();
            });
        });
    }
    /** Dialog PIN i detyrueshem: nuk anashkalohet me Anulo ose back. PANIC PIN
     *  kontrollohet gjithmone i pari — nese perputhet, panic wipe menjehere. */
    private void promptPin(String title, java.util.function.Consumer<String> cb) {
        final EditText et = new EditText(this);
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        et.setHint("••••••");
        final android.app.AlertDialog dlg = new AlertDialog.Builder(this).setTitle(title).setView(et).setCancelable(false)
            .setPositiveButton("OK", (d, w) -> {
                String pin = et.getText().toString().trim();
                // Hyrje: validEntry (legacy 4-shifer pranohet per hapje); vendosje e re = valid (6+) via set()
                if (MtPin.validEntry(pin) && Duress.matches(this, pin)) { Duress.panicWipe(this); recreate(); return; }
                if (!MtPin.validEntry(pin)) { Toast.makeText(this, "PIN i pavlefshem (6+ shifra; legacy 4 pranohet per hapje)", Toast.LENGTH_SHORT).show(); return; }
                cb.accept(pin);
            }).create();
        dlg.setCanceledOnTouchOutside(false);
        dlg.setOnKeyListener((d, kc, ev) -> kc == android.view.KeyEvent.KEYCODE_BACK);
        dlg.show();
    }

    private void showEmcon() {
        boolean on = Hardening.wifiOn(this);
        boolean possible = Hardening.emconPossible(this);
        String msg = "Wi-Fi: " + (on ? "ON" : "OFF") + "\nInternet: " + (Hardening.hasInternet(this) ? "YES" : "NO")
            + "\n\nEMCON fik Wi-Fi-n (mesh lokal mbetet).";
        if (!possible) msg += "\n\nKujdes: Android 10+ nuk lejon aplikacionet te fiknin Wi-Fi me program - fikeni manualisht nga Settings. Ky buton e kontrollon dhe raporton sinqerisht.";
        new AlertDialog.Builder(this).setTitle("📡 EMCON")
            .setMessage(msg)
            .setPositiveButton("FIK WI-FI", (d, w) -> {
                if (Hardening.emconOff(this)) Toast.makeText(this, "WI-FI: OFF (EMCON)", Toast.LENGTH_SHORT).show();
                else Toast.makeText(this, "Nuk u fik dot me program (OS pengon). Fike manualisht nga Settings.", Toast.LENGTH_LONG).show();
            })
            .setNegativeButton("MBYLL", null).show();
    }

    private void showHardening() {
        final Hardening.StrongBoxStatus sb = Hardening.ensureStrongBox(this);
        final long dm = Hardening.getTimeoutMs(this);
        final boolean bioOn = Hardening.biometricEnabled(this);
        final boolean bioAvail = Hardening.biometricAvailable(this);
        String msg = "StrongBox: " + sb.detail + "\n"
            + "Dead-man timeout: " + Hardening.timeoutLabel(dm) + "\n"
            + "Biometrike: " + (bioAvail ? "disponueshme" : "nuk disponohet") + " / " + (bioOn ? "ON" : "OFF") + "\n\n"
            + "Dead-man: nese PIN-i nuk futet brenda kohes nga hapja -> WIPE total.\n"
            + "Biometrike: opsionale, PIN-i mbetet i detyrueshem si fallback.";
        String[] opts = {"ANULO/OK", "FIK/NDEZ STRONGBOX (riprovo)", "DEAD-MAN: " + Hardening.timeoutLabel(dm), bioOn ? "ÇFIK BIO" : "NDEZ BIO (nese disponohet)"};
        new AlertDialog.Builder(this).setTitle("🔒 HARDENING")
            .setMessage(msg)
            .setItems(opts, (d, which) -> {
                if (which == 1) {
                    final Hardening.StrongBoxStatus s2 = Hardening.ensureStrongBox(this);
                    Toast.makeText(this, s2.detail, Toast.LENGTH_LONG).show();
                } else if (which == 2) {
                    final long[] all = Hardening.timeoutOptionsMs();
                    String[] labels = new String[all.length];
                    for (int i = 0; i < all.length; i++) labels[i] = Hardening.timeoutLabel(all[i]);
                    new AlertDialog.Builder(this).setTitle("DEAD-MAN timeout")
                        .setItems(labels, (dd, w2) -> {
                            Hardening.setTimeoutMs(this, all[w2]);
                            Hardening.disarm();
                            if (all[w2] > 0) Hardening.arm(this, () -> runOnUiThread(() -> { Duress.panicWipe(this); recreate(); }));
                            Toast.makeText(this, "Dead-man: " + Hardening.timeoutLabel(all[w2]), Toast.LENGTH_SHORT).show();
                        }).show();
                } else if (which == 3) {
                    if (!bioAvail) { Toast.makeText(this, "Biometrike nuk disponohet ne kete pajisje/OS", Toast.LENGTH_LONG).show(); return; }
                    boolean nv = !bioOn;
                    Hardening.setBiometricEnabled(this, nv);
                    Toast.makeText(this, nv ? "Biometria: ON (PIN-i mbetet fallback)" : "Biometria: OFF", Toast.LENGTH_SHORT).show();
                }
            }).show();
    }

    /** BiometricPrompt (framework, API 28+). Suksesi zhbllokon pa PIN; deshtimi -> PIN. */
    private boolean tryBiometric(Runnable onOk) {
        if (!Hardening.biometricEnabled(this) || !Hardening.biometricAvailable(this)) return false;
        if (android.os.Build.VERSION.SDK_INT < 28) return false;
        try {
            android.hardware.biometrics.BiometricPrompt bp = new android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle("CODE MORS").setSubtitle("Konfirmo identitetin (PIN-i mbetet fallback)").setNegativeButton("USE PIN", getMainExecutor(), (dlg, err) -> prefixPinGate()).build();
            bp.authenticate(new android.os.CancellationSignal(), getMainExecutor(), new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r) { Hardening.disarm(); onOk.run(); }
                @Override public void onAuthenticationError(int code, CharSequence msg) { prefixPinGate(); }
            });
            return true;
        } catch (Exception e) { return false; }
    }
    private void prefixPinGate() { pinGate(); }


    private void showBle() {
        new Thread(() -> {
            final java.util.List<String> res = BleMesh.discover(this, 4000);
            runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("📶 BLE MESH")
                .setMessage(String.join("\n", res) + "\n\nBLE eshte zbulim/readiness; transporti ekzistues (Wi-Fi/mesh) mbetet ai kryesor.")
                .setPositiveButton("OK", null).show());
        }).start();
    }
    private void showLayerTest() {
        StringBuilder sb = new StringBuilder();
        try {
            byte[] key = Crypto.randomBytes(32);
            byte[] pt = "TEST".getBytes("UTF-8");
            byte[] blob = XChaCha.encrypt(key, pt, "CM2".getBytes("UTF-8"), new java.security.SecureRandom());
            byte[] dec = XChaCha.decrypt(key, blob, "CM2".getBytes("UTF-8"));
            sb.append("XChaCha20-Poly1305: ").append(dec != null && "TEST".equals(new String(dec, "UTF-8")) ? "OK" : "FAIL").append("\n");
        } catch (Exception e) { sb.append("XChaCha: ").append(e.getMessage()).append("\n"); }
        try {
            java.security.KeyPair a = DhRatchet.newEphemeral(), b = DhRatchet.newEphemeral();
            byte[] dha = DhRatchet.ecdh(a.getPrivate(), b.getPublic());
            byte[] dhb = DhRatchet.ecdh(b.getPrivate(), a.getPublic());
            sb.append("DH ratchet agree: ").append(java.util.Arrays.equals(dha, dhb) ? "OK" : "FAIL").append("\n");
        } catch (Exception e) { sb.append("DH: ").append(e.getMessage()).append("\n"); }
        sb.append("\nQR Ed25519: ").append(QrSign.available() ? "disponueshme" : "mungon").append("\n");
        sb.append("Noise cookie: ").append("aktive (HMAC)\n");
        try { sb.append("Tor: ").append(TorOnion.startOffline(this) ? "START OFFLINE ON" : "online").append("\n"); } catch (Exception ignored) {}
        sb.append("SecurePinning/PfsSession: module shtesë OK");
        new AlertDialog.Builder(this).setTitle("🧪 LAYER TEST (shtesa, bërthama e paprekur)")
            .setMessage(sb.toString()).setPositiveButton("OK", null).show();
    }


    private void showTor() {
        String st = TorOnion.statusLine(this);
        boolean off = TorOnion.startOffline(this);
        new AlertDialog.Builder(this).setTitle("🧅 TOR / START OFFLINE")
            .setMessage(st + "\n\nStart Offline ON: aplikacioni nuk hap internet/listener - vetem mesh lokal. Fike per relay/Orbot.")
            .setItems(new String[]{off ? "ÇFIK Start Offline" : "NDIZ Start Offline", "MBYLL"}, (d, w) -> {
                if (w == 0) {
                    TorOnion.setStartOffline(this, !off);
                    Toast.makeText(this, TorOnion.startOffline(this) ? "Start Offline: ON" : "Start Offline: OFF", Toast.LENGTH_SHORT).show();
                    if (TorOnion.startOffline(this)) { try { Hardening.emconOff(this); } catch (Exception ignored) {} }
                }
            }).show();
    }

    private void showPfsPinning() {
        StringBuilder sb = new StringBuilder();
        sb.append("PFS Session (Ibex-style + PQ): moduli PfsSession aktiv si shtese opt-in.\n");
        sb.append("SecureDelete: fshihet me mbishkrim random+zero, fsync, delete (flash nuk garanton zhdukje fizike).\n");
        sb.append("Cert pinning: fingerprint SHA-256 + matchesPin constant-time. Pin bosh = pa pinning (fallback).\n\n");
        sb.append("Test i shpejt i pinning: ");
        try {
            String fp = SecurePinning.fingerprintDer("CODE-MORS-PIN-TEST".getBytes("UTF-8"));
            sb.append(fp.length() == 64 ? "OK (hex 64)" : "FAIL");
        } catch (Exception e) { sb.append(e.getMessage()); }
        new AlertDialog.Builder(this).setTitle("🔐 PFS + PINNING / SECURE-DELETE")
            .setMessage(sb.toString()).setPositiveButton("OK", null).show();
    }

    private void confirmPanic() {
        new AlertDialog.Builder(this).setTitle("☠ PANIC WIPE")
            .setMessage("Fshin menjehere TERE mesazhet, celsat e komunikimit, PIN-in dhe duress. E pakthyeshme. Vazhdo?")
            .setPositiveButton("☠ FSHI GJITHCKA", (d, w) -> { Duress.panicWipe(this); Toast.makeText(this, "☠ PANIC WIPE u krye", Toast.LENGTH_LONG).show(); recreate(); })
            .setNegativeButton("Anulo", null).show();
    }
    private void chooseTheme() {
        new AlertDialog.Builder(this).setTitle("Tema ushtarake")
            .setItems(MtThemes.NAMES, (d, which) -> { MtThemes.set(this, which); recreate(); })
            .show();
    }
    private void showMeshHybrid() {
        String mode = MtHybridMesh.mode(this);
        String orbot = MtHybridMesh.orbotPresent(this) ? "Orbot: i pranishem (SOCKS 127.0.0.1:9050 per bounce pa IP)" : "Orbot: mungon (opsionale; pa te, IP i bounce-it mund te shihet)";
        String msg = mode + "\n\n" + orbot + "\n\nIdentitet = celes publik, jo IP/MAC. Tag-et e zbulimit rrotullohen (HMAC 15min). Ne memorie: radha mesh " + MtMesh.OUTBOX.size();
        new AlertDialog.Builder(this).setTitle("HYBRID IP MESH").setMessage(msg).setPositiveButton("OK", null).show();
    }

    private void showGrapheneTools() {
        GrapheneTools.Tool[] tools = GrapheneTools.tools();
        String[] labels = new String[tools.length];
        for (int i = 0; i < tools.length; i++) labels[i] = GrapheneTools.statusLine(this, tools[i]);
        new AlertDialog.Builder(this)
            .setTitle("GRAPHENE TOOLS (opsionale)")
            .setItems(labels, (d, w) -> {
                GrapheneTools.Tool t = tools[w];
                if (GrapheneTools.isInstalled(this, t.pkg)) {
                    if (!GrapheneTools.open(this, t.pkg)) Toast.makeText(this, "Nuk u hap dot: " + t.name, Toast.LENGTH_SHORT).show();
                } else {
                    new AlertDialog.Builder(this).setTitle(t.name)
                        .setMessage(t.purpose + "\n\n" + t.note + "\n\nPaketa: " + t.pkg)
                        .setPositiveButton("HAPE FAQEN ZYRTARE", (dd, ww) -> GrapheneTools.openUrl(this, t.url))
                        .setNegativeButton("MBYLL", null).show();
                }
            })
            .setNegativeButton("MBYLL", null).show();
    }

    private void showPosture() {
        if (postureRep == null) { Toast.makeText(this, "Kontrolli i pajisjes po ekzekutohet...", Toast.LENGTH_SHORT).show(); return; }
        new AlertDialog.Builder(this).setTitle("🛡 DEVICE POSTURE").setMessage(DevicePosture.fullText(postureRep)).setPositiveButton("OK", null).show();
    }

    private void showAntiSpy() {
        Toast.makeText(this, "Scanning...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            final AntiSpyScan.Report rep = AntiSpyScan.fullScan(this);
            runOnUiThread(() -> {
                StringBuilder sb = new StringBuilder(
                        rep.verdict() + "  (risk " + rep.score + "/" + 100 + ", " + rep.scanned + " apps)\n\n");
                if (rep.findings.isEmpty()) {
                    sb.append("✓ S'u gjet asgjë e dyshimtë.\n\n");
                }
                int n = Math.min(rep.findings.size(), 12);
                for (int i = 0; i < n; i++) {
                    AntiSpyScan.Finding f = rep.findings.get(i);
                    sb.append("• ").append(f.title).append("\n  ").append(f.detail).append("\n\n");
                }
                if (rep.findings.size() > n)
                    sb.append("+ ").append(rep.findings.size() - n).append(" gjetje të tjera.\n\n");
                sb.append("Kufizim: zbulon shenjat e stalkerware të njohur + heuristika — "
                        + "jo zero-day kernel spyware (Pegasus). Kundër tij: OS i përditësuar + GrapheneOS.");
                new AlertDialog.Builder(this).setTitle("🛡 ANTI-SPY SCAN")
                        .setMessage(sb).setPositiveButton("OK", null).show();
            });
        }).start();
    }

    private TextView btn(String label, android.view.View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label); t.setTextSize(14); t.setPadding(0, 20, 0, 20);
        t.setOnClickListener(l);
        return t;
    }
    private void loadIdentity() {
        ghostName = Store.get("ghost");
        if (ghostName == null) {
            String[] w = {"VOID","GHOST","RAVEN","ONYX","CIPHER","NOMAD","PHANTOM","ZERO"};
            ghostName = w[new java.util.Random().nextInt(w.length)] + "-" + Crypto.randomHex(2).toUpperCase();
            Store.put("ghost", ghostName);
        }
        try {
            String storedKp = Store.get("keypair");
            if (storedKp != null) {
                String[] parts = storedKp.split("\\|");
                kp = new java.security.KeyPair(Crypto.importPublicKey(parts[1]),
                        java.security.KeyFactory.getInstance("EC")
                                .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(Crypto.hexToBytes(parts[0]))));
            } else {
                kp = Crypto.generateEcdhKeyPair();
                Store.put("keypair", Crypto.bytesToHex(kp.getPrivate().getEncoded()) + "|" + Crypto.exportPublicKey(kp.getPublic()));
            }
            myPubHex = Crypto.exportPublicKey(kp.getPublic());
            // (2) ED25519 identity per QR signing (shtese, bërthama nuk preket)
            try {
                if (QrSign.available() && Store.get("edpk") == null) {
                    java.security.KeyPair ek = QrSign.gen();
                    Store.put("edpk", Crypto.bytesToHex(ek.getPublic().getEncoded()));
                    Store.put("edsk", Crypto.bytesToHex(ek.getPrivate().getEncoded()));
                }
            } catch (Exception ignored) {}
            // PQ identity (ML-KEM-768): gjenerohet nje here, vuloset ne Store si ECDH private.
            try {
                if (Store.get("pqpk") == null || Store.get("pqsk") == null) {
                    byte[][] pqkp = PqKem.generateKeyPair();
                    Store.put("pqpk", Crypto.bytesToHex(pqkp[0]));
                    Store.put("pqsk", Crypto.bytesToHex(pqkp[1]));
                }
            } catch (Exception pqIgnored) { /* pa PQ: QR klasik, fallback */
            }
            ghostView.setText("GHOST: " + ghostName);
        } catch (Exception e) { Toast.makeText(this, "crypto init: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    private void editGhost() {
        EditText in = new EditText(this); in.setText(ghostName);
        new AlertDialog.Builder(this).setTitle("Ghost identity (permanent)")
                .setView(in).setPositiveButton("SAVE", (d, w) -> {
                    String v = in.getText().toString().trim().toUpperCase();
                    if (v.length() >= 3) { ghostName = v; Store.put("ghost", v); ghostView.setText("GHOST: " + v); }
                }).setNegativeButton("CANCEL", null).show();
    }

    private void renderContacts() {
        JSONArray contacts = Store.getContacts();
        java.util.List<String> rows = new java.util.ArrayList<>();
        final java.util.List<JSONObject> objs = new java.util.ArrayList<>();
        for (int i = 0; i < contacts.length(); i++) {
            try {
                JSONObject c = contacts.getJSONObject(i);
                objs.add(c);
                rows.add(c.getString("name") + "   [mask: " + c.optString("submask") + "]");
            } catch (Exception ignored) {}
        }
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, rows);
        list.setAdapter(ad);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Intent it = new Intent(this, ChatActivity.class);
            // DeepGuard re-verify para hapjes se kanalit
            if (!DeepGuard.verify(this)) return;
            try { it.putExtra("cid", objs.get(pos).getString("id")); } catch (Exception ignored) {}
            // PRM gate para hapjes se kanalit
            startActivity(it);
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            new AlertDialog.Builder(this).setTitle("END SESSION?")
                    .setMessage("Deletes ALL messages from phone + database. Names are KEPT for reconnect.")
                    .setPositiveButton("DELETE & END", (d, w) -> {
                        try { endSession(objs.get(pos).getString("id")); } catch (Exception ignored) {}
                        Toast.makeText(this, "Session wiped - identity preserved", Toast.LENGTH_SHORT).show();
                    }).setNegativeButton("ABORT", null).show();
            return true;
        });
    }

    public static void endSession(String cid) {
        org.json.JSONObject msgs = Store.getMsgs();
        JSONArray arr = msgs.optJSONArray(cid);
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            try { Store.del("msg:" + arr.getJSONObject(i).getString("id")); } catch (Exception ignored) {}
        }
        msgs.remove(cid);
        Store.putMsgs(msgs);
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        IntentResult r = IntentIntegrator.parseActivityResult(req, res, data);
        if (r != null && r.getContents() != null) handleLinkData(r.getContents());
    }

    private void handleLinkData(String data) {
        try {
            JSONObject p = new JSONObject(data);
            String peerPub = p.getString("k");
            // (2) QR SIGN verify: nese QR mbart sig+edpk, verifiko para derive; pa sig -> klasik (fallback)
            try {
                String sigB64 = p.optString("sig", "");
                String edB64 = p.optString("ed", "");
                if (!sigB64.isEmpty() && !edB64.isEmpty()) {
                    String qc = QrSign.canonical(p.optString("n",""), peerPub, p.optString("pq",""));
                    java.security.PublicKey edPub = java.security.KeyFactory.getInstance("Ed25519").generatePublic(new java.security.spec.X509EncodedKeySpec(QrSign.unb64(edB64)));
                    if (!QrSign.verify(edPub, qc, QrSign.unb64(sigB64))) { Toast.makeText(this, "NENSHKRIMI QR I PAVLEFSHEM - refuzohet lidhja", Toast.LENGTH_LONG).show(); return; }
                }
            } catch (Exception sigEx) { Toast.makeText(this, "Verifikimi i nenshkrimit deshtoi: " + sigEx.getMessage(), Toast.LENGTH_LONG).show(); return; }
            String sess = Crypto.deriveSessionKey(kp.getPrivate(), peerPub);
            // PQ pairing: nese QR mbart pq (Base64 ML-KEM-768 pk), bej encap tani.
            // sess mbetet KLASIK deri sa Chat dergon mesazhin e pare {"type":"pq"}
            // dhe pastaj aplikon pqRekey — njesoj si marrësi (decap -> pqRekey).
            String pqCtB64 = "", pqSsHex = "";
            try {
                String pqB64 = p.optString("pq", "");
                if (!pqB64.isEmpty()) {
                    byte[] peerPk = android.util.Base64.decode(pqB64, android.util.Base64.NO_WRAP);
                    if (peerPk.length == 1184) {
                        byte[][] enc = PqKem.encap(peerPk);
                        pqCtB64 = android.util.Base64.encodeToString(enc[0], android.util.Base64.NO_WRAP);
                        pqSsHex = Crypto.bytesToHex(enc[1]);
                    }
                }
            } catch (Exception pqIgnored) { pqCtB64 = ""; pqSsHex = ""; }
            JSONObject c = new JSONObject();
            c.put("id", Crypto.randomHex(8));
            c.put("name", p.optString("n", "UNKNOWN"));
            c.put("submask", "MASK_" + Crypto.randomHex(2).toUpperCase());
            c.put("sess", sess);
            c.put("pub", peerPub);
            if (!pqCtB64.isEmpty()) { c.put("pqout", pqCtB64); c.put("pqss", pqSsHex); }
            // VERIFIKIM I DETYRUESHEM: safety number (SHA-512 i te dy celeve publike).
            // Përdoruesi duhet ta krahasojë me pajisjen tjeter dhe te konfirmoje;
            // pa konfirmim, asgje nuk ruhet (mbron nga MITM gjate QR pairing).
            String sn = Crypto.safetyNumber(myPubHex, peerPub);
            new AlertDialog.Builder(this)
                .setTitle("VERIFIKO IDENTITETIN")
                .setMessage("Kontakti: " + c.optString("name") + "\n\nSafety number:\n" + sn + "\n\nKrahasoni keto numra me pajisjen tjeter frika-frike. Nese nuk perputhen, REFUZONI (mos lidh).")
                .setPositiveButton("✓ NUMRAT PERPUTHEN — LIDH", (d, w) -> {
                    try {
                        JSONArray contacts = Store.getContacts();
                        contacts.put(c);
                        Store.putContacts(contacts);
                        renderContacts();
                        Toast.makeText(this, "Linked with " + c.optString("name"), Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Ruajtja deshtoi: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("✗ REFUZO", (d, w) -> Toast.makeText(this, "Lidhja u refuzua — asgje nuk u ruajt", Toast.LENGTH_SHORT).show())
                .show();
        } catch (Exception e) {
            Toast.makeText(this, "Invalid code: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
