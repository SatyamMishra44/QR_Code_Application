# Google Play Store Launch Kit — SafeQR

## 1. Store Listing Copy (Ready to Paste)

- **App Name (max 30 chars):**
  `SafeQR: Scanner & Designer`
- **Short Description (max 80 chars):**
  `Offline QR scanner, phishing checker & custom QR designer. Zero ads.`
- **Full Description:**
  > SafeQR is a fast, 100% offline QR code scanner, safety inspector, and custom QR designer built with zero ads and zero tracking.
  >
  > **SAFE & PRIVATE SCANNING**
  > • On-Device Safety & Phishing Inspector checks links before opening — flags unencrypted HTTP, hidden `@` redirects, raw IP URLs, punycode lookalikes, shortened links, risky TLDs, and `.apk` downloads.
  > • Smart actions for Websites, Wi-Fi, UPI payments, vCard Contacts, Email, Phone, and SMS.
  > • Flashlight, pinch-to-zoom, tap-to-focus, front/back camera flip, and gallery image import.
  > • Android Quick Settings Tile lets you launch the scanner from anywhere in one swipe.
  >
  > **CUSTOM QR CODE DESIGNER**
  > • Create watermark-free, never-expiring QR codes for Text, URL, Email, Phone, Wi-Fi, UPI, and Contact (vCard).
  > • Customize module shapes (Square, Rounded, Dots, Diamond), corner eye styles (Square, Rounded, Circle), diagonal gradients, card background themes, and bordered/banner frames.
  > • Add a center logo with safe error correction and a live WCAG contrast/scannability checker.
  > • Export high-resolution PNG or scalable vector SVG files.
  >
  > **BATCH SCAN & LOCAL BACKUP**
  > • Batch Scan Mode for events, classrooms, and inventory with duplicate detection and CSV/JSON export.
  > • Private on-device History with search, filters, favorites, undoable delete, and JSON backup/restore.
  >
  > **100% OFFLINE & AD-FREE**
  > No accounts, no tracking, no cloud uploads — everything stays privately on your device.

---

## 2. Play Console Data Safety Answers
- **Does your app collect or share any user data?** → **No**
- **Is all data processed ephemerally / locally on device?** → **Yes**
- **Contains ads?** → **No**
- **Privacy Policy URL:** Host [PRIVACY_POLICY.md](PRIVACY_POLICY.md) via GitHub Pages (Settings → Pages → main branch) and paste the HTTPS URL (update the contact email first).

---

## 3. Recommended Store Screenshots (Capture on Emulator / Phone)
1. **Home screen** (Light mode) showing the clean "OFFLINE & PRIVATE" pitch.
2. **Scanner** showing the transparent cutout, corner brackets, and Batch toggle.
3. **Safety Inspector** showing a **High Risk** phishing warning card (`https://zomato-order.com@fake-site.tk/menu`).
4. **Custom QR Designer** showing **Ocean** or **Sunset** gradient, **Dots** + **Circle eyes**, **Banner** label (*"Scan Menu"*), and live contrast badge.
5. **History** with search bar, filter chips, favorites, and export options.
6. **Settings** (Dark mode) showcasing theme toggle, scanner controls, and privacy summary.

---

## 4. Pre-Upload Technical Checklist

- [x] **Rename `applicationId` & package:** Renamed from `com.example.suvashapp` to `com.satyam.qrapp`.
- [ ] **Bump `compileSdk` & `targetSdk`:** Install the latest Android SDK platform (API 35 / 36) in Android Studio → **SDK Manager**, then update `compileSdk` and `targetSdk` in `app/build.gradle.kts` to meet Play Console's current target API requirement.
- [ ] **Clean `.idea/` from Git:** Run:
  ```bash
  git rm -r --cached .idea
  ```
- [ ] **Generate upload keystore & sign `.aab`:**
  ```bash
  keytool -genkey -v -keystore upload-keystore.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
  ```
  Copy `keystore.properties.example` → `keystore.properties`, fill in your passwords, and build:
  ```bash
  ./gradlew bundleRelease
  ```
  Upload `app/build/outputs/bundle/release/app-release.aab` to Play Console **Internal Testing** first!
- [ ] **Test the R8-minified release build** on a real device (camera preview, gallery import, QR generation + logo + SVG export, Room history save/restore, Quick Settings Tile, and high-risk URL dialog).
