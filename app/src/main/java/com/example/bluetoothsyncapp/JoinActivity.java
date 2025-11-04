package com.example.bluetoothsyncapp;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import android.Manifest;
import android.bluetooth.BluetoothDevice;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.util.Set;
import java.util.UUID;

public class JoinActivity extends AppCompatActivity {
    private BluetoothHelper btHelper;
    private boolean isConnected = false;
    private TextView statusText;
    private Button btnConnect, btnLeave;
    private EditText codeInput;

    private static final String TAG = "JoinActivity";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_join);

        statusText = findViewById(R.id.statusText);
        btnConnect = findViewById(R.id.btnConnect);
        btnLeave = findViewById(R.id.btnLeave);
        codeInput = findViewById(R.id.uuidInput);

        getWindow().getDecorView().setBackgroundColor(Color.GRAY);

        Log.d(TAG, "onCreate: JoinActivity started");
        requestBluetoothPermissions();
    }

    private void requestBluetoothPermissions() {
        Log.d(TAG, "Checking Bluetooth permissions...");

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            // Android 12 (API 31+) requires explicit Bluetooth permissions
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED ||
                    ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN)
                            != PackageManager.PERMISSION_GRANTED) {

                Log.d(TAG, "Requesting BLUETOOTH_CONNECT & BLUETOOTH_SCAN (Android 12+)");
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{
                                Manifest.permission.BLUETOOTH_CONNECT,
                                Manifest.permission.BLUETOOTH_SCAN
                        },
                        1
                );
                return;
            }
        }
        else {
            // Android 11 and below require location permission
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {

                Log.d(TAG, "Requesting ACCESS_FINE_LOCATION (Android 11-)");
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                        1
                );
                return;
            }
        }

        Log.d(TAG, "All required Bluetooth permissions already granted");
        setupBluetooth();
    }



    private void setupBluetooth() {
        Log.d(TAG, "Initializing BluetoothHelper...");
        btHelper = new BluetoothHelper(this);
        btnConnect.setOnClickListener(v -> {
            Log.d(TAG, "Connect button pressed!");
            connectToHost();
        });
        btnLeave.setOnClickListener(v -> {
            Log.d(TAG, "Leave button pressed!");
            leaveSession();
        });
    }

    private void connectToHost() {
        String code = codeInput.getText().toString().trim().toUpperCase();
        Log.d(TAG, "Connect requested with code: " + code);

        if (code.length() != 5) {
            runOnUiThread(() -> statusText.setText("Code must be 5 letters!"));
            Log.w(TAG, "Invalid code length entered");
            return;
        }

        runOnUiThread(() -> statusText.setText("Searching for host..."));

        new Thread(() -> {
            try {
                Log.d(TAG, "Finding paired host...");
                BluetoothDevice hostDevice = findPairedHost();

                if (hostDevice == null) {
                    Log.w(TAG, "No paired host found!");
                    runOnUiThread(() -> statusText.setText("Host not found in paired devices."));
                    return;
                }

                UUID hostUUID = UUID.nameUUIDFromBytes(code.getBytes());
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    // TODO: Consider calling
                    //    ActivityCompat#requestPermissions
                    // here to request the missing permissions, and then overriding
                    //   public void onRequestPermissionsResult(int requestCode, String[] permissions,
                    //                                          int[] grantResults)
                    // to handle the case where the user grants the permission. See the documentation
                    // for ActivityCompat#requestPermissions for more details.
                    return;
                }
                Log.d(TAG, "Connecting using UUID: " + hostUUID + " to device " + hostDevice.getName());

                if (ActivityCompat.checkSelfPermission(JoinActivity.this,
                        Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    Log.e(TAG, "Bluetooth permission not granted before connection attempt");
                    runOnUiThread(() -> statusText.setText("Bluetooth permission not granted."));
                    return;
                }

                runOnUiThread(() -> {
                    getWindow().getDecorView().setBackgroundColor(Color.YELLOW);
                    statusText.setText("Connecting to " + hostDevice.getName() + "...");
                });

                btHelper.connectToHost(hostDevice, hostUUID);
                isConnected = true;

                Log.d(TAG, "Successfully connected to host: " + hostDevice.getName());

                runOnUiThread(() -> {
                    getWindow().getDecorView().setBackgroundColor(Color.GREEN);
                    statusText.setText("Connected to host (" + hostDevice.getName() + ")");
                });

                listenForBeep();

            } catch (Exception e) {
                Log.e(TAG, "Connection failed", e);
                runOnUiThread(() -> {
                    getWindow().getDecorView().setBackgroundColor(Color.RED);
                    statusText.setText("Connection failed. Ensure pairing and correct code.");
                });
            }
        }).start();
    }


    private BluetoothDevice findPairedHost() {
        // --- Handle different permission models ---
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            // Android 12+
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                Log.e(TAG, "Missing BLUETOOTH_CONNECT permission on Android 12+");
                runOnUiThread(() -> statusText.setText("Bluetooth permission missing (Nearby devices)."));
                return null;
            }
        } else {
            // Android 11 and below
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                Log.e(TAG, "Missing ACCESS_FINE_LOCATION permission on Android 11-");
                runOnUiThread(() -> statusText.setText("Location permission required for Bluetooth scan."));
                return null;
            }
        }

        // --- Retrieve paired devices safely ---
        Set<BluetoothDevice> pairedDevices = btHelper.getAdapter().getBondedDevices();

        if (pairedDevices == null || pairedDevices.isEmpty()) {
            Log.w(TAG, "No paired devices found");
            runOnUiThread(() -> statusText.setText("No paired Bluetooth devices found."));
            return null;
        }

        for (BluetoothDevice device : pairedDevices) {
            Log.d(TAG, "Found paired device: " + device.getName() + " (" + device.getAddress() + ")");
            // For now, just return the first device; can be expanded later
            return device;
        }

        return null;
    }


    private void listenForBeep() {
        new Thread(() -> {
            Log.d(TAG, "Listening for BEEP messages...");
            while (isConnected) {
                String msg = btHelper.readMessage();
                if (msg == null) {
                    Log.w(TAG, "Socket closed or read failed, stopping listener");
                    break;
                }
                Log.d(TAG, "Received message: " + msg);
                if ("BEEP".equals(msg)) {
                    runOnUiThread(this::playBeep);
                }
            }
        }).start();
    }

    private void playBeep() {
        try {
            Log.d(TAG, "Playing beep sound");
            MediaPlayer mp = MediaPlayer.create(this, R.raw.sound2);
            mp.setOnCompletionListener(MediaPlayer::release);
            mp.start();
        } catch (Exception e) {
            Log.e(TAG, "Error playing beep", e);
        }
    }

    private void leaveSession() {
        Log.d(TAG, "Leaving session...");
        isConnected = false;
        if (btHelper != null) btHelper.closeConnection();
        getWindow().getDecorView().setBackgroundColor(Color.GRAY);
        statusText.setText("Left session.");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1 && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Log.d(TAG, "Permissions granted in JoinActivity");
            setupBluetooth();
        } else {
            Log.e(TAG, "Bluetooth permissions denied in JoinActivity");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "JoinActivity destroyed, closing connections...");
        if (btHelper != null) btHelper.closeConnection();
    }
}
