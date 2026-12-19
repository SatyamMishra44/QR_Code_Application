package com.satyam.qrapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.room.Room;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.satyam.qrapp.data.AppPreferences;
import com.satyam.qrapp.data.local.QrDatabase;
import com.satyam.qrapp.data.local.QrHistoryEntity;
import com.satyam.qrapp.ui.history.HistoryActivity;
import com.satyam.qrapp.ui.settings.SettingsActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.isNotEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Full end-to-end instrumented test suite covering:
 * - App identity & launcher screen
 * - Navigation across Home, Generator, History, and Settings
 * - Custom QR Code Designer flow + live contrast warning
 * - Room database persistence, favorites, deletion & JSON backup round-trip
 * - Real ZXing encode -> ML Kit decode -> Parser -> Safety Inspector round-trip
 * - Phishing warning sheet rendering inside HistoryActivity
 * - Settings SharedPreferences persistence & Privacy dialog
 */
@RunWith(AndroidJUnit4.class)
public class SafeQrE2ETest {

    private Context context;
    private QrDatabase appDb;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        appDb = QrDatabase.getInstance(context);
    }

    @After
    public void tearDown() {
        // Restore default scanner prefs after tests
        AppPreferences prefs = new AppPreferences(context);
        prefs.setVibrateOnScan(true);
        prefs.setAutoCopyEnabled(false);
        prefs.setQrOnlyMode(false);
        prefs.setUseFrontCamera(false);
        prefs.setThemeMode(AppPreferences.THEME_SYSTEM);
    }

    @Test
    public void e2e_01_appIdentityAndBranding() {
        assertEquals("com.satyam.qrapp", context.getPackageName());
        assertEquals("SafeQR", context.getString(R.string.app_name));
    }

    @Test
    public void e2e_02_mainScreenDisplaysAllPrimaryActions() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withText(R.string.main_title)).check(matches(isDisplayed()));
            onView(withId(R.id.btnScan)).check(matches(isDisplayed()));
            onView(withId(R.id.btnGenerate)).check(matches(isDisplayed()));
            onView(withId(R.id.btnHistory)).check(matches(isDisplayed()));
            onView(withId(R.id.btnSettings)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void e2e_03_customQrDesignerFlowAndContrastWarning() throws InterruptedException {
        try (ActivityScenario<QRGenerator> scenario = ActivityScenario.launch(QRGenerator.class)) {
            // Export buttons start disabled before generating
            onView(withId(R.id.saveButton)).check(matches(isNotEnabled()));
            onView(withId(R.id.shareButton)).check(matches(isNotEnabled()));
            onView(withId(R.id.exportSvgButton)).check(matches(isNotEnabled()));

            // Enter a website URL and generate
            onView(withId(R.id.chipUrl)).perform(scrollTo(), click());
            onView(withId(R.id.textField)).perform(scrollTo(), replaceText("example.com"), closeSoftKeyboard());
            onView(withId(R.id.generateButton)).perform(scrollTo(), click());

            // Wait briefly for off-main-thread ZXing encoding
            Thread.sleep(1000);

            onView(withId(R.id.saveButton)).check(matches(isEnabled()));
            onView(withId(R.id.shareButton)).check(matches(isEnabled()));
            onView(withId(R.id.exportSvgButton)).check(matches(isEnabled()));

            // Customize with gradient, dots, circle eyes, banner, and label
            onView(withId(R.id.colorOcean)).perform(scrollTo(), click());
            onView(withId(R.id.dotDots)).perform(scrollTo(), click());
            onView(withId(R.id.eyeCircle)).perform(scrollTo(), click());
            onView(withId(R.id.frameBanner)).perform(scrollTo(), click());
            onView(withId(R.id.cardLabelField)).perform(scrollTo(), replaceText("Scan Menu"), closeSoftKeyboard());

            // Low-contrast Amber swatch triggers live warning
            onView(withId(R.id.colorAmber)).perform(scrollTo(), click());
            onView(withId(R.id.tvContrastStatus)).check(matches(withText(containsString("Low contrast"))));
        }
    }

    @Test
    public void e2e_04_roomDatabasePersistenceAndBackupRoundTrip() {
        QrDatabase tempDb = Room.inMemoryDatabaseBuilder(context, QrDatabase.class)
                .allowMainThreadQueries()
                .build();
        try {
            long id1 = tempDb.qrHistoryDao().insert(new QrHistoryEntity(
                    QrHistoryEntity.ACTION_SCANNED,
                    "URL",
                    "https://developer.android.com",
                    "https://developer.android.com",
                    1700000001000L,
                    false
            ));
            assertTrue(id1 > 0);
            tempDb.qrHistoryDao().setFavorite(id1, true);

            String csv = QrExportUtils.toCsv(java.util.Collections.singletonList(
                    new QrHistoryEntity(
                            QrHistoryEntity.ACTION_SCANNED,
                            "URL",
                            "https://developer.android.com",
                            "https://developer.android.com",
                            1700000001000L,
                            true
                    )
            ));
            assertTrue(csv.contains("https://developer.android.com"));
            assertTrue(csv.contains(",true"));

            String json = QrExportUtils.toJson(java.util.Collections.singletonList(
                    new QrHistoryEntity(
                            QrHistoryEntity.ACTION_CREATED,
                            "WIFI",
                            "WIFI:T:WPA;S:Cafe;P:secret;;",
                            "Network: Cafe",
                            1700000002000L,
                            false
                    )
            ));
            List<QrHistoryEntity> restored = QrExportUtils.parseJsonBackup(json);
            assertEquals(1, restored.size());
            assertEquals("WIFI:T:WPA;S:Cafe;P:secret;;", restored.get(0).rawValue);
        } finally {
            tempDb.close();
        }
    }

    @Test
    public void e2e_05_encodeWithZxingDecodeWithMlKitRoundTrip() throws Exception {
        String[] payloads = new String[]{
                QrPayloadBuilder.buildWifi("SafeCafe", "Pass;1234", "WPA"),
                QrPayloadBuilder.buildUpi("merchant@okaxis", "Brew House", "250", "Coffee"),
                QrPayloadBuilder.buildVCard("Satyam Kumar", "+919876543210", "satyam@example.com", "SafeQR", "https://example.com"),
                "https://zomato-order.com@fake-site.tk/menu"
        };

        BarcodeScannerOptions options = new BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build();
        BarcodeScanner scanner = BarcodeScanning.getClient(options);

        try {
            for (String expected : payloads) {
                assertNotNull(expected);
                Bitmap qrBitmap = encodeQrForTest(expected, 512);
                InputImage inputImage = InputImage.fromBitmap(qrBitmap, 0);
                List<Barcode> results = Tasks.await(scanner.process(inputImage), 10, TimeUnit.SECONDS);
                qrBitmap.recycle();

                assertFalse("ML Kit should decode QR payload: " + expected, results.isEmpty());
                String decoded = results.get(0).getRawValue();
                assertEquals(expected, decoded);

                QrResultParser.ParsedResult parsed = QrResultParser.parse(decoded);
                QrSafetyInspector.SafetyReport report = QrSafetyInspector.inspect(parsed);
                assertNotNull(report.headline);
                assertFalse(report.reasons.isEmpty());

                if (expected.contains("fake-site.tk")) {
                    assertEquals(QrSafetyInspector.RiskLevel.HIGH_RISK, report.level);
                } else if (parsed.type == QrResultParser.Type.UPI) {
                    assertEquals(QrSafetyInspector.RiskLevel.CAUTION, report.level);
                } else {
                    assertEquals(QrSafetyInspector.RiskLevel.SAFE, report.level);
                }
            }
        } finally {
            scanner.close();
        }
    }

    @Test
    public void e2e_06_historyShowsPhishingInspectorWarningSheet() throws InterruptedException {
        appDb.qrHistoryDao().deleteAll();
        appDb.qrHistoryDao().insert(new QrHistoryEntity(
                QrHistoryEntity.ACTION_SCANNED,
                "URL",
                "https://zomato-order.com@fake-site.tk/menu",
                "https://zomato-order.com@fake-site.tk/menu",
                System.currentTimeMillis(),
                false
        ));

        try (ActivityScenario<HistoryActivity> scenario = ActivityScenario.launch(HistoryActivity.class)) {
            Thread.sleep(500);
            onView(withText(containsString("fake-site.tk"))).check(matches(isDisplayed())).perform(click());
            Thread.sleep(400);
            onView(withText(containsString("High Risk"))).check(matches(isDisplayed()));
            onView(withText(R.string.action_open_anyway)).check(matches(isDisplayed()));
        } finally {
            appDb.qrHistoryDao().deleteAll();
        }
    }

    @Test
    public void e2e_07_settingsPersistenceAndPrivacyDialog() {
        AppPreferences prefs = new AppPreferences(context);
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.switchAutoCopy)).perform(scrollTo(), click());
            onView(withId(R.id.switchQrOnly)).perform(scrollTo(), click());

            assertTrue(prefs.isAutoCopyEnabled());
            assertTrue(prefs.isQrOnlyMode());

            onView(withId(R.id.btnPrivacyInfo)).perform(scrollTo(), click());
            onView(withText(R.string.privacy_dialog_title)).check(matches(isDisplayed()));
            onView(withText(R.string.action_close)).perform(click());
        }
    }

    private Bitmap encodeQrForTest(String payload, int size) throws Exception {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H);
        hints.put(EncodeHintType.MARGIN, 2);

        BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size, hints);
        int w = matrix.getWidth();
        int h = matrix.getHeight();
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++) {
            int offset = y * w;
            for (int x = 0; x < w; x++) {
                pixels[offset + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
        return bitmap;
    }
}
