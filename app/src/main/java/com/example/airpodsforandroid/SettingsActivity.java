package com.example.airpodsforandroid;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.material.switchmaterial.SwitchMaterial;

public class SettingsActivity extends AppCompatActivity {
    private static final int REQ_PERMS = 3001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        PreferenceStore prefs = new PreferenceStore(this);
        SwitchMaterial popupSwitch = findViewById(R.id.switch_popup);
        SwitchMaterial notificationSwitch = findViewById(R.id.switch_notification);

        popupSwitch.setChecked(prefs.isAutoPopupEnabled());
        notificationSwitch.setChecked(prefs.isNotificationEnabled());

        popupSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> prefs.setAutoPopupEnabled(isChecked));
        notificationSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> prefs.setNotificationEnabled(isChecked));

        findViewById(R.id.button_permissions).setOnClickListener(v -> {
            java.util.ArrayList<String> perms = new java.util.ArrayList<>();
            perms.add(Manifest.permission.BLUETOOTH_CONNECT);
            perms.add(Manifest.permission.BLUETOOTH_SCAN);
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
                perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
            }
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
            ActivityCompat.requestPermissions(this, perms.toArray(new String[0]), REQ_PERMS);
        });

        findViewById(R.id.button_app_settings).setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.fromParts("package", getPackageName(), null));
            startActivity(intent);
        });
    }
}
