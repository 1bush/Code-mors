package com.codemors.nativeapp;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.os.Build;
import java.util.ArrayList;
import java.util.List;

/** (4) BLUETOOTH LE HYRES (nga Briar model) - zbulim + readiness, pa ndryshuar bërthamën.
 *  - discover(): ESHTE vetëm zbulim BLE (pa lidhje aktive - lidhja behet nga transporti ekzistues).
 *  - BLE scan kerkon runtime permission (BLUETOOTH_SCAN ne API31+, ACCESS_FINE_LOCATION me poshtë).
 *  - Nuk pretendohet mbulesë e plotë si Briar pa test në pajisje.
 */
public final class BleMesh {
    private BleMesh() {}

    private static BluetoothAdapter adapter(Context ctx) {
        try {
            BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
            return bm != null ? bm.getAdapter() : null;
        } catch (Exception e) { return null; }
    }
    public static boolean bleAvailable(Context ctx) {
        try {
            BluetoothAdapter a = adapter(ctx);
            if (a == null) return false;
            return ctx.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH_LE);
        } catch (Exception e) { return false; }
    }
    public static boolean bleOn(Context ctx) {
        BluetoothAdapter a = adapter(ctx);
        return a != null && a.isEnabled();
    }
    /** Lista e pajisjeve BLE të zbuluara gjatë timeoutMs (sinqerisht: varet nga lejet runtime). */
    public static List<String> discover(Context ctx, long timeoutMs) {
        List<String> out = new ArrayList<>();
        BluetoothAdapter a = adapter(ctx);
        if (a == null) { out.add("BLE: adapter mungon"); return out; }
        if (!a.isEnabled()) { out.add("BLE: i fikur - ndezi Bluetooth"); return out; }
        if (!bleAvailable(ctx)) { out.add("BLE: nuk mbështetet në këtë pajisje"); return out; }
        try {
            final List<String> found = java.util.Collections.synchronizedList(new ArrayList<>());
            android.bluetooth.le.BluetoothLeScanner sc = a.getBluetoothLeScanner();
            if (sc == null) { out.add("BLE: scanner mungon"); return out; }
            android.bluetooth.le.ScanCallback cb = new android.bluetooth.le.ScanCallback() {
                @Override public void onScanResult(int type, android.bluetooth.le.ScanResult r) {
                    try {
                        BluetoothDevice d = r.getDevice();
                        String item = "BLE " + d.getAddress() + " rssi=" + r.getRssi();
                        if (!found.contains(item)) found.add(item);
                    } catch (Exception ignored) {}
                }
            };
            sc.startScan(cb);
            try { Thread.sleep(Math.max(500L, Math.min(timeoutMs, 10000L))); } catch (InterruptedException ignored) {}
            try { sc.stopScan(cb); } catch (Exception ignored) {}
            if (found.isEmpty()) out.add("BLE: asnje pajisje (kontrollo lejet/location)");
            else out.addAll(found);
        } catch (SecurityException se) {
            out.add("BLE: leje e refuzuar (BLUETOOTH_SCAN/location)");
        } catch (Exception e) {
            out.add("BLE: gabim: " + e.getMessage());
        }
        return out;
    }
}
