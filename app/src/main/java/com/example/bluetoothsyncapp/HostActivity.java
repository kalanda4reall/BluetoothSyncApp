package com.example.bluetoothsyncapp;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import android.Manifest;
import android.bluetooth.BluetoothSocket;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.util.UUID;

public class HostActivity extends AppCompatActivity {
    private BluetoothHelper btHelper;
    private BluetoothSocket socket;
    private final Handler handler = new Handler();
    private boolean isRunning = false;

    private EditText inputCode;
    private TextView statusText;
    private Button btnStartHost, btnStartTimer, btnStopTimer;

    private UUID sessionUUID;
    private static final int REQUEST_BLUETOOTH_PERMISSIONS = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_host);

        inputCode = findViewById(R.id.inputCode);
        statusText = findViewById(R.id.statusText);
        btnStartHost = findViewById(R.id.btnStartHost);
        btnStartTimer = findViewById(R.id.btnStartTimer);
        btnStopTimer = findViewById(R.id.btnStopTimer);

        getWindow().getDecorView().setBackgroundColor(Color.GRAY);

        requestBluetoothPermissions();

        btnStartHost.setOnClickListener(v -> startHosting());
        btnStartTimer.setOnClickListener(v -> startTimer());
        btnStopTimer.setOnClickListener(v -> stopTimer());

        logPermissionState();
    }

    /** Log current permission states for debugging */
    private void logPermissionState() {
        Log.d("HostActivity", "SDK = " + Build.VERSION.SDK_INT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Log.d("HostActivity", "BLUETOOTH_CONNECT = " +
                    (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED));
            Log.d("HostActivity", "BLUETOOTH_SCAN = " +
                    (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED));
        }
        Log.d("HostActivity", "ACCESS_FINE_LOCATION = " +
                (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED));
    }

    // --- Permission Handling ---
    private void requestBluetoothPermissions() {
        // Android 12+ (API 31): needs explicit Bluetooth + Location
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED ||
                    ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN)
                            != PackageManager.PERMISSION_GRANTED ||
                    ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                            != PackageManager.PERMISSION_GRANTED) {

                ActivityCompat.requestPermissions(
                        this,
                        new String[]{
                                Manifest.permission.BLUETOOTH_CONNECT,
                                Manifest.permission.BLUETOOTH_SCAN,
                                Manifest.permission.ACCESS_FINE_LOCATION
                        },
                        REQUEST_BLUETOOTH_PERMISSIONS
                );
            } else {
                setupBluetooth();
            }
        }
        // Android 11 and below: only location permission is required at runtime
        else {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                        REQUEST_BLUETOOTH_PERMISSIONS
                );
            } else {
                setupBluetooth();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_BLUETOOTH_PERMISSIONS) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }

            if (allGranted) {
                Log.d("HostActivity", "Bluetooth permissions granted");
                setupBluetooth();
            } else {
                Log.e("HostActivity", "Bluetooth permissions denied");
                statusText.setText("Bluetooth permission required to host sessions.");
            }
        }
    }

    private void setupBluetooth() {
        btHelper = new BluetoothHelper(this);
        Log.d("HostActivity", "BluetoothHelper initialized");
    }

    // --- Host Mode ---
    private void startHosting() {
        String code = inputCode.getText().toString().trim().toUpperCase();

        if (code.length() != 5) {
            statusText.setText("Code must be 5 letters!");
            return;
        }

        if (btHelper == null) {
            statusText.setText("Bluetooth not ready yet. Allow permissions first.");
            return;
        }

        sessionUUID = UUID.nameUUIDFromBytes(code.getBytes());

        new Thread(() -> {
            try {
                if (!hasBluetoothPermission()) {
                    Log.e("HostActivity", "Bluetooth permission not granted.");
                    runOnUiThread(() ->
                            statusText.setText("Bluetooth permission missing or not granted."));
                    return;
                }

                Log.d("HostActivity", "Starting host with UUID: " + sessionUUID);
                btHelper.startHostingInsecureWithUUID(sessionUUID);

                Log.d("HostActivity", "Waiting for connection...");
                socket = btHelper.waitForConnection();

                runOnUiThread(() -> {
                    getWindow().getDecorView().setBackgroundColor(Color.GREEN);
                    statusText.setText("Client connected! Code: " + code);
                });

            } catch (SecurityException se) {
                Log.e("HostActivity", "Permission error while starting host", se);
                runOnUiThread(() -> statusText.setText("Missing Bluetooth permissions"));
            } catch (Exception e) {
                Log.e("HostActivity", "Failed to start host", e);
                runOnUiThread(() -> statusText.setText("Failed to start host"));
            }
        }).start();
    }

    /** Cross-version permission check */
    private boolean hasBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED &&
                    ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN)
                            == PackageManager.PERMISSION_GRANTED;
        } else {
            return ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
        }
    }

    // --- Timer Functions ---
    private void startTimer() {
        if (socket == null) {
            statusText.setText("No client connected.");
            return;
        }
        isRunning = true;
        statusText.setText("Timer running...");
        handler.postDelayed(beepRunnable, 20000);
    }

    private void stopTimer() {
        isRunning = false;
        handler.removeCallbacks(beepRunnable);
        statusText.setText("Timer stopped");
    }

    private final Runnable beepRunnable = new Runnable() {
        @Override
        public void run() {
            if (isRunning) {
                playBeep();
                btHelper.sendMessage("BEEP");
                handler.postDelayed(this, 5000);
            }
        }
    };

    private void playBeep() {
        try {
            MediaPlayer mp = MediaPlayer.create(this, R.raw.sound2);
            mp.setOnCompletionListener(MediaPlayer::release);
            mp.start();
        } catch (Exception e) {
            Log.e("HostActivity", "Error playing sound", e);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (btHelper != null) btHelper.closeConnection();
    }
}
