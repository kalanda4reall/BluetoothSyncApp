package com.example.bluetoothsyncapp;

import androidx.appcompat.app.AppCompatActivity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

public class MainActivity extends AppCompatActivity {
    Button btnHost, btnJoin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        btnHost = findViewById(R.id.btnHost);
        btnJoin = findViewById(R.id.btnJoin);

        btnHost.setOnClickListener(v -> startActivity(new Intent(this, HostActivity.class)));
        btnJoin.setOnClickListener(v -> startActivity(new Intent(this, JoinActivity.class)));
    }
}
