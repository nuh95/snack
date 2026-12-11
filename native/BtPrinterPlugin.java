package com.snack.pesanan;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.Build;
import android.util.Base64;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.io.OutputStream;
import java.util.Set;
import java.util.UUID;

@CapacitorPlugin(
    name = "BtPrinter",
    permissions = { @Permission(alias = "bt", strings = { "android.permission.BLUETOOTH_CONNECT" }) }
)
public class BtPrinterPlugin extends Plugin {
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private boolean needPerm() {
        return Build.VERSION.SDK_INT >= 31 && getPermissionState("bt") != PermissionState.GRANTED;
    }

    @PluginMethod
    public void list(PluginCall call) {
        if (needPerm()) {
            requestPermissionForAlias("bt", call, "listPerm");
            return;
        }
        doList(call);
    }

    @PermissionCallback
    private void listPerm(PluginCall call) {
        if (needPerm()) {
            call.reject("Izin Bluetooth ditolak. Izinkan 'Perangkat sekitar' untuk aplikasi ini.");
            return;
        }
        doList(call);
    }

    @SuppressLint("MissingPermission")
    private void doList(PluginCall call) {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null) {
            call.reject("Perangkat ini tidak punya Bluetooth.");
            return;
        }
        if (!a.isEnabled()) {
            call.reject("Bluetooth belum aktif. Nyalakan Bluetooth dulu.");
            return;
        }
        JSArray arr = new JSArray();
        Set<BluetoothDevice> bonded = a.getBondedDevices();
        if (bonded != null) {
            for (BluetoothDevice d : bonded) {
                JSObject o = new JSObject();
                o.put("name", d.getName() == null ? "" : d.getName());
                o.put("address", d.getAddress());
                arr.put(o);
            }
        }
        JSObject r = new JSObject();
        r.put("devices", arr);
        call.resolve(r);
    }

    @PluginMethod
    public void print(PluginCall call) {
        if (needPerm()) {
            requestPermissionForAlias("bt", call, "printPerm");
            return;
        }
        doPrint(call);
    }

    @PermissionCallback
    private void printPerm(PluginCall call) {
        if (needPerm()) {
            call.reject("Izin Bluetooth ditolak. Izinkan 'Perangkat sekitar' untuk aplikasi ini.");
            return;
        }
        doPrint(call);
    }

    @SuppressLint("MissingPermission")
    private void doPrint(final PluginCall call) {
        final String addr = call.getString("address");
        final String data = call.getString("data");
        if (addr == null || data == null) {
            call.reject("Data cetak tidak lengkap.");
            return;
        }
        new Thread(() -> {
            BluetoothSocket s = null;
            try {
                BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
                if (a == null || !a.isEnabled()) {
                    call.reject("Bluetooth belum aktif. Nyalakan Bluetooth dulu.");
                    return;
                }
                a.cancelDiscovery();
                BluetoothDevice d = a.getRemoteDevice(addr);
                s = d.createRfcommSocketToServiceRecord(SPP);
                s.connect();
                OutputStream o = s.getOutputStream();
                byte[] b = Base64.decode(data, Base64.DEFAULT);
                int off = 0;
                while (off < b.length) {
                    int n = Math.min(512, b.length - off);
                    o.write(b, off, n);
                    o.flush();
                    off += n;
                    Thread.sleep(30);
                }
                Thread.sleep(600);
                call.resolve();
            } catch (Exception e) {
                call.reject("Gagal terhubung ke printer. Pastikan printer menyala dan dekat. (" + e.getMessage() + ")");
            } finally {
                try {
                    if (s != null) s.close();
                } catch (Exception ignored) {}
            }
        }).start();
    }
}
