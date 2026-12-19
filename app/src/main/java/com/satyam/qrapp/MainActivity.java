package com.satyam.qrapp;

import android.content.Intent;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.satyam.qrapp.data.QrHistoryRepository;
import com.satyam.qrapp.databinding.ActivityMainBinding;
import com.satyam.qrapp.ui.history.HistoryActivity;
import com.satyam.qrapp.ui.settings.SettingsActivity;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        binding.cardScan.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ScanActivity.class)));
        binding.btnScan.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ScanActivity.class)));

        binding.cardGenerate.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, QRGenerator.class)));
        binding.btnGenerate.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, QRGenerator.class)));

        binding.btnHistory.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, HistoryActivity.class)));

        binding.btnSettings.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SettingsActivity.class)));

        QrHistoryRepository repository = new QrHistoryRepository(this);
        repository.observeTotalCount().observe(this, count -> {
            int total = count != null ? count : 0;
            binding.btnHistory.setText(getString(R.string.action_view_history_count, total));
        });
    }
}
