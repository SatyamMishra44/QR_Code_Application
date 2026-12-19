package com.satyam.qrapp.ui.history;

import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.satyam.qrapp.QrExportUtils;
import com.satyam.qrapp.R;
import com.satyam.qrapp.data.local.QrHistoryEntity;
import com.satyam.qrapp.databinding.ActivityHistoryBinding;
import com.satyam.qrapp.ui.QrResultSheetHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HistoryActivity extends AppCompatActivity {

    private ActivityHistoryBinding binding;
    private HistoryViewModel viewModel;
    private QrHistoryAdapter adapter;
    private ExecutorService ioExecutor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final ActivityResultLauncher<String> exportCsvLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"), uri -> {
                if (uri != null) {
                    String csv = QrExportUtils.toCsv(viewModel.getAllSnapshot());
                    writeTextToUri(uri, csv, R.string.export_csv_success);
                }
            });

    private final ActivityResultLauncher<String> exportJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
                if (uri != null) {
                    String json = QrExportUtils.toJson(viewModel.getAllSnapshot());
                    writeTextToUri(uri, json, R.string.export_json_success);
                }
            });

    private final ActivityResultLauncher<String[]> restoreJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    restoreBackupFromUri(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityHistoryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        ioExecutor = Executors.newSingleThreadExecutor();
        viewModel = new ViewModelProvider(this).get(HistoryViewModel.class);

        setupToolbar();
        setupRecyclerView();
        setupFilters();
        setupSearch();
        observeHistory();
    }

    private void setupToolbar() {
        binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_clear_all) {
                confirmClearAll();
                return true;
            } else if (id == R.id.action_export_csv) {
                if (viewModel.getAllSnapshot().isEmpty()) {
                    showMessage(getString(R.string.error_no_items_to_export));
                } else {
                    exportCsvLauncher.launch("qr_history_" + System.currentTimeMillis() + ".csv");
                }
                return true;
            } else if (id == R.id.action_export_json) {
                if (viewModel.getAllSnapshot().isEmpty()) {
                    showMessage(getString(R.string.error_no_items_to_export));
                } else {
                    exportJsonLauncher.launch("qr_backup_" + System.currentTimeMillis() + ".json");
                }
                return true;
            } else if (id == R.id.action_restore_json) {
                restoreJsonLauncher.launch(new String[]{"application/json", "text/plain"});
                return true;
            }
            return false;
        });
    }

    private void setupRecyclerView() {
        adapter = new QrHistoryAdapter(new QrHistoryAdapter.OnHistoryActionListener() {
            @Override
            public void onItemClick(@NonNull QrHistoryEntity item) {
                QrResultSheetHelper.showResultSheet(
                        HistoryActivity.this,
                        binding.getRoot(),
                        item.rawValue,
                        getString(R.string.action_close),
                        null
                );
            }

            @Override
            public void onFavoriteToggle(@NonNull QrHistoryEntity item) {
                viewModel.toggleFavorite(item);
            }

            @Override
            public void onDeleteClick(@NonNull QrHistoryEntity item) {
                viewModel.deleteItem(item);
                Snackbar.make(binding.getRoot(), R.string.history_item_deleted, Snackbar.LENGTH_LONG)
                        .setAction(R.string.action_undo, v -> viewModel.restoreItem(item))
                        .show();
            }
        });

        binding.recyclerHistory.setLayoutManager(new LinearLayoutManager(this));
        binding.recyclerHistory.setAdapter(adapter);
    }

    private void setupFilters() {
        binding.chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.chipScanned) {
                viewModel.setFilter(HistoryViewModel.FilterMode.SCANNED);
            } else if (id == R.id.chipCreated) {
                viewModel.setFilter(HistoryViewModel.FilterMode.CREATED);
            } else if (id == R.id.chipFavorites) {
                viewModel.setFilter(HistoryViewModel.FilterMode.FAVORITES);
            } else {
                viewModel.setFilter(HistoryViewModel.FilterMode.ALL);
            }
        });
    }

    private void setupSearch() {
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                viewModel.setSearchQuery(s != null ? s.toString() : "");
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void observeHistory() {
        viewModel.getFilteredItems().observe(this, items -> {
            adapter.submitList(items);
            boolean empty = items == null || items.isEmpty();
            binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.recyclerHistory.setVisibility(empty ? View.GONE : View.VISIBLE);
        });
    }

    private void writeTextToUri(@NonNull Uri uri, @NonNull String content, int successMsgRes) {
        ioExecutor.execute(() -> {
            boolean ok;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    ok = false;
                } else {
                    out.write(content.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    ok = true;
                }
            } catch (IOException | SecurityException e) {
                ok = false;
            }
            final boolean success = ok;
            mainHandler.post(() -> showMessage(getString(
                    success ? successMsgRes : R.string.error_exporting_file
            )));
        });
    }

    private void restoreBackupFromUri(@NonNull Uri uri) {
        ioExecutor.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    mainHandler.post(() -> showMessage(getString(R.string.error_reading_backup)));
                    return;
                }
                String json = readAllUtf8(in);
                List<QrHistoryEntity> restored = QrExportUtils.parseJsonBackup(json);
                if (restored.isEmpty()) {
                    mainHandler.post(() -> showMessage(getString(R.string.restore_backup_empty)));
                    return;
                }
                viewModel.restoreAll(restored);
                mainHandler.post(() -> showMessage(getString(R.string.restore_backup_success, restored.size())));
            } catch (IOException | SecurityException e) {
                mainHandler.post(() -> showMessage(getString(R.string.error_reading_backup)));
            }
        });
    }

    @NonNull
    private String readAllUtf8(@NonNull InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int read;
        while ((read = in.read(chunk)) != -1) {
            buffer.write(chunk, 0, read);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    private void confirmClearAll() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.clear_history_title)
                .setMessage(R.string.clear_history_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_clear_all, (dialog, which) -> viewModel.clearAll())
                .show();
    }

    private void showMessage(@NonNull String message) {
        if (!isFinishing() && !isDestroyed()) {
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        if (ioExecutor != null) {
            ioExecutor.shutdownNow();
        }
    }
}
