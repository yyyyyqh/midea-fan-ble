package com.yingqihao.fanble;
import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.core.content.ContextCompat;
import java.util.ArrayDeque;
import java.util.UUID;
public class BleFan {
    private static final String TAG = "FanBle";
    public static final String MAC = "0A:63:99:93:E9:D9";
    private static final UUID SVC = UUID.fromString("0000ae3a-0000-1000-8000-00805f9b34fb");
    private static final UUID WRI = UUID.fromString("0000ae3b-0000-1000-8000-00805f9b34fb");
    private static final UUID NO1 = UUID.fromString("0000ae3c-0000-1000-8000-00805f9b34fb");
    private static final UUID NO2 = UUID.fromString("0000ae3d-0000-1000-8000-00805f9b34fb");
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    public interface Listener {
        void onLog(String msg);
        void onState(int[] st);
        void onConn(boolean ok);
        void onFrame(boolean tx, byte[] data);
    }
    private final Context ctx;
    private final Listener cb;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Handler wk = new Handler(Looper.getMainLooper());
    private final ArrayDeque<byte[]> queue = new ArrayDeque<>();
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic wch;
    private BluetoothLeScanner scanner;
    private boolean connected = false;
    private boolean writing = false;
    private int attempts = 0;
    public BleFan(Context c, Listener l) {
        this.ctx = c.getApplicationContext();
        this.cb = l;
    }
    private void log(String m) {
        Log.d(TAG, m);
        ui.post(() -> cb.onLog(m));
    }
    private boolean permOk() {
        if (Build.VERSION.SDK_INT >= 31) {
            return ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                    && ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    public void connect() {
        if (!permOk()) {
            log("缺少蓝牙权限");
            return;
        }
        BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        if (ad == null || !ad.isEnabled()) {
            log("蓝牙未开启");
            return;
        }
        attempts = 0;
        startScan();
    }
    private void startScan() {
        BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter ad = bm.getAdapter();
        scanner = ad.getBluetoothLeScanner();
        if (scanner == null) {
            log("扫描不可用");
            return;
        }
        attempts++;
        log("扫描中 " + attempts + "/3");
        ScanSettings s = new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
        scanner.startScan(null, s, scanCb);
        wk.postDelayed(() -> {
            if (!connected && scanner != null) {
                scanner.stopScan(scanCb);
                if (attempts < 3) {
                    wk.postDelayed(this::startScan, 1200);
                } else {
                    log("没找到风扇，确认通电并在附近");
                    ui.post(() -> cb.onConn(false));
                }
            }
        }, 9000);
    }
    private final ScanCallback scanCb = new ScanCallback() {
        @Override
        public void onScanResult(int type, ScanResult r) {
            BluetoothDevice d = r.getDevice();
            if (d == null || d.getAddress() == null || !d.getAddress().equalsIgnoreCase(MAC)) {
                return;
            }
            scanner.stopScan(this);
            log("发现设备，正在连接");
            gatt = d.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE);
        }
        @Override
        public void onScanFailed(int code) {
            log("扫描失败 code=" + code);
        }
    };
    private final BluetoothGattCallback gattCb = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                connected = true;
                log("已连接，发现服务");
                wk.postDelayed(() -> {
                    if (gatt != null) {
                        gatt.discoverServices();
                    }
                }, 400);
            } else {
                connected = false;
                writing = false;
                queue.clear();
                ui.post(() -> cb.onConn(false));
                log("连接断开 status=" + status);
                if (gatt != null) {
                    gatt.close();
                    gatt = null;
                    wch = null;
                }
                if (attempts < 3) {
                    wk.postDelayed(BleFan.this::connect, 1500);
                }
            }
        }
        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
            try {
                Log.d(TAG, "services status=" + status);
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    log("服务发现失败 status=" + status);
                    return;
                }
                if (g.getService(SVC) == null) {
                    log("服务列表为空，重试发现");
                    wk.postDelayed(() -> {
                        if (gatt != null) {
                            gatt.discoverServices();
                        }
                    }, 800);
                    return;
                }
                wch = g.getService(SVC).getCharacteristic(WRI);
                ui.post(() -> cb.onConn(true));
                log("已连接 " + MAC);
                enable(g, NO1);
            } catch (Exception e) {
                Log.e(TAG, "discover err", e);
                log("服务处理异常: " + e);
            }
        }
        @Override
        public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            String u = d.getCharacteristic().getUuid().toString().substring(4, 8);
            Log.d(TAG, "cccd " + u + " status=" + status);
            if (u.equals("ae3c")) {
                enable(g, NO2);
            } else {
                log("已连接 " + MAC);
                wk.postDelayed(() -> send(Proto.query()), 300);
            }
        }
        private void enable(BluetoothGatt g, UUID u) {
            BluetoothGattCharacteristic ch = g.getService(SVC).getCharacteristic(u);
            if (ch == null) {
                return;
            }
            g.setCharacteristicNotification(ch, true);
            BluetoothGattDescriptor d = ch.getDescriptor(CCCD);
            if (d == null) {
                Log.d(TAG, "no cccd " + u);
                return;
            }
            boolean ok;
            if (Build.VERSION.SDK_INT >= 33) {
                ok = g.writeDescriptor(d, new byte[]{0x01, 0x00}) == android.bluetooth.BluetoothStatusCodes.SUCCESS;
            } else {
                d.setValue(new byte[]{0x01, 0x00});
                ok = g.writeDescriptor(d);
            }
            Log.d(TAG, "enable " + u.toString().substring(4, 8) + " ok=" + ok);
        }
        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch) {
            handle(ch.getValue());
        }
        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch, byte[] value) {
            Log.d(TAG, "notify " + value.length + " ch=" + ch.getUuid().toString().substring(4, 8));
            handle(value);
        }
        @Override
        public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic ch, int status) {
            writing = false;
            wk.postDelayed(BleFan.this::drain, 120);
        }
    };
    private void handle(byte[] raw) {
        if (raw == null) {
            return;
        }
        byte[] copy = raw.clone();
        ui.post(() -> cb.onFrame(false, copy));
        int[] st = Proto.parseState(raw);
        if (st != null) {
            ui.post(() -> cb.onState(st));
        }
    }
    public void send(byte[] f) {
        if (f == null) {
            return;
        }
        queue.add(f);
        drain();
    }
    private void drain() {
        if (writing || wch == null || gatt == null || !connected) {
            return;
        }
        byte[] f = queue.poll();
        if (f == null) {
            return;
        }
        writing = true;
        boolean ok;
        if (Build.VERSION.SDK_INT >= 33) {
            ok = gatt.writeCharacteristic(wch, f, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == android.bluetooth.BluetoothStatusCodes.SUCCESS;
        } else {
            wch.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
            wch.setValue(f);
            ok = gatt.writeCharacteristic(wch);
        }
        Log.d(TAG, "write len=" + f.length + " ok=" + ok + " left=" + queue.size());
        final boolean sent = ok;
        if (ok) {
            byte[] copy = f.clone();
            ui.post(() -> cb.onFrame(true, copy));
        }
        wk.postDelayed(() -> {
            if (!sent) {
                writing = false;
            }
            drain();
        }, 400);
        wk.postDelayed(() -> {
            writing = false;
            drain();
        }, 1500);
    }
    public void query() {
        send(Proto.query());
    }
    public boolean isConnected() {
        return connected;
    }
    public void close() {
        queue.clear();
        if (gatt != null) {
            gatt.disconnect();
            gatt.close();
            gatt = null;
        }
        connected = false;
        wch = null;
    }
}
