package com.satyam.qrapp;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.satyam.qrapp.data.QrHistoryRepository;
import com.satyam.qrapp.data.local.QrHistoryEntity;
import com.satyam.qrapp.databinding.ActivityQrgeneratorBinding;
import com.google.android.material.snackbar.Snackbar;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class QRGenerator extends AppCompatActivity {

    private static final int CANVAS_QR_SIZE = 1024;
    private static final String SAVE_FOLDER_NAME = "SafeQR";
    private static final String SHARED_QR_DIR = "shared_qr";

    private enum ContentMode {
        TEXT, URL, EMAIL, PHONE, WIFI, UPI, VCARD
    }

    private ActivityQrgeneratorBinding binding;
    private ExecutorService executor;
    private QrHistoryRepository historyRepository;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private Bitmap qrBitmap;
    private Bitmap logoBitmap;
    private ContentMode currentMode = ContentMode.TEXT;
    private String wifiSecurity = "WPA";

    // Custom QR Designer state
    @ColorInt
    private int primaryColor = Color.parseColor("#0F172A");
    @ColorInt
    private int secondaryColor = Color.parseColor("#0F172A");
    private boolean useGradient = false;
    @ColorInt
    private int cardBackgroundColor = Color.WHITE;
    private QrDesignerUtils.DotStyle dotStyle = QrDesignerUtils.DotStyle.ROUNDED;
    private QrDesignerUtils.EyeStyle eyeStyle = QrDesignerUtils.EyeStyle.ROUNDED;
    private QrDesignerUtils.FrameStyle frameStyle = QrDesignerUtils.FrameStyle.BORDERED;

    @Nullable
    private String lastGeneratedPayload;
    @Nullable
    private String lastSvgContent;

    private final ActivityResultLauncher<String> legacyStoragePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    saveQRCode();
                } else {
                    showMessage(getString(R.string.storage_permission_denied));
                }
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> pickLogoLauncher =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) {
                    loadLogoBitmap(uri);
                }
            });

    private final ActivityResultLauncher<String> exportSvgLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("image/svg+xml"), uri -> {
                if (uri != null && lastSvgContent != null) {
                    writeSvgToUri(uri, lastSvgContent);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityQrgeneratorBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        executor = Executors.newSingleThreadExecutor();
        historyRepository = new QrHistoryRepository(this);

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        setupModeChips();
        setupWifiSecurityChips();
        setupDesignerControls();
        updateContrastStatus();
        updateActionButtonsEnabled(false);

        binding.btnAddLogo.setOnClickListener(v ->
                pickLogoLauncher.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));
        binding.btnRemoveLogo.setOnClickListener(v -> {
            if (logoBitmap != null && !logoBitmap.isRecycled()) {
                logoBitmap.recycle();
            }
            logoBitmap = null;
            binding.btnRemoveLogo.setVisibility(View.GONE);
            refreshPreviewIfGenerated();
        });

        binding.generateButton.setOnClickListener(v -> generateQRCode(true));
        binding.saveButton.setOnClickListener(v -> onSaveClicked());
        binding.shareButton.setOnClickListener(v -> shareQRCode());
        binding.exportSvgButton.setOnClickListener(v -> {
            if (lastSvgContent == null) {
                showMessage(getString(R.string.error_no_qr_generated));
                return;
            }
            exportSvgLauncher.launch("QRCode_Custom_" + System.currentTimeMillis() + ".svg");
        });
    }

    private void setupModeChips() {
        binding.chipGroupMode.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            binding.textInputLayout.setVisibility(View.GONE);
            binding.wifiContainer.setVisibility(View.GONE);
            binding.upiContainer.setVisibility(View.GONE);
            binding.vcardContainer.setVisibility(View.GONE);
            clearInputErrors();

            if (id == R.id.chipWifi) {
                currentMode = ContentMode.WIFI;
                binding.wifiContainer.setVisibility(View.VISIBLE);
            } else if (id == R.id.chipUpi) {
                currentMode = ContentMode.UPI;
                binding.upiContainer.setVisibility(View.VISIBLE);
            } else if (id == R.id.chipVCard) {
                currentMode = ContentMode.VCARD;
                binding.vcardContainer.setVisibility(View.VISIBLE);
            } else {
                binding.textInputLayout.setVisibility(View.VISIBLE);
                if (id == R.id.chipUrl) {
                    currentMode = ContentMode.URL;
                    binding.textInputLayout.setHint(R.string.hint_url);
                    binding.textField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
                } else if (id == R.id.chipEmail) {
                    currentMode = ContentMode.EMAIL;
                    binding.textInputLayout.setHint(R.string.hint_email);
                    binding.textField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
                } else if (id == R.id.chipPhone) {
                    currentMode = ContentMode.PHONE;
                    binding.textInputLayout.setHint(R.string.hint_phone);
                    binding.textField.setInputType(InputType.TYPE_CLASS_PHONE);
                } else {
                    currentMode = ContentMode.TEXT;
                    binding.textInputLayout.setHint(R.string.hint_text);
                    binding.textField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                }
            }
        });
    }

    private void clearInputErrors() {
        binding.textInputLayout.setError(null);
        binding.wifiSsidLayout.setError(null);
        binding.upiIdLayout.setError(null);
        binding.vcardNameLayout.setError(null);
    }

    private void setupWifiSecurityChips() {
        binding.chipGroupWifiSecurity.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.chipWep) {
                wifiSecurity = "WEP";
                binding.wifiPasswordLayout.setVisibility(View.VISIBLE);
            } else if (id == R.id.chipNoPass) {
                wifiSecurity = "nopass";
                binding.wifiPasswordLayout.setVisibility(View.GONE);
            } else {
                wifiSecurity = "WPA";
                binding.wifiPasswordLayout.setVisibility(View.VISIBLE);
            }
        });
    }

    private void setupDesignerControls() {
        binding.chipGroupColor.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.colorOcean) {
                primaryColor = Color.parseColor("#1D4ED8");
                secondaryColor = Color.parseColor("#0D9488");
                useGradient = true;
            } else if (id == R.id.colorSunset) {
                primaryColor = Color.parseColor("#BE123C");
                secondaryColor = Color.parseColor("#C2410C");
                useGradient = true;
            } else if (id == R.id.colorViolet) {
                primaryColor = Color.parseColor("#4338CA");
                secondaryColor = Color.parseColor("#7E22CE");
                useGradient = true;
            } else if (id == R.id.colorForest) {
                primaryColor = Color.parseColor("#065F46");
                secondaryColor = Color.parseColor("#0369A1");
                useGradient = true;
            } else if (id == R.id.colorAmber) {
                primaryColor = Color.parseColor("#F59E0B");
                secondaryColor = Color.parseColor("#F59E0B");
                useGradient = false;
            } else {
                primaryColor = Color.parseColor("#0F172A");
                secondaryColor = Color.parseColor("#0F172A");
                useGradient = false;
            }
            updateContrastStatus();
            refreshPreviewIfGenerated();
        });

        binding.chipGroupDotStyle.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.dotSquare) {
                dotStyle = QrDesignerUtils.DotStyle.SQUARE;
            } else if (id == R.id.dotDots) {
                dotStyle = QrDesignerUtils.DotStyle.DOTS;
            } else if (id == R.id.dotDiamond) {
                dotStyle = QrDesignerUtils.DotStyle.DIAMOND;
            } else {
                dotStyle = QrDesignerUtils.DotStyle.ROUNDED;
            }
            refreshPreviewIfGenerated();
        });

        binding.chipGroupEyeStyle.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.eyeSquare) {
                eyeStyle = QrDesignerUtils.EyeStyle.SQUARE;
            } else if (id == R.id.eyeCircle) {
                eyeStyle = QrDesignerUtils.EyeStyle.CIRCLE;
            } else {
                eyeStyle = QrDesignerUtils.EyeStyle.ROUNDED;
            }
            refreshPreviewIfGenerated();
        });

        binding.chipGroupCardBg.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.bgCream) {
                cardBackgroundColor = Color.parseColor("#FFFBEB");
            } else if (id == R.id.bgIce) {
                cardBackgroundColor = Color.parseColor("#EFF6FF");
            } else if (id == R.id.bgMint) {
                cardBackgroundColor = Color.parseColor("#ECFDF5");
            } else {
                cardBackgroundColor = Color.WHITE;
            }
            binding.cardPreview.setCardBackgroundColor(cardBackgroundColor);
            updateContrastStatus();
            refreshPreviewIfGenerated();
        });

        binding.chipGroupFrameStyle.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.frameMinimal) {
                frameStyle = QrDesignerUtils.FrameStyle.MINIMAL;
            } else if (id == R.id.frameBanner) {
                frameStyle = QrDesignerUtils.FrameStyle.BANNER;
            } else {
                frameStyle = QrDesignerUtils.FrameStyle.BORDERED;
            }
            refreshPreviewIfGenerated();
        });

        binding.cardLabelField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshPreviewIfGenerated();
            }
        });
    }

    @NonNull
    private QrDesignerUtils.DesignConfig buildDesignConfig() {
        return new QrDesignerUtils.DesignConfig(
                primaryColor,
                secondaryColor,
                useGradient,
                cardBackgroundColor,
                dotStyle,
                eyeStyle,
                frameStyle,
                textOf(binding.cardLabelField)
        );
    }

    private void updateContrastStatus() {
        QrDesignerUtils.DesignConfig config = buildDesignConfig();
        double ratio = QrDesignerUtils.worstCaseContrastRatio(config);
        boolean low = QrDesignerUtils.isLowContrast(config);
        binding.tvContrastStatus.setText(getString(
                low ? R.string.contrast_warning_format : R.string.contrast_good_format,
                ratio
        ));
        binding.tvContrastStatus.setTextColor(ContextCompat.getColor(
                this,
                low ? R.color.safety_caution_fg : R.color.safety_safe_fg
        ));
    }

    private void refreshPreviewIfGenerated() {
        if (lastGeneratedPayload != null) {
            renderQrBitmap(lastGeneratedPayload, false);
        }
    }

    private void loadLogoBitmap(@NonNull Uri uri) {
        executor.execute(() -> {
            try (InputStream stream = getContentResolver().openInputStream(uri)) {
                Bitmap decoded = BitmapFactory.decodeStream(stream);
                if (decoded == null) {
                    mainHandler.post(() -> showMessage(getString(R.string.error_loading_logo)));
                    return;
                }
                Bitmap scaled = Bitmap.createScaledBitmap(decoded, 220, 220, true);
                if (scaled != decoded) {
                    decoded.recycle();
                }
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        scaled.recycle();
                        return;
                    }
                    if (logoBitmap != null && !logoBitmap.isRecycled()) {
                        logoBitmap.recycle();
                    }
                    logoBitmap = scaled;
                    binding.btnRemoveLogo.setVisibility(View.VISIBLE);
                    refreshPreviewIfGenerated();
                });
            } catch (IOException | SecurityException | OutOfMemoryError e) {
                mainHandler.post(() -> showMessage(getString(R.string.error_loading_logo)));
            }
        });
    }

    private void generateQRCode(boolean recordInHistory) {
        String payload = buildPayloadFromInputs();
        if (payload == null) {
            return;
        }
        renderQrBitmap(payload, recordInHistory);
    }

    private void renderQrBitmap(@NonNull String payload, boolean recordInHistory) {
        clearInputErrors();
        binding.progressBar.setVisibility(View.VISIBLE);
        binding.generateButton.setEnabled(false);

        final QrDesignerUtils.DesignConfig config = buildDesignConfig();
        final Bitmap logoCopy = (logoBitmap != null && !logoBitmap.isRecycled())
                ? logoBitmap.copy(Bitmap.Config.ARGB_8888, false)
                : null;

        executor.execute(() -> {
            try {
                Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
                hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
                hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H);
                hints.put(EncodeHintType.MARGIN, 0);

                // Minimal native grid (1 cell per QR module) for crisp custom shapes & SVG
                BitMatrix gridMatrix = new QRCodeWriter().encode(
                        payload, BarcodeFormat.QR_CODE, 0, 0, hints
                );
                boolean[][] modules = toBooleanMatrix(gridMatrix);

                String svg = QrDesignerUtils.buildSvg(modules, config);
                Bitmap composed = composeCustomQrBitmap(modules, config, logoCopy);

                if (logoCopy != null) {
                    logoCopy.recycle();
                }

                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        composed.recycle();
                        return;
                    }
                    if (qrBitmap != null && !qrBitmap.isRecycled()) {
                        qrBitmap.recycle();
                    }
                    qrBitmap = composed;
                    lastGeneratedPayload = payload;
                    lastSvgContent = svg;

                    binding.qrPlaceholder.setVisibility(View.GONE);
                    binding.qrcode.setVisibility(View.VISIBLE);
                    binding.qrcode.setImageBitmap(qrBitmap);
                    binding.progressBar.setVisibility(View.GONE);
                    binding.generateButton.setEnabled(true);
                    updateActionButtonsEnabled(true);

                    if (recordInHistory) {
                        historyRepository.saveRecord(QrHistoryEntity.ACTION_CREATED, payload);
                    }
                });
            } catch (WriterException | IllegalArgumentException e) {
                if (logoCopy != null) {
                    logoCopy.recycle();
                }
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    binding.progressBar.setVisibility(View.GONE);
                    binding.generateButton.setEnabled(true);
                    showMessage(getString(R.string.error_generate_qr));
                });
            }
        });
    }

    @NonNull
    private Bitmap composeCustomQrBitmap(
            @NonNull boolean[][] modules,
            @NonNull QrDesignerUtils.DesignConfig config,
            @Nullable Bitmap logo
    ) {
        int gridSize = modules.length;
        int quietModules = 2;
        int outerPad = config.frameStyle == QrDesignerUtils.FrameStyle.MINIMAL ? 0 : 48;
        int totalWidth = CANVAS_QR_SIZE + outerPad * 2;
        String label = config.labelText.trim();
        boolean hasLabel = !label.isEmpty();
        int labelSpace = hasLabel
                ? (config.frameStyle == QrDesignerUtils.FrameStyle.BANNER ? 156 : 132)
                : 0;
        int totalHeight = CANVAS_QR_SIZE + outerPad * 2 + labelSpace;

        Bitmap bitmap = Bitmap.createBitmap(totalWidth, totalHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        // Background card
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(config.backgroundColor);
        canvas.drawRoundRect(new RectF(0f, 0f, totalWidth, totalHeight), 52f, 52f, bgPaint);

        // Foreground paint (solid or diagonal LinearGradient)
        Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fgPaint.setStyle(Paint.Style.FILL);
        if (config.useGradient) {
            fgPaint.setShader(new LinearGradient(
                    0f, 0f, totalWidth, totalHeight,
                    config.primaryColor, config.secondaryColor,
                    Shader.TileMode.CLAMP
            ));
        } else {
            fgPaint.setColor(config.primaryColor);
        }

        // Optional Bordered accent frame
        if (config.frameStyle == QrDesignerUtils.FrameStyle.BORDERED) {
            Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(16f);
            if (config.useGradient) {
                borderPaint.setShader(fgPaint.getShader());
            } else {
                borderPaint.setColor(config.primaryColor);
            }
            canvas.drawRoundRect(
                    new RectF(18f, 18f, totalWidth - 18f, totalHeight - 18f),
                    42f, 42f, borderPaint
            );
        }

        // Module geometry inside quiet zone
        float moduleSize = CANVAS_QR_SIZE / (float) (gridSize + quietModules * 2);
        float originX = outerPad + quietModules * moduleSize;
        float originY = outerPad + quietModules * moduleSize;

        for (int y = 0; y < gridSize; y++) {
            for (int x = 0; x < gridSize; x++) {
                if (!modules[y][x] || (gridSize >= 21 && QrDesignerUtils.isInFinderPattern(x, y, gridSize))) {
                    continue;
                }
                float left = originX + x * moduleSize;
                float top = originY + y * moduleSize;
                drawStyledModule(canvas, left, top, moduleSize, config.dotStyle, fgPaint);
            }
        }

        // Draw styled 7x7 finder eyes (always matched to card background cutout)
        if (gridSize >= 21) {
            drawFinderEye(canvas, originX, originY, moduleSize, fgPaint, bgPaint, config.eyeStyle);
            drawFinderEye(canvas, originX + (gridSize - 7) * moduleSize, originY, moduleSize, fgPaint, bgPaint, config.eyeStyle);
            drawFinderEye(canvas, originX, originY + (gridSize - 7) * moduleSize, moduleSize, fgPaint, bgPaint, config.eyeStyle);
        }

        // Optional center logo inside protective rounded badge
        if (logo != null) {
            float badgeSize = CANVAS_QR_SIZE * 0.22f;
            float left = (totalWidth - badgeSize) / 2f;
            float top = outerPad + (CANVAS_QR_SIZE - badgeSize) / 2f;
            RectF badgeRect = new RectF(left, top, left + badgeSize, top + badgeSize);

            Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgePaint.setColor(config.backgroundColor);
            canvas.drawRoundRect(badgeRect, 36f, 36f, badgePaint);

            float pad = badgeSize * 0.12f;
            RectF logoRect = new RectF(left + pad, top + pad, left + badgeSize - pad, top + badgeSize - pad);
            canvas.drawBitmap(logo, null, logoRect, new Paint(Paint.FILTER_BITMAP_FLAG));
        }

        // Optional printable label (Plain or bold Banner pill)
        if (hasLabel) {
            Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setFakeBoldText(true);
            textPaint.setTextSize(54f);

            if (config.frameStyle == QrDesignerUtils.FrameStyle.BANNER) {
                float bannerTop = outerPad + CANVAS_QR_SIZE + 12f;
                float bannerBottom = totalHeight - outerPad + 4f;
                float bannerSide = outerPad + 28f;
                RectF bannerRect = new RectF(bannerSide, bannerTop, totalWidth - bannerSide, bannerBottom);
                canvas.drawRoundRect(bannerRect, 36f, 36f, fgPaint);

                textPaint.setColor(Color.WHITE);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                float baseline = bannerRect.centerY() - (fm.ascent + fm.descent) / 2f;
                canvas.drawText(label, totalWidth / 2f, baseline, textPaint);
            } else {
                if (config.useGradient) {
                    textPaint.setShader(fgPaint.getShader());
                } else {
                    textPaint.setColor(config.primaryColor);
                }
                canvas.drawText(label, totalWidth / 2f, outerPad + CANVAS_QR_SIZE + 74f, textPaint);
            }
        }

        return bitmap;
    }

    private void drawStyledModule(
            @NonNull Canvas canvas,
            float left,
            float top,
            float size,
            @NonNull QrDesignerUtils.DotStyle style,
            @NonNull Paint paint
    ) {
        switch (style) {
            case DOTS: {
                float r = size * 0.44f;
                canvas.drawCircle(left + size / 2f, top + size / 2f, r, paint);
                break;
            }
            case ROUNDED: {
                float pad = size * 0.06f;
                float corner = size * 0.28f;
                canvas.drawRoundRect(
                        new RectF(left + pad, top + pad, left + size - pad, top + size - pad),
                        corner, corner, paint
                );
                break;
            }
            case DIAMOND: {
                float cx = left + size / 2f;
                float cy = top + size / 2f;
                Path path = new Path();
                path.moveTo(cx, top);
                path.lineTo(left + size, cy);
                path.lineTo(cx, top + size);
                path.lineTo(left, cy);
                path.close();
                canvas.drawPath(path, paint);
                break;
            }
            case SQUARE:
            default:
                canvas.drawRect(left, top, left + size + 0.4f, top + size + 0.4f, paint);
                break;
        }
    }

    private void drawFinderEye(
            @NonNull Canvas canvas,
            float x,
            float y,
            float m,
            @NonNull Paint fgPaint,
            @NonNull Paint bgPaint,
            @NonNull QrDesignerUtils.EyeStyle eyeStyle
    ) {
        float outer = 7f * m;
        float cut = 5f * m;
        float core = 3f * m;

        if (eyeStyle == QrDesignerUtils.EyeStyle.CIRCLE) {
            float cx = x + outer / 2f;
            float cy = y + outer / 2f;
            canvas.drawCircle(cx, cy, outer / 2f, fgPaint);
            canvas.drawCircle(cx, cy, cut / 2f, bgPaint);
            canvas.drawCircle(cx, cy, core / 2f, fgPaint);
        } else {
            float outerRx = eyeStyle == QrDesignerUtils.EyeStyle.ROUNDED ? m * 1.8f : 0f;
            float cutRx = eyeStyle == QrDesignerUtils.EyeStyle.ROUNDED ? m * 1.2f : 0f;
            float coreRx = eyeStyle == QrDesignerUtils.EyeStyle.ROUNDED ? m * 0.9f : 0f;
            canvas.drawRoundRect(new RectF(x, y, x + outer, y + outer), outerRx, outerRx, fgPaint);
            canvas.drawRoundRect(new RectF(x + m, y + m, x + m + cut, y + m + cut), cutRx, cutRx, bgPaint);
            canvas.drawRoundRect(new RectF(x + 2 * m, y + 2 * m, x + 2 * m + core, y + 2 * m + core), coreRx, coreRx, fgPaint);
        }
    }

    @NonNull
    private boolean[][] toBooleanMatrix(@NonNull BitMatrix matrix) {
        int h = matrix.getHeight();
        int w = matrix.getWidth();
        boolean[][] out = new boolean[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out[y][x] = matrix.get(x, y);
            }
        }
        return out;
    }

    @Nullable
    private String buildPayloadFromInputs() {
        switch (currentMode) {
            case WIFI: {
                String ssid = textOf(binding.wifiSsidField);
                String password = rawTextOf(binding.wifiPasswordField);
                String payload = QrPayloadBuilder.buildWifi(ssid, password, wifiSecurity);
                if (payload == null) {
                    binding.wifiSsidLayout.setError(getString(R.string.error_empty_ssid));
                }
                return payload;
            }
            case UPI: {
                String payload = QrPayloadBuilder.buildUpi(
                        textOf(binding.upiIdField),
                        textOf(binding.upiNameField),
                        textOf(binding.upiAmountField),
                        textOf(binding.upiNoteField)
                );
                if (payload == null) {
                    binding.upiIdLayout.setError(getString(R.string.error_invalid_upi));
                }
                return payload;
            }
            case VCARD: {
                String payload = QrPayloadBuilder.buildVCard(
                        textOf(binding.vcardNameField),
                        textOf(binding.vcardPhoneField),
                        textOf(binding.vcardEmailField),
                        textOf(binding.vcardCompanyField),
                        textOf(binding.vcardWebsiteField)
                );
                if (payload == null) {
                    binding.vcardNameLayout.setError(getString(R.string.error_empty_vcard_name));
                }
                return payload;
            }
            default: {
                String rawInput = textOf(binding.textField);
                if (TextUtils.isEmpty(rawInput)) {
                    binding.textInputLayout.setError(getString(R.string.error_empty_input));
                    return null;
                }
                if (currentMode == ContentMode.URL) {
                    String url = QrPayloadBuilder.buildUrl(rawInput);
                    if (url == null) {
                        binding.textInputLayout.setError(getString(R.string.error_invalid_url));
                    }
                    return url;
                } else if (currentMode == ContentMode.EMAIL) {
                    String email = QrPayloadBuilder.buildEmail(rawInput);
                    if (email == null) {
                        binding.textInputLayout.setError(getString(R.string.error_invalid_email));
                    }
                    return email;
                } else if (currentMode == ContentMode.PHONE) {
                    String phone = QrPayloadBuilder.buildPhone(rawInput);
                    if (phone == null) {
                        binding.textInputLayout.setError(getString(R.string.error_invalid_phone));
                    }
                    return phone;
                }
                return rawInput;
            }
        }
    }

    @NonNull
    private String textOf(@NonNull android.widget.EditText field) {
        return field.getText() != null ? field.getText().toString().trim() : "";
    }

    @NonNull
    private String rawTextOf(@NonNull android.widget.EditText field) {
        return field.getText() != null ? field.getText().toString() : "";
    }

    private void writeSvgToUri(@NonNull Uri uri, @NonNull String svgContent) {
        executor.execute(() -> {
            boolean ok;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    ok = false;
                } else {
                    out.write(svgContent.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    ok = true;
                }
            } catch (IOException | SecurityException e) {
                ok = false;
            }
            final boolean success = ok;
            mainHandler.post(() -> showMessage(getString(
                    success ? R.string.svg_exported_success : R.string.error_exporting_file
            )));
        });
    }

    private void onSaveClicked() {
        if (qrBitmap == null) {
            showMessage(getString(R.string.error_no_qr_generated));
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE);
                return;
            }
        }
        saveQRCode();
    }

    private void saveQRCode() {
        if (qrBitmap == null || qrBitmap.isRecycled()) {
            showMessage(getString(R.string.error_no_qr_generated));
            return;
        }
        final Bitmap bitmapToSave = qrBitmap.copy(Bitmap.Config.ARGB_8888, false);
        updateActionButtonsEnabled(false);

        executor.execute(() -> {
            Uri savedUri = null;
            boolean success;
            try {
                savedUri = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                        ? saveWithMediaStore(bitmapToSave)
                        : saveLegacy(bitmapToSave);
                success = savedUri != null;
            } catch (IOException | SecurityException e) {
                success = false;
            } finally {
                bitmapToSave.recycle();
            }

            final boolean finalSuccess = success;
            final Uri finalUri = savedUri;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                updateActionButtonsEnabled(qrBitmap != null && !qrBitmap.isRecycled());
                if (finalSuccess && finalUri != null) {
                    Snackbar.make(binding.getRoot(), R.string.qr_saved_success, Snackbar.LENGTH_LONG)
                            .setAction(R.string.action_view, v -> openSavedImage(finalUri))
                            .show();
                } else {
                    showMessage(getString(R.string.error_saving_qr));
                }
            });
        });
    }

    private Uri saveWithMediaStore(@NonNull Bitmap bitmap) throws IOException {
        String fileName = "QRCode_Custom_" + System.currentTimeMillis() + ".png";
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + SAVE_FOLDER_NAME);
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        ContentResolver resolver = getContentResolver();
        Uri imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (imageUri == null) {
            throw new IOException("Failed to create MediaStore entry");
        }
        try (OutputStream out = resolver.openOutputStream(imageUri)) {
            if (out == null || !bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw new IOException("Failed to write QR bitmap");
            }
        } catch (IOException e) {
            resolver.delete(imageUri, null, null);
            throw e;
        }
        values.clear();
        values.put(MediaStore.Images.Media.IS_PENDING, 0);
        resolver.update(imageUri, values, null, null);
        return imageUri;
    }

    private Uri saveLegacy(@NonNull Bitmap bitmap) throws IOException {
        File picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
        File appDir = new File(picturesDir, SAVE_FOLDER_NAME);
        if (!appDir.exists() && !appDir.mkdirs()) {
            throw new IOException("Failed to create output directory");
        }
        File file = new File(appDir, "QRCode_Custom_" + System.currentTimeMillis() + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw new IOException("Failed to compress QR bitmap");
            }
            out.flush();
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DATA, file.getAbsolutePath());
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        return uri != null ? uri : Uri.fromFile(file);
    }

    private void shareQRCode() {
        if (qrBitmap == null || qrBitmap.isRecycled()) {
            showMessage(getString(R.string.error_no_qr_generated));
            return;
        }
        final Bitmap bitmapToShare = qrBitmap.copy(Bitmap.Config.ARGB_8888, false);
        updateActionButtonsEnabled(false);

        executor.execute(() -> {
            File cacheDir = new File(getCacheDir(), SHARED_QR_DIR);
            if (!cacheDir.exists() && !cacheDir.mkdirs()) {
                bitmapToShare.recycle();
                mainHandler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        updateActionButtonsEnabled(true);
                        showMessage(getString(R.string.error_sharing_qr));
                    }
                });
                return;
            }
            File sharedFile = new File(cacheDir, "shared_qr.png");
            boolean written;
            try (FileOutputStream out = new FileOutputStream(sharedFile)) {
                written = bitmapToShare.compress(Bitmap.CompressFormat.PNG, 100, out);
                out.flush();
            } catch (IOException e) {
                written = false;
            } finally {
                bitmapToShare.recycle();
            }

            final boolean success = written;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                updateActionButtonsEnabled(qrBitmap != null && !qrBitmap.isRecycled());
                if (!success) {
                    showMessage(getString(R.string.error_sharing_qr));
                    return;
                }
                Uri contentUri = FileProvider.getUriForFile(
                        this, getPackageName() + ".fileprovider", sharedFile
                );
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("image/png");
                shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(shareIntent, getString(R.string.share_qr_title)));
            });
        });
    }

    private void openSavedImage(@NonNull Uri uri) {
        Intent viewIntent = new Intent(Intent.ACTION_VIEW);
        viewIntent.setDataAndType(uri, "image/png");
        viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(viewIntent);
        } catch (Exception e) {
            showMessage(getString(R.string.error_no_gallery_app));
        }
    }

    private void updateActionButtonsEnabled(boolean enabled) {
        binding.saveButton.setEnabled(enabled);
        binding.shareButton.setEnabled(enabled);
        binding.exportSvgButton.setEnabled(enabled);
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
        if (executor != null) {
            executor.shutdownNow();
        }
        if (qrBitmap != null && !qrBitmap.isRecycled()) {
            qrBitmap.recycle();
            qrBitmap = null;
        }
        if (logoBitmap != null && !logoBitmap.isRecycled()) {
            logoBitmap.recycle();
            logoBitmap = null;
        }
    }
}
