package com.example.airpodsforandroid;

import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.util.Log;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public class BleScanService extends Service {
    private static final String TAG = "BleScanService";
    public static final String ACTION_BATTERY_UPDATED = "com.example.airpodsforandroid.ACTION_BATTERY_UPDATED";
    public static final String EXTRA_BATTERY_DATA = "extra_battery_data";

    private static final UUID BATTERY_SERVICE = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb");
    private static final UUID BATTERY_LEVEL = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb");

    private BluetoothAdapter adapter;
    private BluetoothLeScanner scanner;
    private BluetoothGatt gatt;
    private boolean gattInProgress = false;
    private BatteryData current = new BatteryData();
    private PreferenceStore prefs;
    private String targetAddress = "";
    private BluetoothProfile a2dpProxy;
    private BluetoothProfile headsetProxy;
    private AudioManager audioManager;
    private final AudioDeviceCallback audioDeviceCallback = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
            updateFromAudioDevices();
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
            updateFromAudioDevices();
        }
    };

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            if (result == null || result.getDevice() == null) {
                return;
            }
            BluetoothDevice device = result.getDevice();
            if (!isBondedAudioDevice(device)) {
                return;
            }
            Log.d(TAG, "Scan result: " + device.getAddress() + " name=" + device.getName());

            ScanRecord record = result.getScanRecord();
            String name = device.getName();
            if (!AirPodsParser.isAirPodsPro2(record, name)) {
                return;
            }

            current.deviceName = name != null ? name : "AirPods";
            current.address = device.getAddress();
            current.timestamp = System.currentTimeMillis();
            setConnected(true);

            BatteryData updated = AirPodsParser.parseBattery(record, current);
            if (updated != null && updated.hasAnyLevel()) {
                current = updated;
                notifyUpdate();
            } else if (!gattInProgress) {
                // Fallback: attempt to read the standard GATT battery level.
                connectGattBattery(device);
            }
        }
    };

    private final BroadcastReceiver connectionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            Log.d(TAG, "Broadcast action=" + action + " device=" + (device != null ? device.getAddress() : "null"));
            if (device == null) {
                return;
            }

            if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) {
                if (isBondedAudioDevice(device)) {
                    setConnected(true);
                    current.deviceName = device.getName() != null ? device.getName() : "AirPods";
                    current.address = device.getAddress();
                    targetAddress = current.address;
                    notifyUpdate();
                }
            } else if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)) {
                if (matchesTarget(device) || targetAddress.isEmpty()) {
                    setConnected(false);
                    notifyUpdate();
                }
            } else if (BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(action)
                    || BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED.equals(action)) {
                int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED);
                if (state == BluetoothProfile.STATE_CONNECTED && isBondedAudioDevice(device)) {
                    setConnected(true);
                    current.deviceName = device.getName() != null ? device.getName() : "AirPods";
                    current.address = device.getAddress();
                    targetAddress = current.address;
                    notifyUpdate();
                } else if (state == BluetoothProfile.STATE_DISCONNECTED && matchesTarget(device)) {
                    setConnected(false);
                    notifyUpdate();
                }
            } else if (BluetoothA2dp.ACTION_PLAYING_STATE_CHANGED.equals(action)) {
                int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothA2dp.STATE_NOT_PLAYING);
                handleMediaState(state);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new PreferenceStore(this);
        adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter != null) {
            scanner = adapter.getBluetoothLeScanner();
        }

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (audioManager != null) {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, null);
        }
        requestProfileProxies();
        IntentFilter filter = buildFilter();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(connectionReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(connectionReceiver, filter);
        }
        startForeground(NotificationHelper.getNotificationId(), NotificationHelper.buildForegroundNotification(this, current));
        updateFromConnectedProfiles();
        startScanning();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        updateFromConnectedProfiles();
        startScanning();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopScanning();
        if (gatt != null) {
            gatt.close();
        }
        if (audioManager != null) {
            audioManager.unregisterAudioDeviceCallback(audioDeviceCallback);
        }
        closeProfileProxies();
        unregisterReceiver(connectionReceiver);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startScanning() {
        if (adapter == null || scanner == null) {
            Log.w(TAG, "Bluetooth adapter/scanner not available");
            return;
        }
        if (!PermissionUtils.hasBluetoothPermissions(this)) {
            Log.w(TAG, "Missing Bluetooth permissions");
            return;
        }
        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build();
        try {
            scanner.startScan(null, settings, scanCallback);
            Log.d(TAG, "BLE scan started");
        } catch (SecurityException ignored) {
        }
    }

    private void stopScanning() {
        if (scanner == null) {
            return;
        }
        try {
            scanner.stopScan(scanCallback);
            Log.d(TAG, "BLE scan stopped");
        } catch (SecurityException ignored) {
        }
    }

    private void connectGattBattery(BluetoothDevice device) {
        if (device == null) {
            return;
        }
        if (!PermissionUtils.hasBluetoothPermissions(this)) {
            return;
        }
        gattInProgress = true;
        try {
            gatt = device.connectGatt(this, false, gattCallback, BluetoothDevice.TRANSPORT_LE);
        } catch (SecurityException ignored) {
            gattInProgress = false;
        }
    }

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
            Log.d(TAG, "GATT state change status=" + status + " newState=" + newState);
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.discoverServices();
            } else {
                gatt.close();
                gattInProgress = false;
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt gatt, int status) {
            Log.d(TAG, "GATT services discovered status=" + status);
            BluetoothGattService service = gatt.getService(BATTERY_SERVICE);
            if (service == null) {
                gatt.disconnect();
                return;
            }
            BluetoothGattCharacteristic characteristic = service.getCharacteristic(BATTERY_LEVEL);
            if (characteristic == null) {
                gatt.disconnect();
                return;
            }
            gatt.readCharacteristic(characteristic);
        }

        @Override
        public void onCharacteristicRead(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic, int status) {
            Log.d(TAG, "GATT characteristic read status=" + status + " uuid=" + characteristic.getUuid());
            if (BATTERY_LEVEL.equals(characteristic.getUuid())) {
                int level = characteristic.getIntValue(BluetoothGattCharacteristic.FORMAT_UINT8, 0);
                if (level >= 0) {
                    current.overall = level;
                    current.left = level;
                    current.right = level;
                    current.caseLevel = level;
                    current.fromGatt = true;
                    notifyUpdate();
                }
            }
            gatt.disconnect();
        }
    };

    private void notifyUpdate() {
        current.timestamp = System.currentTimeMillis();
        Intent intent = new Intent(ACTION_BATTERY_UPDATED);
        intent.setPackage(getPackageName());
        intent.putExtra(EXTRA_BATTERY_DATA, current);
        sendBroadcast(intent);

        if (prefs.isNotificationEnabled()) {
            NotificationHelper.updateNotification(this, current);
        }
    }

    private boolean isBondedAudioDevice(BluetoothDevice device) {
        if (device == null || adapter == null) {
            return false;
        }
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (!bonded.contains(device)) {
                return false;
            }
        } catch (SecurityException e) {
            return false;
        }
        BluetoothClass btClass = device.getBluetoothClass();
        if (btClass == null) {
            return true;
        }
        int deviceClass = btClass.getDeviceClass();
        return deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES
                || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET
                || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO;
    }

    private boolean matchesTarget(BluetoothDevice device) {
        if (device == null) {
            return false;
        }
        return device.getAddress() != null && device.getAddress().equals(targetAddress);
    }

    private IntentFilter buildFilter() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction(BluetoothA2dp.ACTION_PLAYING_STATE_CHANGED);
        filter.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
        return filter;
    }

    private void updateFromConnectedProfiles() {
        if (adapter == null || !PermissionUtils.hasBluetoothPermissions(this)) {
            Log.w(TAG, "updateFromConnectedProfiles: missing adapter or permissions");
            return;
        }
        BluetoothManager manager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        if (manager == null) {
            return;
        }
        // Prefer profile proxies when available.
        boolean foundConnected = false;
        if (a2dpProxy != null) {
            List<BluetoothDevice> devices = a2dpProxy.getConnectedDevices();
            Log.d(TAG, "A2DP proxy devices=" + (devices != null ? devices.size() : 0));
            foundConnected = setConnectedFromList(devices) || foundConnected;
        }
        if (headsetProxy != null) {
            List<BluetoothDevice> devices = headsetProxy.getConnectedDevices();
            Log.d(TAG, "HEADSET proxy devices=" + (devices != null ? devices.size() : 0));
            foundConnected = setConnectedFromList(devices) || foundConnected;
        }
        try {
            List<BluetoothDevice> a2dp = manager.getConnectedDevices(BluetoothProfile.A2DP);
            Log.d(TAG, "A2DP manager devices=" + (a2dp != null ? a2dp.size() : 0));
            foundConnected = setConnectedFromList(a2dp) || foundConnected;
        } catch (IllegalArgumentException ignored) {
            // Some devices/ROMs may not support this profile query.
        }
        try {
            List<BluetoothDevice> headset = manager.getConnectedDevices(BluetoothProfile.HEADSET);
            Log.d(TAG, "HEADSET manager devices=" + (headset != null ? headset.size() : 0));
            foundConnected = setConnectedFromList(headset) || foundConnected;
        } catch (IllegalArgumentException ignored) {
            // Ignore unsupported profile queries.
        }

        // Last-resort check via adapter profile connection state.
        try {
            int a2dpState = adapter.getProfileConnectionState(BluetoothProfile.A2DP);
            int hfpState = adapter.getProfileConnectionState(BluetoothProfile.HEADSET);
            Log.d(TAG, "Profile states: A2DP=" + a2dpState + " HEADSET=" + hfpState);
            if (a2dpState == BluetoothProfile.STATE_CONNECTED || hfpState == BluetoothProfile.STATE_CONNECTED) {
                foundConnected = setConnectedFromBondedByName() || foundConnected;
            }
        } catch (Exception ignored) {
        }

        // Final fallback: if system audio route indicates BT A2DP, mark connected for bonded AirPods Pro 2.
        if (audioManager != null && audioManager.isBluetoothA2dpOn()) {
            Log.d(TAG, "AudioManager reports Bluetooth A2DP ON");
            foundConnected = setConnectedFromBondedByName() || foundConnected;
        }

        if (!foundConnected) {
            if (current.connected) {
                setConnected(false);
                notifyUpdate();
            }
        }
    }

    private void updateFromAudioDevices() {
        if (audioManager == null) {
            return;
        }
        AudioDeviceInfo[] outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        boolean btOutput = false;
        for (AudioDeviceInfo info : outputs) {
            int type = info.getType();
            if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                    || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    || type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    || type == AudioDeviceInfo.TYPE_BLE_SPEAKER) {
                btOutput = true;
                break;
            }
        }
        Log.d(TAG, "Audio devices BT output=" + btOutput);
        if (btOutput) {
            setConnectedFromBondedByName();
        } else if (current.connected) {
            setConnected(false);
            notifyUpdate();
        }
    }

    private boolean setConnectedFromList(List<BluetoothDevice> devices) {
        if (devices == null) {
            return false;
        }
        for (BluetoothDevice device : devices) {
            if (isBondedAudioDevice(device)) {
                setConnected(true);
                current.deviceName = device.getName() != null ? device.getName() : "AirPods";
                current.address = device.getAddress();
                targetAddress = current.address;
                notifyUpdate();
                if (!current.hasAnyLevel() && !gattInProgress) {
                    connectGattBattery(device);
                }
                return true;
            }
        }
        return false;
    }

    private boolean setConnectedFromBondedByName() {
        if (adapter == null) {
            return false;
        }
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            for (BluetoothDevice device : bonded) {
                if (AirPodsParser.isAirPodsPro2Name(device.getName())) {
                    setConnected(true);
                    current.deviceName = device.getName() != null ? device.getName() : "AirPods Pro";
                    current.address = device.getAddress();
                    targetAddress = current.address;
                    notifyUpdate();
                    if (!current.hasAnyLevel() && !gattInProgress) {
                        connectGattBattery(device);
                    }
                    Log.d(TAG, "Connected via bonded name match: " + current.deviceName);
                    return true;
                }
            }
        } catch (SecurityException ignored) {
        }
        return false;
    }

    private void setConnected(boolean connected) {
        if (current.connected == connected) {
            return;
        }
        current.connected = connected;
        notifyUpdate();
        if (connected) {
            maybeShowPopup();
        }
    }

    private void requestProfileProxies() {
        if (adapter == null) {
            return;
        }
        BluetoothProfile.ServiceListener listener = new BluetoothProfile.ServiceListener() {
            @Override
            public void onServiceConnected(int profile, BluetoothProfile proxy) {
                if (profile == BluetoothProfile.A2DP) {
                    a2dpProxy = proxy;
                } else if (profile == BluetoothProfile.HEADSET) {
                    headsetProxy = proxy;
                }
                Log.d(TAG, "Profile proxy connected: " + profile);
                updateFromConnectedProfiles();
            }

            @Override
            public void onServiceDisconnected(int profile) {
                if (profile == BluetoothProfile.A2DP) {
                    a2dpProxy = null;
                } else if (profile == BluetoothProfile.HEADSET) {
                    headsetProxy = null;
                }
            }
        };
        try {
            adapter.getProfileProxy(this, listener, BluetoothProfile.A2DP);
            adapter.getProfileProxy(this, listener, BluetoothProfile.HEADSET);
        } catch (Exception ignored) {
        }
    }

    private void closeProfileProxies() {
        if (adapter == null) {
            return;
        }
        try {
            if (a2dpProxy != null) {
                adapter.closeProfileProxy(BluetoothProfile.A2DP, a2dpProxy);
            }
            if (headsetProxy != null) {
                adapter.closeProfileProxy(BluetoothProfile.HEADSET, headsetProxy);
            }
        } catch (Exception ignored) {
        }
    }

    private void maybeShowPopup() {
        if (!prefs.isAutoPopupEnabled() || !current.connected) {
            return;
        }
        Intent popup = new Intent(this, PopupActivity.class);
        popup.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        popup.putExtra(EXTRA_BATTERY_DATA, current);
        try {
            startActivity(popup);
        } catch (Exception ignored) {
        }
    }

    private void handleMediaState(int state) {
        AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (audioManager == null) {
            return;
        }
        // Best-effort ear-detection: pause when playback stops, resume when it starts.
        if (state == BluetoothA2dp.STATE_NOT_PLAYING) {
            audioManager.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE));
            audioManager.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE));
        } else if (state == BluetoothA2dp.STATE_PLAYING) {
            audioManager.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY));
            audioManager.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PLAY));
        }
    }

}
