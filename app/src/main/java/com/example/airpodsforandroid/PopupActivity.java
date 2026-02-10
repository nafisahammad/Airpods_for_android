package com.example.airpodsforandroid;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class PopupActivity extends AppCompatActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_popup);

        TextView deviceText = findViewById(R.id.popup_device);
        TextView leftText = findViewById(R.id.popup_left);
        TextView rightText = findViewById(R.id.popup_right);
        TextView caseText = findViewById(R.id.popup_case);

        BatteryData data = getIntent().getParcelableExtra(BleScanService.EXTRA_BATTERY_DATA);
        if (data != null) {
            deviceText.setText(data.deviceName);
            leftText.setText(data.formatLevel(data.left));
            rightText.setText(data.formatLevel(data.right));
            caseText.setText(data.formatLevel(data.caseLevel));
        }

        findViewById(R.id.popup_close).setOnClickListener(v -> finish());

        handler.postDelayed(this::finish, 6000);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
    }
}
