package com.satyam.qrapp;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.media.Image;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.Preview;
import androidx.camera.core.TorchState;
import androidx.camera.core.ZoomState;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.satyam.qrapp.data.AppPreferences;
import com.satyam.qrapp.data.QrHistoryRepository;
import com.satyam.qrapp.data.local.QrHistoryEntity;
import com.satyam.qrapp.databinding.ActivityScanBinding;
import com.satyam.qrapp.databinding.BottomSheetBatchBinding;
import com.satyam.qrapp.ui.QrResultSheetHelper;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.snackbar.Snackbar;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class ScanActivity extends AppCompatActivity {

    private static final long BATCH_COOLDOWN_MS = 1200L;

    private ActivityScanBinding binding;
    private ExecutorService cameraExecutor;
    private BarcodeScanner barcodeScanner;
    private QrHistoryRepository historyRepository;
    private AppPreferences prefs;
    private ProcessCameraProvider cameraProvider;
    private Camera activeCamera;
    private ScaleGestureDetector scaleGestureDetector;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private int lensFacing = CameraSelector.LENS_FACING_BACK;
    private boolean isTorchEnabled = false;
    private boolean isResultSheetShowing = false;
    private boolean isBatchMode = false;
    private long lastBatchFeedbackMs = 0L;
    private final Set<String> batchItems = new LinkedHashSet<>();
    private final AtomicBoolean isProcessingFrame = new AtomicBoolean(false);
    private BottomSheetDialog resultDialog;
    private BottomSheetDialog batchDialog;

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    showCameraUi();
                    startCamera();
                } else {
                    boolean permanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
                            this, Manifest.permission.CAMERA);
                    showPermissionDeniedUi(permanentlyDenied);
                }
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) {
                    scanImageFromUri(uri);
                }
            });

    private final ActivityResultLauncher<String> exportBatchCsvLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"), uri -> {
                if (uri != null) {
                    String csv = QrExportUtils.batchToCsv(new ArrayList<>(batchItems));
                    writeTextToUri(uri, csv, R.string.export_csv_success);
                }
            });

    private final ActivityResultLauncher<String> exportBatchJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
                if (uri != null) {
                    String json = QrExportUtils.batchToJson(new ArrayList<>(batchItems));
                    writeTextToUri(uri, json, R.string.export_json_success);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(
                this,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.dark(Color.TRANSPARENT)
        );
        binding = ActivityScanBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = new AppPreferences(this);
        historyRepository = new QrHistoryRepository(this);
        lensFacing = prefs.isUseFrontCamera()
                ? CameraSelector.LENS_FACING_FRONT
                : CameraSelector.LENS_FACING_BACK;

        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            return insets;
        });
        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomControls, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int baseBottom = getResources().getDimensionPixelSize(R.dimen.scanner_bottom_padding);
            v.setPadding(bars.left, 0, bars.right, bars.bottom + baseBottom);
            return insets;
        });

        cameraExecutor = Executors.newSingleThreadExecutor();
        int formats = prefs.isQrOnlyMode() ? Barcode.FORMAT_QR_CODE : Barcode.FORMAT_ALL_FORMATS;
        BarcodeScannerOptions options = new BarcodeScannerOptions.Builder()
                .setBarcodeFormats(formats)
                .build();
        barcodeScanner = BarcodeScanning.getClient(options);

        setupControls();
        setupGestures();
        updateBatchUi();

        if (hasCameraPermission()) {
            showCameraUi();
            startCamera();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void setupControls() {
        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnBatchToggle.setOnClickListener(v -> {
            isBatchMode = !isBatchMode;
            updateBatchUi();
        });

        binding.btnBatchSummary.setOnClickListener(v -> showBatchSheet());

        binding.btnFlash.setOnClickListener(v -> toggleTorch());

        binding.btnSwitchCamera.setOnClickListener(v -> {
            lensFacing = (lensFacing == CameraSelector.LENS_FACING_BACK)
                    ? CameraSelector.LENS_FACING_FRONT
                    : CameraSelector.LENS_FACING_BACK;
            isTorchEnabled = false;
            updateTorchButton();
            if (cameraProvider != null) {
                bindCameraUseCases(cameraProvider);
            }
        });

        binding.btnImport.setOnClickListener(v -> openGalleryPicker());
        binding.btnGrantPermission.setOnClickListener(v ->
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA));
        binding.btnOpenSettings.setOnClickListener(v -> openAppSettings());
        binding.btnImportFromDenied.setOnClickListener(v -> openGalleryPicker());
    }

    private void updateBatchUi() {
        binding.btnBatchToggle.setText(isBatchMode ? R.string.batch_mode_on : R.string.batch_mode_off);
        int bgColor = isBatchMode
                ? ContextCompat.getColor(this, R.color.scanner_accent)
                : ContextCompat.getColor(this, R.color.scanner_control_bg);
        int fgColor = isBatchMode ? Color.parseColor("#0B1220") : Color.WHITE;
        binding.btnBatchToggle.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        binding.btnBatchToggle.setTextColor(fgColor);
        binding.btnBatchToggle.setIconTint(ColorStateList.valueOf(fgColor));

        if (isBatchMode && !batchItems.isEmpty()) {
            binding.btnBatchSummary.setVisibility(View.VISIBLE);
            binding.btnBatchSummary.setText(getString(R.string.batch_pill_format, batchItems.size()));
        } else {
            binding.btnBatchSummary.setVisibility(View.GONE);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupGestures() {
        scaleGestureDetector = new ScaleGestureDetector(
                this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(@NonNull ScaleGestureDetector detector) {
                        if (activeCamera == null) {
                            return false;
                        }
                        ZoomState zoomState = activeCamera.getCameraInfo().getZoomState().getValue();
                        if (zoomState == null) {
                            return false;
                        }
                        float targetRatio = zoomState.getZoomRatio() * detector.getScaleFactor();
                        float clamped = Math.max(
                                zoomState.getMinZoomRatio(),
                                Math.min(targetRatio, zoomState.getMaxZoomRatio())
                        );
                        activeCamera.getCameraControl().setZoomRatio(clamped);
                        return true;
                    }
                }
        );

        binding.viewFinder.setOnTouchListener((view, event) -> {
            scaleGestureDetector.onTouchEvent(event);
            if (event.getAction() == MotionEvent.ACTION_UP && !scaleGestureDetector.isInProgress()) {
                triggerTapToFocus(event.getX(), event.getY());
            }
            return true;
        });
    }

    private void triggerTapToFocus(float x, float y) {
        if (activeCamera == null) {
            return;
        }
        MeteringPoint point = binding.viewFinder.getMeteringPointFactory().createPoint(x, y);
        FocusMeteringAction action = new FocusMeteringAction.Builder(point)
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build();
        activeCamera.getCameraControl().startFocusAndMetering(action);
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                cameraProvider = cameraProviderFuture.get();
                bindCameraUseCases(cameraProvider);
            } catch (ExecutionException | InterruptedException e) {
                showMessage(getString(R.string.error_camera_start));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void bindCameraUseCases(@NonNull ProcessCameraProvider provider) {
        CameraSelector cameraSelector = new CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build();

        if (!hasCamera(provider, cameraSelector)) {
            CameraSelector fallback = CameraSelector.DEFAULT_BACK_CAMERA;
            if (hasCamera(provider, fallback)) {
                lensFacing = CameraSelector.LENS_FACING_BACK;
                cameraSelector = fallback;
            } else {
                showNoCameraUi();
                return;
            }
        }

        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(binding.viewFinder.getSurfaceProvider());

        ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();
        imageAnalysis.setAnalyzer(cameraExecutor, this::analyzeImageProxy);

        if (activeCamera != null) {
            activeCamera.getCameraInfo().getTorchState().removeObservers(this);
        }
        provider.unbindAll();
        try {
            activeCamera = provider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);
            boolean hasFlash = activeCamera.getCameraInfo().hasFlashUnit();
            binding.btnFlash.setEnabled(true);
            binding.btnFlash.setAlpha(hasFlash ? 1f : 0.45f);
            isTorchEnabled = false;
            observeTorchState(activeCamera);
            updateTorchButton();

            boolean hasBothCameras = hasCamera(provider, CameraSelector.DEFAULT_BACK_CAMERA)
                    && hasCamera(provider, CameraSelector.DEFAULT_FRONT_CAMERA);
            binding.btnSwitchCamera.setVisibility(hasBothCameras ? View.VISIBLE : View.GONE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            showMessage(getString(R.string.error_camera_start));
        }
    }

    private void observeTorchState(@NonNull Camera camera) {
        camera.getCameraInfo().getTorchState().observe(this, torchState -> {
            isTorchEnabled = (torchState != null && torchState == TorchState.ON);
            updateTorchButton();
        });
    }

    private boolean hasCamera(@NonNull ProcessCameraProvider provider, @NonNull CameraSelector selector) {
        try {
            return provider.hasCamera(selector);
        } catch (Exception e) {
            return false;
        }
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void analyzeImageProxy(@NonNull ImageProxy imageProxy) {
        if (isResultSheetShowing || !isProcessingFrame.compareAndSet(false, true)) {
            imageProxy.close();
            return;
        }

        Image mediaImage = imageProxy.getImage();
        if (mediaImage == null) {
            isProcessingFrame.set(false);
            imageProxy.close();
            return;
        }

        InputImage image = InputImage.fromMediaImage(
                mediaImage,
                imageProxy.getImageInfo().getRotationDegrees()
        );

        barcodeScanner.process(image)
                .addOnSuccessListener(this::handleBarcodes)
                .addOnCompleteListener(task -> {
                    isProcessingFrame.set(false);
                    imageProxy.close();
                });
    }

    private void handleBarcodes(@NonNull List<Barcode> barcodes) {
        if (isResultSheetShowing || isFinishing() || isDestroyed()) {
            return;
        }

        for (Barcode barcode : barcodes) {
            String rawValue = barcode.getRawValue();
            if (rawValue != null && !rawValue.trim().isEmpty()) {
                String cleaned = rawValue.trim();
                if (isBatchMode) {
                    handleBatchScan(cleaned);
                } else {
                    if (prefs.isVibrateOnScan()) {
                        binding.getRoot().performHapticFeedback(HapticFeedbackConstants.CONFIRM);
                    }
                    if (prefs.isAutoCopyEnabled()) {
                        copySilently(cleaned);
                    }
                    showScanResultSheet(cleaned);
                }
                break;
            }
        }
    }

    private void handleBatchScan(@NonNull String rawValue) {
        long now = System.currentTimeMillis();
        if (batchItems.contains(rawValue)) {
            if (now - lastBatchFeedbackMs > BATCH_COOLDOWN_MS) {
                lastBatchFeedbackMs = now;
                showMessage(getString(R.string.batch_duplicate_toast));
            }
            return;
        }

        batchItems.add(rawValue);
        lastBatchFeedbackMs = now;
        if (prefs.isVibrateOnScan()) {
            binding.getRoot().performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        }
        historyRepository.saveRecord(QrHistoryEntity.ACTION_SCANNED, rawValue);
        updateBatchUi();

        String preview = rawValue.length() > 32 ? rawValue.substring(0, 32) + "…" : rawValue;
        showMessage(getString(R.string.batch_added_toast, batchItems.size(), preview));
    }

    private void showBatchSheet() {
        if (batchItems.isEmpty()) {
            showMessage(getString(R.string.batch_empty_message));
            return;
        }
        isResultSheetShowing = true;
        binding.scannerOverlay.stopAnimation();

        if (batchDialog != null && batchDialog.isShowing()) {
            batchDialog.dismiss();
        }
        batchDialog = new BottomSheetDialog(this);
        BottomSheetBatchBinding sheet = BottomSheetBatchBinding.inflate(getLayoutInflater());
        batchDialog.setContentView(sheet.getRoot());

        sheet.tvBatchTitle.setText(getString(R.string.batch_sheet_title, batchItems.size()));
        StringBuilder sb = new StringBuilder();
        int idx = 1;
        for (String item : batchItems) {
            if (idx > 1) {
                sb.append('\n');
            }
            sb.append(idx).append(". ").append(item);
            idx++;
        }
        sheet.tvBatchItems.setText(sb.toString());

        sheet.btnExportBatchCsv.setOnClickListener(v ->
                exportBatchCsvLauncher.launch("qr_batch_" + System.currentTimeMillis() + ".csv"));
        sheet.btnExportBatchJson.setOnClickListener(v ->
                exportBatchJsonLauncher.launch("qr_batch_" + System.currentTimeMillis() + ".json"));
        sheet.btnClearBatch.setOnClickListener(v -> {
            batchItems.clear();
            updateBatchUi();
            if (batchDialog != null) {
                batchDialog.dismiss();
            }
        });

        batchDialog.setOnDismissListener(d -> {
            isResultSheetShowing = false;
            if (binding != null) {
                binding.scannerOverlay.startAnimation();
            }
        });
        batchDialog.show();
    }

    private void showScanResultSheet(@NonNull String rawValue) {
        isResultSheetShowing = true;
        binding.scannerOverlay.stopAnimation();
        historyRepository.saveRecord(QrHistoryEntity.ACTION_SCANNED, rawValue);

        if (resultDialog != null && resultDialog.isShowing()) {
            resultDialog.dismiss();
        }

        resultDialog = QrResultSheetHelper.showResultSheet(
                this,
                binding.getRoot(),
                rawValue,
                getString(R.string.action_scan_again),
                () -> {
                    isResultSheetShowing = false;
                    if (binding != null) {
                        binding.scannerOverlay.startAnimation();
                    }
                }
        );
    }

    private void copySilently(@NonNull String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text));
        }
    }

    private void writeTextToUri(@NonNull Uri uri, @NonNull String content, int successMsgRes) {
        cameraExecutor.execute(() -> {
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

    private void toggleTorch() {
        if (activeCamera == null) {
            showMessage(getString(R.string.error_camera_start));
            return;
        }
        if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
            showMessage(getString(R.string.error_flash_front_camera));
            return;
        }
        if (!activeCamera.getCameraInfo().hasFlashUnit()) {
            showMessage(getString(R.string.error_flash_unavailable));
            return;
        }

        boolean targetState = !isTorchEnabled;
        ListenableFuture<Void> future = activeCamera.getCameraControl().enableTorch(targetState);
        future.addListener(() -> {
            try {
                future.get();
                isTorchEnabled = targetState;
                updateTorchButton();
            } catch (ExecutionException | InterruptedException e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                String detail = cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();
                showMessage(getString(R.string.error_flash_failed, detail));
                updateTorchButton();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void updateTorchButton() {
        binding.btnFlash.setIconResource(
                isTorchEnabled ? R.drawable.ic_flash_on : R.drawable.ic_flash_off
        );
        int bgColor = isTorchEnabled
                ? ContextCompat.getColor(this, R.color.scanner_accent)
                : ContextCompat.getColor(this, R.color.scanner_control_bg);
        int iconColor = isTorchEnabled ? Color.parseColor("#0B1220") : Color.WHITE;
        binding.btnFlash.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        binding.btnFlash.setIconTint(ColorStateList.valueOf(iconColor));
        binding.btnFlash.setContentDescription(getString(
                isTorchEnabled ? R.string.cd_flash_off : R.string.cd_flash_on
        ));
    }

    private void openGalleryPicker() {
        pickImageLauncher.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private void scanImageFromUri(@NonNull Uri imageUri) {
        try {
            InputImage image = InputImage.fromFilePath(this, imageUri);
            barcodeScanner.process(image)
                    .addOnSuccessListener(barcodes -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (barcodes.isEmpty()) {
                            showMessage(getString(R.string.no_qr_found_in_image));
                            return;
                        }
                        handleBarcodes(barcodes);
                    })
                    .addOnFailureListener(e -> showMessage(getString(R.string.error_reading_image)));
        } catch (IOException e) {
            showMessage(getString(R.string.error_reading_image));
        }
    }

    private void showCameraUi() {
        binding.permissionContainer.setVisibility(View.GONE);
        binding.viewFinder.setVisibility(View.VISIBLE);
        binding.scannerOverlay.setVisibility(View.VISIBLE);
        binding.bottomControls.setVisibility(View.VISIBLE);
        binding.btnBatchToggle.setVisibility(View.VISIBLE);
        binding.btnFlash.setVisibility(View.VISIBLE);
        binding.btnSwitchCamera.setVisibility(View.VISIBLE);
    }

    private void showPermissionDeniedUi(boolean permanentlyDenied) {
        binding.viewFinder.setVisibility(View.GONE);
        binding.scannerOverlay.setVisibility(View.GONE);
        binding.bottomControls.setVisibility(View.GONE);
        binding.btnBatchToggle.setVisibility(View.GONE);
        binding.btnFlash.setVisibility(View.GONE);
        binding.btnSwitchCamera.setVisibility(View.GONE);
        binding.permissionContainer.setVisibility(View.VISIBLE);

        binding.btnGrantPermission.setVisibility(permanentlyDenied ? View.GONE : View.VISIBLE);
        binding.btnOpenSettings.setVisibility(permanentlyDenied ? View.VISIBLE : View.GONE);
        binding.tvPermissionMessage.setText(permanentlyDenied
                ? R.string.camera_permission_permanently_denied
                : R.string.camera_permission_rationale);
    }

    private void showNoCameraUi() {
        binding.viewFinder.setVisibility(View.GONE);
        binding.scannerOverlay.setVisibility(View.GONE);
        binding.bottomControls.setVisibility(View.GONE);
        binding.btnBatchToggle.setVisibility(View.GONE);
        binding.btnFlash.setVisibility(View.GONE);
        binding.btnSwitchCamera.setVisibility(View.GONE);
        binding.permissionContainer.setVisibility(View.VISIBLE);
        binding.btnGrantPermission.setVisibility(View.GONE);
        binding.btnOpenSettings.setVisibility(View.GONE);
        binding.tvPermissionMessage.setText(R.string.error_no_camera);
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }

    private void showMessage(@NonNull String message) {
        if (!isFinishing() && !isDestroyed()) {
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (activeCamera != null && isTorchEnabled) {
            activeCamera.getCameraControl().enableTorch(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasCameraPermission() && binding.permissionContainer.getVisibility() == View.VISIBLE) {
            showCameraUi();
            startCamera();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        if (resultDialog != null && resultDialog.isShowing()) {
            resultDialog.dismiss();
            resultDialog = null;
        }
        if (batchDialog != null && batchDialog.isShowing()) {
            batchDialog.dismiss();
            batchDialog = null;
        }
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
        if (barcodeScanner != null) {
            barcodeScanner.close();
        }
    }
}
