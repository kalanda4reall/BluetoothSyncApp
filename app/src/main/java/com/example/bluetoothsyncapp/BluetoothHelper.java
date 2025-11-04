package com.example.bluetoothsyncapp;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;
import android.os.Build;


import androidx.core.app.ActivityCompat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

public class BluetoothHelper {
    private static final String TAG = "BluetoothHelper";
    private static final String APP_NAME = "Silent Assasin";

    private final Context context;
    private final BluetoothAdapter bluetoothAdapter;
    private BluetoothServerSocket serverSocket;
    private BluetoothSocket socket;
    private InputStream inputStream;
    private OutputStream outputStream;
    private UUID deviceUUID;

    public BluetoothHelper(Context context) {
        this.context = context;
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();

        if (bluetoothAdapter == null) {
            Log.e(TAG, "Bluetooth not supported on this device.");
            return;
        }

        // Only perform permission-sensitive operations if allowed
        if (hasBluetoothPermission()) {
            try {
                String address = bluetoothAdapter.getAddress();
                if (address != null) {
                    deviceUUID = UUID.nameUUIDFromBytes(address.getBytes());
                } else {
                    deviceUUID = UUID.randomUUID();
                }
                Log.d(TAG, "BluetoothHelper initialized with device UUID: " + deviceUUID);
            } catch (SecurityException e) {
                Log.w(TAG, "Unable to access Bluetooth address; using random UUID.", e);
                deviceUUID = UUID.randomUUID();
            }
        } else {
            Log.w(TAG, "Permission not granted. Using random UUID.");
            deviceUUID = UUID.randomUUID();
        }
    }

    public UUID getDeviceUUID() {
        return deviceUUID;
    }

    // ===== HOST MODE =====
    public void startHostingInsecureWithUUID(UUID customUUID) throws IOException {
        if (bluetoothAdapter == null) {
            throw new IOException("Bluetooth not supported on this device");
        }

        if (!hasBluetoothPermission()) {
            Log.e(TAG, "Missing permission: cannot start hosting.");
            throw new SecurityException("Missing Bluetooth permission.");
        }

        try {
            serverSocket = bluetoothAdapter.listenUsingInsecureRfcommWithServiceRecord(APP_NAME, customUUID);
            Log.d(TAG, "Hosting started (insecure) with UUID: " + customUUID);
        } catch (SecurityException e) {
            Log.e(TAG, "Permission denied while starting host", e);
            throw e;
        }
    }

    public BluetoothSocket waitForConnection() throws IOException {
        Log.d(TAG, "Waiting for client connection...");

        socket = serverSocket.accept(); // blocks until client connects
        if (socket != null) {
            String clientName = "Unknown";
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                        == PackageManager.PERMISSION_GRANTED) {
                    clientName = socket.getRemoteDevice().getName();
                }
            } else {
                clientName = socket.getRemoteDevice().getName();
            }

            Log.d(TAG, "Client connected: " + clientName);

            setupStreams(socket);
            serverSocket.close();
        }

        return socket;
    }


    // ===== CLIENT MODE =====
    public void connectToHost(BluetoothDevice hostDevice, UUID hostUUID) throws IOException {
        Log.d(TAG, "connectToHost() called");
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            // TODO: Consider calling
            //    ActivityCompat#requestPermissions
            // here to request the missing permissions, and then overriding
            //   public void onRequestPermissionsResult(int requestCode, String[] permissions,
            //                                          int[] grantResults)
            // to handle the case where the user grants the permission. See the documentation
            // for ActivityCompat#requestPermissions for more details.
            return;
        }
        Log.d(TAG, "Target device: " + hostDevice.getName() + " (" + hostDevice.getAddress() + ")");
        Log.d(TAG, "Target UUID: " + hostUUID);

        if (bluetoothAdapter == null) {
            throw new IOException("Bluetooth not supported on this device");
        }

        // --- Permission Handling ---
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android 12+
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                Log.e(TAG, "Missing BLUETOOTH_CONNECT (Android 12+)");
                throw new SecurityException("Missing BLUETOOTH_CONNECT");
            }
        } else {
            // Android 11 or below → NO Bluetooth permission required
            Log.d(TAG, "Android 11 or below → no BLUETOOTH_CONNECT required");
        }

        // -------------------------------
        //    START NORMAL RFCOMM SOCKET
        // -------------------------------
        try {
            Log.d(TAG, "Creating RFCOMM socket with UUID...");
            socket = hostDevice.createRfcommSocketToServiceRecord(hostUUID);
        } catch (Exception e) {
            Log.e(TAG, "Failed to create RFCOMM socket", e);
            throw new IOException("Could not create RFCOMM socket");
        }

        // --- Cancel discovery (safe across versions) ---
        try {
            Log.d(TAG, "Attempting cancelDiscovery()...");
            bluetoothAdapter.cancelDiscovery();
            Log.d(TAG, "cancelDiscovery() OK");
        } catch (SecurityException se) {
            Log.w(TAG, "Could not cancel discovery due to missing SCAN permission (ok on Android 11-)");
        }

        // -------------------------------
        //    TRY CONNECT
        // -------------------------------
        try {
            Log.d(TAG, "Attempting socket.connect()...");
            socket.connect();
            Log.d(TAG, "Socket connected successfully!");
            setupStreams(socket);
            return;
        } catch (IOException connectError) {
            Log.e(TAG, "First connect() failed", connectError);
        }

        // -------------------------------------------------------
        //  FALLBACK FOR OPPO / COLOROS / SOME ANDROID 11 DEVICES
        //  Uses reflection to force RFCOMM channel 1
        // -------------------------------------------------------
        Log.w(TAG, "Trying fallback method createRfcommSocket(1)");

        try {
            socket = (BluetoothSocket) hostDevice.getClass()
                    .getMethod("createRfcommSocket", int.class)
                    .invoke(hostDevice, 1);

            socket.connect();
            Log.d(TAG, "Fallback RFCOMM connection successful!");
            setupStreams(socket);
            return;

        } catch (Exception fallbackError) {
            Log.e(TAG, "Fallback createRfcommSocket(1) also failed", fallbackError);
        }

        throw new IOException("Unable to connect to host device");
    }




    // ===== SHARED I/O =====
    private void setupStreams(BluetoothSocket socket) throws IOException {
        inputStream = socket.getInputStream();
        outputStream = socket.getOutputStream();
        Log.d(TAG, "I/O streams initialized successfully.");
    }

    public void sendMessage(String message) {
        try {
            if (outputStream != null) {
                outputStream.write(message.getBytes());
                outputStream.flush();
                Log.d(TAG, "Sent message: " + message);
            } else {
                Log.w(TAG, "Output stream is null; message not sent.");
            }
        } catch (IOException e) {
            Log.e(TAG, "Error sending message", e);
        }
    }

    public String readMessage() {
        try {
            if (inputStream == null) return null;
            byte[] buffer = new byte[1024];
            int bytes = inputStream.read(buffer);
            String message = new String(buffer, 0, bytes);
            Log.d(TAG, "Received: " + message);
            return message;
        } catch (IOException e) {
            Log.e(TAG, "Error reading message", e);
            return null;
        }
    }

    public BluetoothAdapter getAdapter() {
        return bluetoothAdapter;
    }

    public void closeConnection() {
        try {
            if (socket != null) socket.close();
            if (serverSocket != null) serverSocket.close();
            Log.d(TAG, "Connections closed cleanly.");
        } catch (IOException e) {
            Log.e(TAG, "Error closing connections", e);
        }
    }

    // ===== Cross-version permission check =====
    private boolean hasBluetoothPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            return ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED &&
                    ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN)
                            == PackageManager.PERMISSION_GRANTED;
        } else {
            // Android 11 and below — no runtime BLUETOOTH_* permission required
            return true;
        }
    }
}
