package com.example.airpodsforandroid;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_PERMS = 2001;

    private TextView statusText;
    private TextView deviceText;
    private TextView leftText;
    private TextView rightText;
    private TextView caseText;
    private TextView overallText;

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (BleScanService.ACTION_BATTERY_UPDATED.equals(intent.getAction())) {
                BatteryData data = intent.getParcelableExtra(BleScanService.EXTRA_BATTERY_DATA);
                if (data != null) {
                    render(data);
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusText = findViewById(R.id.text_status);
        deviceText = findViewById(R.id.text_device);
        leftText = findViewById(R.id.text_left);
        rightText = findViewById(R.id.text_right);
        caseText = findViewById(R.id.text_case);
        overallText = findViewById(R.id.text_overall);

        findViewById(R.id.button_settings).setOnClickListener(v -> {
            startActivity(new Intent(this, SettingsActivity.class));
        });

        requestNeededPermissions();
        startBleService();
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(BleScanService.ACTION_BATTERY_UPDATED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(batteryReceiver, filter);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(batteryReceiver);
    }

    private void render(BatteryData data) {
        statusText.setText(data.connected ? "Connected" : "Disconnected");
        deviceText.setText(data.deviceName != null ? data.deviceName : "Unknown");
        leftText.setText(data.formatLevel(data.left));
        rightText.setText(data.formatLevel(data.right));
        caseText.setText(data.formatLevel(data.caseLevel));
        overallText.setText(data.overall >= 0 ? data.overall + "%" : "--");
    }

    private void startBleService() {
        Intent intent = new Intent(this, BleScanService.class);
        ContextCompat.startForegroundService(this, intent);
    }

    private void requestNeededPermissions() {
        if (PermissionUtils.hasBluetoothPermissions(this)
                && PermissionUtils.hasLocationPermission(this)
                && PermissionUtils.hasNotificationPermission(this)) {
            return;
        }
        java.util.ArrayList<String> perms = new java.util.ArrayList<>();
        perms.add(Manifest.permission.BLUETOOTH_CONNECT);
        perms.add(Manifest.permission.BLUETOOTH_SCAN);
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        perms.add(Manifest.permission.POST_NOTIFICATIONS);
        ActivityCompat.requestPermissions(this, perms.toArray(new String[0]), REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS) {
            startBleService();
        }
    }
}
