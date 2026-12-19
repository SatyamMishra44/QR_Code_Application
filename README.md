# SafeQR

**Privacy-First QR Scanner, On-Device Phishing Inspector & Custom QR Code Designer** — 100% offline, zero ads, zero tracking.

Built with **Java**, **Material 3**, **CameraX**, **ML Kit**, **ZXing**, **Room**, and **MVVM** architecture.

---

## Why SafeQR?

Most free QR apps spam full-screen video ads, track scans in the cloud, or expire generated QR codes after 14 days. **SafeQR** solves three everyday problems cleanly and privately:

1. **Safety before you open (`Quishing` defense):** Inspects every scanned QR payload **100% offline** before launching a browser or external app.
2. **Custom designs you own forever:** Generates watermark-free, never-expiring QR codes with custom module shapes, corner eye styles, diagonal gradients, card backgrounds, frames, center logos, and **vector SVG** export.
3. **Zero-cost utility for real work:** Continuous **Batch Scan Mode** with duplicate suppression and **CSV / JSON export & backup**, plus local **Room** history and an Android **Quick Settings Tile**.

---

## Key Features

### Scanner & Safety
- **CameraX `PreviewView`** with transparent rounded cutout overlay, animated scan line, flashlight toggle, front/back camera flip, pinch-to-zoom, and tap-to-focus.
- **On-Device QR Safety & Phishing Inspector** (`SAFE` / `CAUTION` / `HIGH_RISK`):
  - Flags unencrypted `http://`, hidden `@` redirects (reveals the real destination host), raw IPv4 URLs, punycode (`xn--`), risky TLDs (`.tk`, `.xyz`, `.zip`, etc.), URL shorteners, direct `.apk`/executable downloads, excessive subdomains, and unsafe schemes (`javascript:`, `file:`, `data:`, `intent:`).
  - Evaluates Wi-Fi encryption (`WPA` vs. open `nopass` vs. weak `WEP`).
  - Transparently warns on `upi://pay` links to verify payee name and UPI ID before paying.
  - Requires explicit confirmation dialog before opening any high-risk URL.
- **Batch Scan Mode:** Scan dozens of codes continuously with duplicate suppression, live session counter, and one-tap **CSV / JSON** export.
- **Gallery Import:** Uses the Android Photo Picker (`PickVisualMedia`) — zero storage permissions required.
- **Quick Settings Tile (`TileService`):** Swipe down the notification shade and launch the scanner from anywhere.

### Custom QR Code Designer
- **7 Templates:** Text, URL, Email, Phone, Wi-Fi (WPA/WEP/Open), UPI Payment, and Contact (**vCard 3.0**).
- **Color & Gradient Presets:** Classic, Ocean, Sunset, Violet, Forest, and Amber.
- **4 Module Shapes:** Square, Rounded, Dots, and Diamond.
- **3 Corner Eye Styles:** Square, Rounded, and Circle.
- **4 Card Backgrounds:** White, Cream, Ice Blue, and Mint.
- **3 Frame Styles:** Minimal, Bordered, and Banner (bold pill banner behind custom label text).
- **Center Logo Overlay** sized safely for `ErrorCorrectionLevel.H` (30% recovery).
- **Live WCAG Contrast Checker** warning whenever foreground/gradient stops fall below a `4.5:1` ratio against the selected card background.
- **Exports:** High-res PNG (`MediaStore` scoped storage into `Pictures/SafeQR`), direct PNG **Share** (`FileProvider`), and faithful **vector SVG** (`CreateDocument`).

### History, Backup & Settings
- **Room DB + MVVM (`ViewModel` + `LiveData`)** storing scanned & created codes locally.
- Live search, filter chips (**All / Scanned / Created / Favorites**), star toggle, Undoable delete, **CSV/JSON export**, and **JSON backup restore**.
- **Settings Screen:** Theme (**System / Light / Dark**), vibrate on scan, auto-copy, QR-only speed mode, default camera, offline privacy summary, and clear history.

---

## Architecture

```mermaid
flowchart TD
    UI["Activities & BottomSheets (ViewBinding + Material 3)"] --> VM["HistoryViewModel (MVVM + LiveData)"]
    UI --> Helper["QrResultSheetHelper"]
    UI --> Service["QrScanTileService (Quick Settings)"]
    VM --> Repo["QrHistoryRepository (Background Executor)"]
    Repo --> Room["Room Database (QrDatabase / QrHistoryDao)"]
    Helper --> Parser["QrResultParser"]
    Helper --> Safety["QrSafetyInspector"]
    UI --> Builder["QrPayloadBuilder"]
    UI --> Designer["QrDesignerUtils (SVG + WCAG Contrast)"]
    UI --> Export["QrExportUtils (CSV / JSON Backup)"]
```

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 8 (Android Gradle Plugin 8.5.0) |
| UI & Theming | XML Layouts, ViewBinding, Material 3 (Light & Dark), Edge-to-Edge |
| Camera & Scanning | CameraX `1.3.4`, Google ML Kit Barcode Scanning `17.2.0` |
| QR Encoding & Export | ZXing Core `3.4.1`, Android `Canvas` + custom SVG generator |
| Persistence & Architecture | Room `2.6.1`, Lifecycle ViewModel & LiveData `2.8.4`, Repository pattern |
| Platform Integration | `TileService`, `FileProvider`, `PickVisualMedia`, Storage Access Framework |
| Testing & CI | JUnit 4 (**25 unit tests** across 5 suites), GitHub Actions (`.github/workflows/android-ci.yml`) |

---

## Unit Tests

Run all unit tests locally:

```bash
./gradlew testDebugUnitTest
```

| Test Suite | Coverage |
|---|---|
| `QrSafetyInspectorTest` | Phishing rules, `@` redirects, IP/punycode/APK, unsafe schemes, Wi-Fi & UPI warnings |
| `QrDesignerUtilsTest` | WCAG contrast ratios, gradient worst-case contrast, finder bounds, custom SVG export |
| `QrPayloadBuilderTest` | URL, Email, Phone, Wi-Fi escaping, UPI & vCard 3.0 round-trips |
| `QrResultParserTest` | Payload classification, URL normalization, scheme safety, Wi-Fi decoding |
| `QrExportUtilsTest` | RFC 4180 CSV escaping & JSON backup round-trip parsing |

---

## Build & Run

1. Open the repository in **Android Studio**.
2. Sync Gradle and run on an emulator or device running **Android 7.0+ (API 24+)**.
3. Build a minified release APK/AAB:
   ```bash
   ./gradlew assembleRelease
   ```
   See [PLAY_STORE_LISTING.md](PLAY_STORE_LISTING.md) for signing, `targetSdk`, and Play Console checklist details.

---

## Privacy

SafeQR works **100% offline** with no ads, no analytics SDKs, no cloud uploads, and no accounts. See [PRIVACY_POLICY.md](PRIVACY_POLICY.md).
