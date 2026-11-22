package com.safesight.ai;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.List;

public class AlertAccessActivity extends AppCompatActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocalAlertServer server;
    private TextView urlText;
    private TextView devicesText;
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            showDevices();
            handler.postDelayed(this, 2000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alert_access);
        server = LocalAlertServer.getInstance(this);
        server.start();
        urlText = findViewById(R.id.alertUrlText);
        devicesText = findViewById(R.id.connectedDevicesText);
        Button copy = findViewById(R.id.copyAccessButton);
        Button reset = findViewById(R.id.resetAccessButton);
        copy.setOnClickListener(view -> {
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("SafeSight alert access", server.getAccessUrl()));
            copy.setText("COPIED");
        });
        reset.setOnClickListener(view -> {
            server.resetAccess();
            urlText.setText(server.getAccessUrl());
        });
        urlText.setText(server.getAccessUrl());
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresh);
    }

    private void showDevices() {
        List<AlertDevice> devices = server.getDevices();
        if (devices.isEmpty()) {
            devicesText.setText("No devices added yet. Open the copied link on a laptop or another phone connected to the same Wi-Fi.");
            return;
        }
        StringBuilder text = new StringBuilder("Authorized devices\n");
        for (AlertDevice device : devices) text.append("• ").append(device.name).append(" — ").append(device.address).append('\n');
        devicesText.setText(text.toString());
    }
}
