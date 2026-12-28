# CODE MORS

**English** | [Shqip](#shqip)

![CODE MORS logo](artifacts/code-mors-logo-light-clean.png)

> Secure chat with no phone number, no email, no server identity — your public key **is** your identity.
> Messages burn. Keys live in memory where possible. Nothing is stored on a server by design.

CODE MORS is an **Android-first end-to-end encrypted messenger** built around one idea:
you should be able to talk to a specific person, on a specific device, without giving
any platform your name, phone number, address book, or message history.

It is not a social app. There are no accounts, no phone numbers, no usernames to
register, and no cloud copy of your conversations. Pairing happens face-to-face by QR
code, messages are encrypted on your device before they leave it, and the chat
disappears from disk when you close it.

Inside the app everything uses the CODE MORS colors only — Signal blue (`#3A67FF`) on
white (`#ffffff`). There is no green and no dark background anywhere in the UI. Burn
options are marked with 🔥 (read-once, 10s, 30s, 60s, 120s).

---

## What CODE MORS represents

- **Identity = a keypair, not a SIM card.** Your "ghost" identity is a local keypair.
  Contacts are keyed by their public key, never by phone number, email, IP, or MAC.
- **No middleman owns the conversation.** A relay (when used) only forwards ciphertext
  and cannot read it. When there is no internet, communication falls back to a local
  mesh (Wi-Fi / Bluetooth LE discovery) instead of failing silently.
- **Ephemeral by default.** Chat messages and session/chain keys are kept in memory —
  never written to disk. Closing a chat wipes its messages, keys, and queued mesh frames.
- **Self-destructing messages (🔥 burn).** Every message can carry a burn timer —
  read-once, or 10s / 30s / 60s / 120s. Burning runs in the background, even if the
  chat is paused or closed, and the 🔥 options are marked with fire throughout the UI.
- **Post-quantum ready pairing.** QR pairing can carry an ML-KEM-768 public key so the
  session root is rekeyed with a post-quantum shared secret. If either side lacks PQ,
  the classic ECDH path still works — compatibility is never broken for the sake of PQ.
- **Honest limits.** CODE MORS does not claim magic. A compromised operating system, a
  rooted device, or a global timing-correlation attacker are real threats. The app
  documents its limits instead of hiding them.

---

## Core (the untouched classic protocol)

The classic crypto core is intentionally **unchanged** by every hardening layer below.
Additions are opt-in modules around it, never silent replacements.

| Module | Role |
|---|---|
| `Crypto.java` | Classic core: ECDH session derivation, safety numbers, PBKDF2, chain/ratchet helpers, AES-GCM helpers. |
| `Store.java` | Storage sealed with Android Keystore AES-256-GCM (`cm_native_master`). Long-term identity stays sealed; chat/session material does not persist (see below). |
| `MainActivity.java` | Contacts, identity, mandatory PIN gate (biometric-first when enabled), QR scan + safety-number confirmation, all settings buttons. |
| `ChatActivity.java` | In-memory chat, background burn timers (max 120s), authenticated mesh listener, wipe-on-close, PQ upgrade send/receive. |
| `QrActivity.java` | Shows **my QR**: ghost + ECDH public key + PQ public key + Ed25519 signature. |
| `MtPin.java` / `Duress.java` | PIN stored as a PBKDF2-SHA512 hash (600,000 iterations, constant-time comparison). New PINs are 6–12 digits. A Panic/Duress PIN triggers a full wipe and is checked **before** the normal PIN. Five failed attempts trigger a panic wipe. |
| `MtMesh.java` | Wi-Fi P2P readiness + LAN TCP send/listen (ciphertext only) + in-memory store-and-forward outbox for no-internet periods. |
| `MeshId.java` / `MeshFrame.java` / `MeshRouter.java` | Hybrid mesh core: publicId = SHA-256(pubkey), ephemeral rotating HMAC tags (900s window), `CM1` wire frames with TTL/hop limit, dedup cache, in-memory router with random delay. Identity is never IP/MAC. |
| `MtHybridMesh.java` | Android facade: MESH / BOUNCE / INTERNET modes only (no IP/MAC shown in UI), optional Orbot SOCKS leg, authenticated frame acceptance. |
| `MlKem768.java` / `PqKem.java` | Pure-Java ML-KEM-768 (public key 1,184 bytes, ciphertext 1,088 bytes, shared secret 32 bytes) plus the HKDF-based `pqRekey`. The encapsulate/decapsulate round-trip was verified on desktop. **Honest note:** this implementation uses straightforward arithmetic without NTT and is **not bit-compatible with FIPS 203** — it does not claim to be. |
| `GhostNoise.java` | Cover-traffic noise on a cancellable background executor. |

### Classic pairing flow

1. You set **your own PIN** on first run (6+ digits). There is no shared/default PIN — that would be a public key.
2. Open **my QR** and show it to your contact (or scan theirs).
3. Scan the peer QR. The app shows a **safety number** derived from both public keys.
4. Nothing is saved until you confirm the numbers match on both devices.
5. If the QR is signed (Ed25519), the signature is verified first; an invalid signature rejects pairing. A missing signature falls back to the classic path.
6. If the peer QR carries a PQ public key, the scanner encapsulates to that key and sends the ciphertext as the first encrypted `{"type":"pq"}` message. Both sides then rekey the classic session root with the shared PQ secret.

---

## Hardening layers (additive, opt-in)

These modules were added **without changing the classic core**. Each is demonstrated
from the app (`LAYER TEST`, `TOR / OFFLINE`, `PFS + PINNING`, `BLE MESH` buttons).

| Layer | Inspiration | What it does |
|---|---|---|
| `Hardening.java` | — | EMCON (Wi-Fi off; honestly falls back where Android 10+ blocks it), StrongBox status, dead-man switch (OFF/5/15/30 min/1h/24h → panic wipe), optional biometric unlock with PIN fallback, clipboard clear on pause, activities excluded from Recents. |
| `DhRatchet.java` | Signal Double Ratchet | DH ratchet root/chain steps, header encryption, optional PQ rekey per DH step. |
| `QrSign.java` | Session-style | Ed25519 signature over ghost + ECDH pub + PQ pub inside the QR. |
| `NoiseMesh.java` | WireGuard-style | Cookie anti-DoS + PSK transport keys in front of the mesh listener. |
| `BleMesh.java` | Briar-style | Bluetooth LE discovery/readiness; main transport stays Wi-Fi/mesh. |
| `XChaCha.java` | libsodium-style | Pure-Java XChaCha20-Poly1305, opt-in "v2". Does **not** replace AES-GCM. |
| `PfsSession.java` | Threema Ibex-style | Ephemeral PFS sessions: initiator/responder derive the same chain key, rotation on new peer key, optional PQ shared secret per DH step. |
| `TorOnion.java` | Cwtch-style | Onion v3 address derived from the Ed25519 public key + **Start Offline** preference (no internet/listener, local mesh only). Honest limit: without Orbot/Tor present, the onion is an address, not a transport. |
| `SecurePinning.java` | Threema-style | Secure-delete (random/zero overwrite + fsync + delete), SHA-256 certificate fingerprint, constant-time pin match. Empty pin = classic TLS fallback. |
| `GrapheneTools.java` | GrapheneOS | Detects/opens official Graphene apps (Camera, Auditor, PDF Viewer, Vanadium, Apps, Info, Orbot) or links their official pages. Graphene APKs are **never bundled** into CODE MORS. |
| `AntiSpyScan.java`, `DevicePosture.java`, `DeepGuard.java`, `SysScan.java`, `PrmGuard/Check/Policy.java`, `SpyDatabase.java`, `DeniableStore.java` | — | On-device posture/anti-spy signals (patch age, lockscreen, emulator/root traces, debuggable). **Signals, not proof** — a clean scan never proves a device is clean. |

### Security fixes applied

- PBKDF2 raised to 600k iterations; constant-time PIN and token comparisons.
- Relay/mesh tokens travel **in headers only** (`x-push-token`, `x-pull-token`), never in URLs.
- Mesh listener is authenticated (pairing tag + dedup + destination check), size-capped (64 KB), and bound to a fixed port.
- The relay supports optional TLS (`RELAY_TLS_CERT` / `RELAY_TLS_KEY`), request-body limits, and rate limiting. Oversized or malformed payloads are rejected, and the server keeps running.
- `QUERY_ALL_PACKAGES` removed; app detection uses an explicit `<queries>` package list.
- QR pairing requires explicit safety-number confirmation before anything is saved.
- `FLAG_SECURE` + background dim on pause (`onPause` alpha) in main/chat/QR activities.

### What is never stored

- Chat messages: memory only. Closing a chat wipes messages, session keys, chain keys, mesh outbox, and hybrid-mesh state.
- Communication/session keys: stripped from disk (`Store.stripSessionKeys`); pending PQ secrets are removed the same way.
- The long-term identity keypair remains sealed in the Android Keystore — it is required for pairing and reconnection. This is the one deliberate exception to "no keys anywhere", and CODE MORS states it openly.

---

## Repository layout

| Path | Contents |
|---|---|
| `android-native/` | The Android app (Java, no Kotlin). Build with `./gradlew assembleDebug` (Android SDK required). |
| `relay/` | Node relay: ciphertext-only store-and-forward, headers-only tokens, optional TLS. |
| `cm-protocol.js` | Shared protocol/crypto reference used by the web builds and tests. |
| `mors-app.html`, `chat-app.html`, `index.html` | Web builds / reference flows (including the JS PQ pairing flow). |
| `mesh/` | Node mesh node reference. |
| `test-*.js` | Node test suites (hybrid, sentinel, pairing, app-flow, PQ, threshold, hardlava, mors). |
| `test-stress-security.js` | Stress/fuzz suite: tamper, replay, fuzz tokens, size limits, malformed blobs, burst load. |
| `artifacts/` | Desktop Java harnesses (`KemTest`, `LayerTest`, `AdvancedTest2`) and logo masters. |

## Build & test

```bash
# Node suites (no Android SDK needed)
npm run test:all            # 80/80 expected
node test-stress-security.js  # 11/11 expected

# Android (requires Android SDK)
cd android-native && ./gradlew assembleDebug

# Desktop Java harnesses (pure-Java modules only)
javac -d out android-native/app/src/main/java/com/codemors/nativeapp/Crypto.java \
  android-native/app/src/main/java/com/codemors/nativeapp/MlKem768.java \
  android-native/app/src/main/java/com/codemors/nativeapp/PqKem.java artifacts/KemTest.java
java -cp out KemTest        # 20/20 expected
```

> **Honest status:** The Node suites, the stress suite, and the pure-Java desktop harnesses
> (KemTest 20/20, LayerTest 8/8, AdvancedTest2 6/6) all pass. The Android build has **not**
> been compiled in the development workspace (no Android SDK there). Run
> `./gradlew assembleDebug` with an SDK installed, and test QR pairing, PQ, BLE, and Tor on
> two real devices before treating those paths as device-verified.

---

<a id="shqip"></a>
# SHQIP

**English** | **Shqip**

![Logoja CODE MORS](artifacts/code-mors-logo-light-clean.png)

> Bisedë e sigurt pa numër telefoni, pa email, pa identitet serveri — çelësi publik është identiteti yt.
> Mesazhet digjen. Çelësat jetojnë në memorie sa të jetë e mundur. Asgjë nuk ruhet në server, me dizajn.

CODE MORS është një **aplikacion Android i mesazheve me enkriptim nga fundi në fund**,
i ndërtuar rreth një ideje të vetme: të mund të bisedosh me një person konkret, në një
pajisje konkrete, pa i dhënë asnjë platforme emrin, numrin, librin e adresave apo
historinë e bisedave.

Nuk është rrjet social. Nuk ka llogari, nuk ka numra telefoni, nuk ka emra përdoruesi për
t'u regjistruar dhe nuk ka kopje në cloud të bisedave. Çiftëzimi bëhet ballë për ballë
me kod QR, mesazhet enkriptohen në pajisjen tënde para se të dalin prej saj, dhe biseda
zhduket nga disku kur e mbyll.

---

## Çfarë përfaqëson CODE MORS

- **Identiteti = një çift çelësash, jo një kartë SIM.** Identiteti yt "ghost" është një çift lokal çelësash. Kontaktet identifikohen me çelësin publik, kurrë me telefon, email, IP ose MAC.
- **Asnjë ndërmjetës nuk e zotëron bisedën.** Një relay (kur përdoret) vetëm përcjell ciphertext dhe nuk mund ta lexojë. Kur nuk ka internet, komunikimi bie në mesh lokal (Wi-Fi / zbulim BLE) në vend që të dështojë në heshtje.
- **Efemere si parazgjedhje.** Mesazhet e bisedës dhe çelësat e sesionit/zhinxherit mbahen në memorie, jo në disk. Mbyllja e bisedës fshin mesazhet, çelësat dhe kornizat e radhës në mesh.
- **Mesazhe vetë-shkatërruese.** Çdo mesazh mund të ketë një kohë djegieje — një herë leximi, ose 10s / 30s / 60s / 120s. Djegia punon në sfond, edhe kur biseda është në pauzë ose e mbyllur.
- **Çiftëzim i gatshëm për post-kuantik.** QR-ja e çiftëzimit mund të mbajë një çelës publik ML-KEM-768, në mënyrë që rrënja e sesionit të ri-çelësohet me një sekret të përbashkët post-kuantik. Nëse njëra palë nuk ka PQ, rruga klasike ECDH funksionon njësoj — përputhshmëria nuk thyhet kurrë për hir të PQ-së.
- **Kufij të sinqertë.** CODE MORS nuk pretendon magji. Një sistem operativ i komprometuar, një pajisje me root, ose një sulmues global me korrelacion kohe janë kërcënime reale; aplikacioni i dokumenton kufijtë në vend që t'i fshehë.

---

## Bërthama (protokolli klasik i paprekur)

Bërthama klasike e kriptos **qëllimisht nuk ndryshohet** nga asnjë shtresë hardening-u poshtë. Shtesat janë module opt-in rreth saj, kurrë zëvendësime në heshtje.

| Moduli | Roli |
|---|---|
| `Crypto.java` | Bërthama klasike: derivim sesioni ECDH, numra sigurie, PBKDF2, ndihmues zhinxhir/ratchet, ndihmues AES-GCM. |
| `Store.java` | Ruajtje e vulosur me Android Keystore AES-256-GCM (`cm_native_master`). Identiteti afatgjatë mbetet i vulosur; materiali i bisedës/sesionit nuk qëndron në disk (shih poshtë). |
| `MainActivity.java` | Kontakte, identitet, portë PIN e detyrueshme (biometria e para kur është aktivizuar), skanim QR + konfirmim numri sigurie, të gjithë butonat e cilësimeve. |
| `ChatActivity.java` | Bisedë në memorie, kohë djegieje në sfond (maks 120s), listener mesh i autentikuar, fshirje në mbyllje, dërgim/marrje e upgrade PQ. |
| `QrActivity.java` | Tregon **QR-në time**: ghost + çelës publik ECDH + çelës publik PQ + nënshkrim Ed25519. |
| `MtPin.java` / `Duress.java` | PIN-i si hash PBKDF2-SHA512 (600k iteracione, krahasim constant-time). PIN-et e reja janë 6–12 shifra; PIN-i Panic/Duress bën fshirje të plotë dhe kontrollohet **para** PIN-it normal. 5 përpjekje të gabuara = panic wipe. |
| `MtMesh.java` | Gatishmëria Wi-Fi P2P + dërgim/listener TCP në LAN (vetëm ciphertext) + outbox në memorie store-and-forward për periudha pa internet. |
| `MeshId.java` / `MeshFrame.java` / `MeshRouter.java` | Bërthama mesh hibride: publicId = SHA-256(pubkey), etiketa HMAC efemere rrotulluese (dritare 900s), korniza `CM1` me TTL/kufi hop-esh, cache dedup, router në memorie me vonesë të rastësishme. Identiteti nuk është kurrë IP/MAC. |
| `MtHybridMesh.java` | Fasada Android: vetëm mënyra MESH / BOUNCE / INTERNET (nuk shfaqet IP/MAC në UI), këmbë opsionale SOCKS e Orbot-it, pranim i autentikuar i kornizave. |
| `MlKem768.java` / `PqKem.java` | ML-KEM-768 pure-Java (pk 1184 B, ct 1088 B, ss 32 B) + `pqRekey` me HKDF. Roundtrip encap/decap i verifikuar në desktop. **Shënim i sinqertë:** ky implementim përdor aritmetikë naive pa NTT dhe **nuk është bit-kompatibel me FIPS 203** — nuk e pretendon këtë. |
| `GhostNoise.java` | Zhurmë mbuluese (cover traffic) në një executor sfondi të anulueshëm. |

### Rrjedha klasike e çiftëzimit

1. Vendos **PIN-in tënd** në herën e parë (6+ shifra). Nuk ka PIN të përbashkët/parazgjedhje — ai do të ishte një çelës publik.
2. Hap **QR-në time** dhe tregoja kontaktit (ose skano të tijën).
3. Skano QR-në e palës tjetër. Aplikacioni tregon një **numër sigurie** të derivuar nga të dy çelësat publikë.
4. Asgjë nuk ruhet derisa të konfirmosh që numrat përputhen në të dy pajisjet.
5. Nëse QR-ja është e nënshkruar (Ed25519), nënshkrimi verifikohet së pari; nënshkrimi i pavlefshëm refuzon çiftëzimin. Mungesa e nënshkrimit bie në rrugën klasike.
6. Nëse QR-ja e palës mbart një çelës PQ, skanuesi bën encaps tek ai dhe dërgon ciphertext-in si mesazhin e parë të enkriptuar `{"type":"pq"}`; të dy palët ri-çelësojnë rrënjën klasike me sekretin e përbashkët PQ.

---

## Shtresat e hardening-ut (shtesë, opt-in)

Këto module u shtuan **pa ndryshuar bërthamën klasike**. Secila demonstrohet nga aplikacioni (butonat `LAYER TEST`, `TOR / OFFLINE`, `PFS + PINNING`, `BLE MESH`).

| Shtresa | Frymëzim | Çfarë bën |
|---|---|---|
| `Hardening.java` | — | EMCON (fikja e Wi-Fi-t; sinqerisht kthehet prapa ku Android 10+ e bllokon), statusi StrongBox, dead-man switch (OFF/5/15/30 min/1 orë/24 orë → panic wipe), zhbllokim biometrik opsional me PIN si fallback, pastrimi i clipboard-it në pauzë, aktivitete jashtë Recents. |
| `DhRatchet.java` | Signal Double Ratchet | Hapa root/chain të DH ratchet-it, enkriptim header-i, ri-çelësim PQ opsional në çdo hap DH. |
| `QrSign.java` | Session-style | Nënshkrim Ed25519 mbi ghost + pub ECDH + pub PQ brenda QR-së. |
| `NoiseMesh.java` | WireGuard-style | Cookie anti-DoS + çelësa transporti me PSK para listener-it mesh. |
| `BleMesh.java` | Briar-style | Zbulim/gatishmëri Bluetooth LE; transporti kryesor mbetet Wi-Fi/mesh. |
| `XChaCha.java` | libsodium-style | XChaCha20-Poly1305 pure-Java, opt-in "v2". **Nuk** zëvendëson AES-GCM-në. |
| `PfsSession.java` | Threema Ibex-style | Sesione PFS efemere: iniciatori/responder-i nxjerrin të njëjtin chain key, rotacion kur vjen çelës i ri nga pala, sekret i përbashkët PQ opsional në çdo hap DH. |
| `TorOnion.java` | Cwtch-style | Adresë onion v3 e derivuar nga çelësi publik Ed25519 + preferenca **Start Offline** (pa internet/listener, vetëm mesh lokal). Kufiri i sinqertë: pa Orbot/Tor të pranishëm, onion-i është adresë, jo transport. |
| `SecurePinning.java` | Threema-style | Secure-delete (mbishkrim random/zero + fsync + delete), fingerprint SHA-256 i certifikatës, përputhje pin constant-time. Pin bosh = fallback klasik TLS. |
| `GrapheneTools.java` | GrapheneOS | Zbulon/hap aplikacionet zyrtare Graphene (Camera, Auditor, PDF Viewer, Vanadium, Apps, Info, Orbot) ose lidhet me faqet e tyre zyrtare. APK-të Graphene **kurrë nuk paketohen** brenda CODE MORS. |
| `AntiSpyScan.java`, `DevicePosture.java`, `DeepGuard.java`, `SysScan.java`, `PrmGuard/Check/Policy.java`, `SpyDatabase.java`, `DeniableStore.java` | — | Sinjale posture/anti-spy në pajisje (mosha e patch-it, lockscreen, gjurmë emulatori/root-i, debuggable). **Sinjale, jo prova** — një skanim i pastër kurrë nuk provon se pajisja është e pastër. |

### Rregullime sigurie të aplikuara

- PBKDF2 u ngrit në 600k iteracione; krahasime constant-time për PIN-in dhe token-at.
- Token-at e relay-it/mesh-it udhëtojnë **vetëm në header** (`x-push-token`, `x-pull-token`), kurrë në URL.
- Listener-i mesh është i autentikuar (etiketa çiftëzimi + dedup + kontroll destinacioni), me kufi madhësie (64 KB) dhe në port fiks.
- Relay-i mbështet TLS opsional (`RELAY_TLS_CERT` / `RELAY_TLS_KEY`), kufij trupi dhe rate limiting. Payload-et e mëdha/jo të rregullta refuzohen dhe serveri mbijeton.
- `QUERY_ALL_PACKAGES` u hoq; zbulimi i aplikacioneve përdor listë eksplicite `<queries>`.
- Çiftëzimi me QR kërkon konfirmim eksplicit të numrit të sigurisë para se të ruhet diçka.
- `FLAG_SECURE` + zbehja në sfond në pauzë (`onPause` alpha) në aktivitetet kryesore/bisedë/QR.

### Çfarë nuk ruhet kurrë

- Mesazhet e bisedës: vetëm në memorie. Mbyllja e bisedës fshin mesazhet, çelësat e sesionit, çelësat e zhinxherit, outbox-in mesh dhe gjendjen hybrid-mesh.
- Çelësat e komunikimit/sesionit: hiqen nga disku (`Store.stripSessionKeys`); sekretet PQ në pritje hiqen njësoj.
- Çifti i identitetit afatgjatë mbetet i vulosur në Android Keystore — kërkohet për çiftëzim/rikthim. Ky është përjashtimi i vetëm i qëllimshëm nga "asnjë çelës askund", dhe CODE MORS e thotë hapur.

---

## Struktura e repos

| Rruga | Përmbajtja |
|---|---|
| `android-native/` | Aplikacioni Android (Java, pa Kotlin). Ndërto me `./gradlew assembleDebug` (kërkon Android SDK). |
| `relay/` | Relay Node: store-and-forward vetëm ciphertext, token-e vetëm në header, TLS opsional. |
| `cm-protocol.js` | Protokolli/referenca e kriptos së përdorur nga build-et web dhe testet. |
| `mors-app.html`, `chat-app.html`, `index.html` | Build-e web / rrjedha reference (duke përfshirë rrjedhën JS të çiftëzimit PQ). |
| `mesh/` | Referenca e nyjes mesh në Node. |
| `test-*.js` | Suitat e testeve Node (hybrid, sentinel, pairing, app-flow, PQ, threshold, hardlava, mors). |
| `test-stress-security.js` | Suita stres/fuzz: tamper, replay, token-e fuzz, kufij madhësie, blob-e jo të rregullta, ngarkesë burst. |
| `artifacts/` | Harness-e Java desktop (`KemTest`, `LayerTest`, `AdvancedTest2`) dhe master-at e logos. |

## Build & test

```bash
# Suitat Node (pa Android SDK)
npm run test:all            # pritet 80/80
node test-stress-security.js  # pritet 11/11

# Android (kërkon Android SDK)
cd android-native && ./gradlew assembleDebug

# Harness-e Java desktop (vetëm modulët pure-Java)
javac -d out android-native/app/src/main/java/com/codemors/nativeapp/Crypto.java \
  android-native/app/src/main/java/com/codemors/nativeapp/MlKem768.java \
  android-native/app/src/main/java/com/codemors/nativeapp/PqKem.java artifacts/KemTest.java
java -cp out KemTest        # pritet 20/20
```

> **Statusi i sinqertë:** suit-at Node, suita e stresit dhe harness-et desktop pure-Java
> (KemTest 20/20, LayerTest 8/8, AdvancedTest2 6/6) kalojnë. Build-i Android **nuk** është
> kompiluar në workspace-in e zhvillimit (nuk ka Android SDK atje) — ekzekuto
> `./gradlew assembleDebug` me një SDK dhe testo çiftëzimin QR, PQ, BLE dhe Tor në dy
> pajisje reale para se t'i konsiderosh ato rrugë të verifikuara në pajisje.