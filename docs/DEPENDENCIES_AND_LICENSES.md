# Chartis — Third-Party Dependency & Licence Inventory

All dependencies are pinned in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml). No advertisement, analytics, telemetry, or closed tracking SDKs are included.

| Library / Group | Version | Licence | Purpose | Attribution / Notes |
| --- | --- | --- | --- | --- |
| Android Gradle Plugin (`com.android.tools.build:gradle`) | 8.8.2 | Apache 2.0 | Android build system | Google / AOSP |
| Kotlin (`org.jetbrains.kotlin`) & Coroutines | 2.0.21 / 1.10.1 | Apache 2.0 | Primary language, structured concurrency, serialization | JetBrains |
| Jetpack Compose BOM (`androidx.compose:compose-bom`) & Material 3 | 2025.01.01 | Apache 2.0 | Declarative UI, Material 3, icons, adaptive window size | Google / AOSP |
| AndroidX Core, AppCompat, Activity, Lifecycle, Navigation | 1.15.0 / 1.7.0 / 1.10.0 / 2.8.7 / 2.8.5 | Apache 2.0 | Edge-to-edge, predictive back, FragmentActivity biometric host, navigation | Google / AOSP |
| AndroidX CameraX (`camera-core`, `camera2`, `lifecycle`, `view`) | 1.4.1 | Apache 2.0 | Live preview, image analysis, tap-to-focus, torch, capture | Google / AOSP |
| AndroidX Room (`room-runtime`, `room-ktx`, `room-compiler`) | 2.7.1 | Apache 2.0 | Local SQLite metadata persistence, FTS4 full-text search, migrations | Google / AOSP |
| AndroidX DataStore Preferences | 1.1.3 | Apache 2.0 | Typed preferences & wrapped vault key metadata | Google / AOSP |
| AndroidX WorkManager (`work-runtime-ktx`) | 2.10.1 | Apache 2.0 | Durable background OCR indexing & user-confirmed reminders | Google / AOSP |
| AndroidX Biometric (`androidx.biometric:biometric`) | 1.1.0 | Apache 2.0 | Hardware-backed `BiometricPrompt` + `CryptoObject` vault unlock | Google / AOSP |
| AndroidX DocumentFile & ExifInterface | 1.0.1 / 1.3.7 | Apache 2.0 | SAF URI handling & EXIF orientation decoding | Google / AOSP |
| Coil (`io.coil-kt:coil-compose`) | 2.7.0 | Apache 2.0 | Bounded asynchronous thumbnail & page image loading | Coil Contributors |
| PDFBox-Android (`com.tom-roush:pdfbox-android`) | 2.0.27.0 | Apache 2.0 | Offline PDF creation, OCR text layer embedding, merge, split, compress, AES-256 encryption, metadata, AcroForms, text extraction | Apache PDFBox / Tom Roush (bundles SpongyCastle/BouncyCastle under MIT/BouncyCastle licence) |
| Google ML Kit Text Recognition (`com.google.mlkit:text-recognition`) | 16.0.1 | Google APIs Terms of Service | Bundled offline Latin-script OCR (no network calls required) | Google LLC |
| Google ML Kit Barcode Scanning (`com.google.mlkit:barcode-scanning`) | 17.3.0 | Google APIs Terms of Service | Bundled offline QR & barcode scanning on captured pages | Google LLC |
| JUnit 4, AndroidX Test JUnit, Espresso | 4.13.2 / 1.2.1 / 3.6.1 | EPL 1.0 / Apache 2.0 | Local unit tests & device instrumentation tests | JUnit / AOSP |

## Built-in Android Platform APIs (Zero extra third-party binaries)
- `android.graphics.pdf.PdfRenderer` — Fast native PDF page & thumbnail rasterization.
- `android.print.PrintManager` — Native Android printing integration.
- `android.security.keystore.KeyGenParameterSpec` (`AndroidKeyStore`) — Hardware-backed AES-256-GCM wrapping keys.
- `java.util.zip` & `org.xmlpull.v1.XmlPullParser` — Lightweight pure-Kotlin OOXML (`.docx`, `.xlsx`, `.pptx`), CSV, RTF, and vCard parsing & generation without heavy Apache POI bloat.
