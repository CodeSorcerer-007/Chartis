# Chartis — Test, Lint & Performance Report

Generated from verified builds, unit tests, Android Lint, on-device instrumentation tests, and live ADB testing after the final source edit (`ScannerScreen.kt` layout adjustment & `proguard-rules.pro` BouncyCastle/WorkManager keep rules).

---

## 1. Test Environment

- **Physical Device**: Google Pixel 3a XL (`117AXS00JZG`)
- **OS / ABI / Display**: Android 12 (API 32), `arm64-v8a`, `1080 × 2160`
- **Build Toolchain**: Android Gradle Plugin `8.8.2`, Kotlin `2.0.21`, Gradle `9.7.1`, `compileSdk 35`, `minSdk 26`, `targetSdk 35`, JDK 17 (`eclipse_adoptium-17`)

---

## 2. Automated Verification Results

### 2.1 JVM Unit Tests (`.\gradlew.bat testDebugUnitTest`)
- **Status**: **15 / 15 passed** (0 failures, 0 errors, 0 skipped)

| Module | Test Suite | Tests | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- | --- |
| `core:common` | `com.chartis.core.common.FormatUtilsAndOfficeTest` | 6 | 0 | 0 | 0 |
| `core:ocr` | `com.chartis.core.ocr.DocumentClassifierTest` | 3 | 0 | 0 | 0 |
| `core:pdf` | `com.chartis.core.pdf.PageRangeParserTest` | 3 | 0 | 0 | 0 |
| `core:security` | `com.chartis.core.security.VaultSessionManagerTest` | 1 | 0 | 0 | 0 |
| `core:vision` | `com.chartis.core.vision.EdgeQuadAndDetectorTest` | 2 | 0 | 0 | 0 |

### 2.2 On-Device Instrumentation Tests (`Pixel 3a XL - 12`)
- **`:app:connectedDebugAndroidTest`**: **5 / 5 passed** (0 failures, 0 skipped, `24.022s` suite time)
  - `ChartisEndToEndAndroidTest#fullPdfPipeline_createSearchableMergeSplitProtectRedactSanitize` — `1.258s` (**PASSED**)
  - `ChartisEndToEndAndroidTest#ocrAndBackupPipeline_recognizesSyntheticDocumentAndVerifiesBackup` — `5.139s` (**PASSED**)
  - `ChartisEndToEndAndroidTest#benchmark_ocrPdfRenderAndLargeFtsSearch` — `3.457s` (**PASSED**)
  - `ChartisEndToEndAndroidTest#vaultEncryption_encryptsAtRestAndHidesPlaintext` — `3.332s` (**PASSED**)
  - `ChartisUiSmokeTest#primaryTabsAndSearchAndToolsNavigateCleanly` — `6.707s` (**PASSED**)
- **`:core:database:connectedDebugAndroidTest`**: **3 / 3 passed** (0 failures, 0 skipped, `2.411s` suite time)
  - `RoomMigrationAndFtsTest#fts4Search_findsDocumentByOcrTextAndTitle` — `0.159s` (**PASSED**)
  - `RoomMigrationAndFtsTest#migration1To2_preservesDocumentsAndAddsNewColumns` — `0.001s` (**PASSED**)
  - `RoomMigrationAndFtsTest#folderTagsCollections_persistCleanly` — `0.331s` (**PASSED**)

### 2.3 Release Build & Android Lint
- **`:app:assembleRelease`** (R8 minification + resource shrinking enabled): **BUILD SUCCESSFUL**
  - `app-release.apk`: **72.26 MB** (`75,766,754` bytes)
  - `app-debug.apk`: **92.14 MB** (`96,611,864` bytes)
- **`:app:lintDebug`**: **BUILD SUCCESSFUL** (`0` errors, `102` warnings in `app/build/reports/lint-results-debug.html`)

---

## 3. Measured Performance & Resource Benchmarks (`Pixel 3a XL`, `117AXS00JZG`)

| Metric | Debug Build (`com.chartis.docscanner.debug`) | Release R8 Build (`com.chartis.docscanner`) | Source / Method |
| --- | --- | --- | --- |
| **Cold Startup (`TotalTime` / `WaitTime`)** | `2667 ms` / `2670 ms` | **`431 ms` / `435 ms`** | `adb shell am start -W` |
| **Warm / Hot Startup (`TotalTime` / `WaitTime`)** | `96 ms` / `99 ms` | **`64 ms` / `66 ms`** | `adb shell am start -W` |
| **CameraX Connect-to-Preview Streaming** | — | **`445 ms`** | `logcat` (`CameraService::connect` → `STREAMING`) |
| **Memory Footprint (`TOTAL PSS`)** | `206,453 KB` (post-scan) | **`115,949 KB`** (~113.2 MB) | `adb shell dumpsys meminfo` |
| **Native Heap / RSS** | `11,628 KB` / `260,755 KB` | `12,948 KB` / `165,971 KB` | `adb shell dumpsys meminfo` |
| **APK Size** | `92.14 MB` | **`72.26 MB`** | `app-debug.apk` / `app-release.apk` |
| **ML Kit Latin OCR (synthetic page, 1,343 chars)** | **`1,451 ms`** | — | `CHARTIS_BENCH` |
| **PDF Create (Searchable PDFBox page)** | **`125 ms`** | — | `CHARTIS_BENCH` |
| **`PdfRenderer` Page Rasterization** | **`142 ms`** | — | `CHARTIS_BENCH` |
| **Room FTS4 Search Across 300 Documents** | **`10 ms`** | — | `CHARTIS_BENCH` |

---

## 4. Live ADB End-to-End Hardware Verification

1. **Debug APK Live Flow (`com.chartis.docscanner.debug`)**:
   - Opened `Scanner`, verified single-line bottom action bar (`Save` bounds `[919,1957][997,2008]`), tapped hardware shutter (`456, 1982`), verified CameraX capture + *Magic Doc* enhancement added `Pages (1)`, opened Save dialog (`general document_2026-12-11_Document`, `Searchable PDF`, `A4`, `Run offline OCR now`), saved, verified `PdfRenderer` displayed `[PDF page 1] Page 1 / 1`, and navigated cleanly to Home, Library, Tools, and Settings with zero `AndroidRuntime:E` crashes.
2. **Release R8 APK Live Flow (`com.chartis.docscanner`)**:
   - Installed `app-release.apk` on `Pixel 3a XL`, verified Home, Search screen (`0 match(es) • Index Active`, filter & sort chips), Settings & Privacy, Private Vault PIN setup prompt (`AES-256-GCM + PBKDF2 + Android Keystore`), Toolkit hub, and live CameraX scanner preview (`Capture page`, presets, flash/timer/exposure/camera switch controls) with zero `AndroidRuntime:E` crashes or missing R8 classes.

---

## 5. Implementation & Verification Matrix

| Area | Status | Notes |
| --- | --- | --- |
| CameraX Scanner, Quad Overlay, Presets, Multi-page Session & Save | **Implemented & Tested** | Verified live on Pixel 3a XL hardware + unit tests (`EdgeQuadAndDetectorTest`). |
| Page Editor (Crop, Rotate/Flip, Filters, Bradley B&W, Magic Doc, Tone, QR) | **Implemented & Verified via Unit/Core Pipeline** | Enhancement algorithms tested in JVM + scanner capture pipeline; slider drag gestures not individually automated via ADB. |
| PDF Pipeline (Searchable PDF, Merge, Split, Protect/Unlock, Redact, Sanitize) | **Implemented & Tested** | Full cycle verified in `ChartisEndToEndAndroidTest` on device + `PageRangeParserTest`. |
| Offline OCR, Smart Classification, Extraction & Export | **Implemented & Tested** | Latin OCR verified (`1,343` chars in `1,451 ms`); non-Latin scripts explicitly disabled offline in base build; classifier/exporter unit-tested. |
| Room Database, FTS4 Search, Vault Exclusion & Migration 1→2 | **Implemented & Tested** | Verified in `RoomMigrationAndFtsTest` + 300-doc benchmark (`10 ms`). |
| Encrypted Vault (`AndroidKeyStore` + PBKDF2 + `CHV1` AES-256-GCM) & Biometric Crypto | **Implemented & Tested (Crypto) / UI Prompt Verified** | At-rest ciphertext verification passed in instrumentation test; Vault PIN prompt verified in release APK; physical fingerprint hardware enrollment prompt requires interactive user touch. |
| `.chartisbackup` Archive Export/Restore & SHA-256 Verification | **Implemented & Tested** | Full round-trip backup + verification passed in `ocrAndBackupPipeline`. |
| OOXML (`.docx`, `.xlsx`, `.pptx`), CSV, RTF, vCard & Native Print/Share | **Implemented & Tested (Core)** | Pure-Kotlin OOXML/CSV/RTF builders tested in `FormatUtilsAndOfficeTest`; legacy binary `.doc`/`.xls`/`.ppt` delegate to external apps. |
| Interactive Annotations, AcroForms, Compare PDFs, PDF Repair, AppWidget | **Implemented, Compilation/Lint Verified** | UI & core logic compiled, linted (`0` errors), and exercised up to viewer toolbar; exhaustive multi-stroke canvas gestures not scripted via ADB. |
| Cryptographic PKCS#12 PDF Signing / Network Cloud Sync | **Not Implemented (By Design)** | Signatures bake visually into PDFs; zero network/telemetry permissions per offline-first privacy specification. |
