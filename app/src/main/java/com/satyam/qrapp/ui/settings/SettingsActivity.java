package com.satyam.qrapp.ui.settings;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.satyam.qrapp.R;
import com.satyam.qrapp.data.AppPreferences;
import com.satyam.qrapp.data.QrHistoryRepository;
import com.satyam.qrapp.databinding.ActivitySettingsBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

public class SettingsActivity extends AppCompatActivity {

    private ActivitySettingsBinding binding;
    private AppPreferences prefs;
    private QrHistoryRepository historyRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        prefs = new AppPreferences(this);
        historyRepository = new QrHistoryRepository(this);

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        bindInitialState();
        setupListeners();
    }

    private void bindInitialState() {
        int themeMode = prefs.getThemeMode();
        if (themeMode == AppPreferences.THEME_LIGHT) {
            binding.chipThemeLight.setChecked(true);
        } else if (themeMode == AppPreferences.THEME_DARK) {
            binding.chipThemeDark.setChecked(true);
        } else {
            binding.chipThemeSystem.setChecked(true);
        }

        binding.switchVibrate.setChecked(prefs.isVibrateOnScan());
        binding.switchAutoCopy.setChecked(prefs.isAutoCopyEnabled());
        binding.switchQrOnly.setChecked(prefs.isQrOnlyMode());
        binding.switchFrontCamera.setChecked(prefs.isUseFrontCamera());

        binding.tvAppVersion.setText(getString(R.string.settings_version_format, resolveVersionName()));
    }

    private void setupListeners() {
        binding.chipGroupTheme.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.chipThemeLight) {
                prefs.setThemeMode(AppPreferences.THEME_LIGHT);
            } else if (id == R.id.chipThemeDark) {
                prefs.setThemeMode(AppPreferences.THEME_DARK);
            } else {
                prefs.setThemeMode(AppPreferences.THEME_SYSTEM);
            }
        });

        binding.switchVibrate.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.setVibrateOnScan(isChecked));
        binding.switchAutoCopy.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.setAutoCopyEnabled(isChecked));
        binding.switchQrOnly.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.setQrOnlyMode(isChecked));
        binding.switchFrontCamera.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.setUseFrontCamera(isChecked));

        binding.btnClearHistory.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.clear_history_title)
                        .setMessage(R.string.clear_history_message)
                        .setNegativeButton(R.string.action_cancel, null)
                        .setPositiveButton(R.string.action_clear_all, (d, which) -> {
                            historyRepository.clearAll();
                            Snackbar.make(binding.getRoot(), R.string.history_cleared, Snackbar.LENGTH_SHORT).show();
                        })
                        .show());

        binding.btnPrivacyInfo.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.privacy_dialog_title)
                        .setMessage(R.string.privacy_dialog_message)
                        .setPositiveButton(R.string.action_close, null)
                        .show());
    }

    private String resolveVersionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName != null ? info.versionName : "1.0";
        } catch (PackageManager.NameNotFoundException e) {
            return "1.0";
        }
    }
}
