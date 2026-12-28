package com.codemors.nativeapp;

import java.util.ArrayList;
import java.util.List;

/** CODE MORS - Hybrid IP Mesh: MeshRouter.
 *  Store-and-forward i përkohshëm, vetëm ne memorie: mesazhet vendosen ne
 *  radhe me destinacion = publicId (jo adrese rrjeti) dhe dorezohen kur nje
 *  kanal (BLE/Wi-Fi Direct/TCP LAN/relay) behet gati. Asnje ruajtje ne disk,
 *  asnje server. TTL per frame perdoret kunder flood-it. Pure-Java. */
public final class MeshRouter {
    private final List<MeshFrame.Frame> queue = new ArrayList<>();
    private final List<Pending> pending = new ArrayList<>();
    private int maxPerDst = 64;

    private static class Pending {
        MeshFrame.Frame frame;
        long dueAtMs; // vonese e rastesishme anti-korrelacion (ms)
    }

    /** Vendos ne radhe me vonese te rastesishme 0..maxJitterMs (perzgjidhet nga thirrësi). */
    public synchronized void offer(MeshFrame.Frame f, long maxJitterMs, java.util.Random rnd) {
        if (f == null || f.dstPublicId == null || f.dstPublicId.isEmpty()) return;
        Pending p = new Pending();
        p.frame = f;
        long j = maxJitterMs > 0 ? (rnd != null ? rnd.nextLong(maxJitterMs + 1) : 0L) : 0L;
        p.dueAtMs = System.currentTimeMillis() + Math.max(0L, j);
        synchronized (pending) { pending.add(p); trimPendingLocked(); }
    }

    /** Merr te gjitha frame-t e gatëshme per nje destinacion (publicId). */
    public synchronized List<MeshFrame.Frame> takeReady(String dstPublicId, long nowMs) {
        List<MeshFrame.Frame> out = new ArrayList<>();
        synchronized (pending) {
            for (int i = pending.size() - 1; i >= 0; i--) {
                Pending p = pending.get(i);
                if (p.dueAtMs <= nowMs && dstPublicId != null && dstPublicId.equals(p.frame.dstPublicId)) {
                    out.add(p.frame); pending.remove(i);
                }
            }
        }
        return out;
    }

    /** Per destinacionet pa kanal: perdoret per bounce (gateway merr gjithcka). */
    public synchronized List<MeshFrame.Frame> takeAllReady(long nowMs) {
        List<MeshFrame.Frame> out = new ArrayList<>();
        synchronized (pending) {
            for (int i = pending.size() - 1; i >= 0; i--) {
                Pending p = pending.get(i);
                if (p.dueAtMs <= nowMs) { out.add(p.frame); pending.remove(i); }
            }
        }
        return out;
    }

    public synchronized void setMaxPerDst(int n) { if (n > 0) this.maxPerDst = n; }

    public synchronized int size() { synchronized (pending) { return pending.size(); } }

    public synchronized void clear() { synchronized (pending) { queue.clear(); pending.clear(); } }

    private void trimPendingLocked() {
        // Kufi i butë per destinacion: heq me te vjetrat kur tejkalohet.
        java.util.Map<String,Integer> cnt = new java.util.HashMap<>();
        java.util.Iterator<Pending> it = pending.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            Integer c = cnt.get(p.frame.dstPublicId);
            int n = (c == null ? 0 : c) + 1;
            cnt.put(p.frame.dstPublicId, n);
            if (n > maxPerDst) it.remove();
        }
    }
}
