# Chartis

**Privacy-first, offline-first universal Android document scanner, PDF & office utility, OCR organizer, and encrypted vault.**

![Chartis Offline Demo](docs/chartis-brag.gif)

Chartis processes camera captures, PDFs, images, text recognition, full-text indexing, backups, and vault encryption completely on-device without analytics, ads, cloud uploads, or tracking SDKs (`minSdk 26`, `targetSdk 35`).

---

## Highlights & Capabilities

- **Document Scanner (`feature:scanner`)**: CameraX live preview with Sobel luma quad detection, manual & auto-capture stability gate, tap-to-focus/metering, flash torch, timer (`0s`/`3s`/`5s`/`10s`), exposure slider, capture presets (*Document*, *Receipt*, *Book / Notes*, *ID Card*), draft recovery, multi-page workspace (reorder, retake, duplicate, rotate, split, delete, batch *Magic Doc*), and export to **Searchable PDF**, **Image PDF**, or **JPEG** (`AUTO`, `A4`, `LETTER`, `LEGAL`).
- **Page Editor (`feature:editor`)**: 4-corner manual drag cropping with auto-detect fallback, hold-to-compare original, filter modes (*Original*, *Auto Color*, *Magic Doc*, *Grayscale*, *Black & White* via Bradley-Roth adaptive thresholding, *Whiteboard*), brightness/contrast/exposure/shadows/highlights/denoise/sharpen controls, rotate/straighten/flip, undo/redo/reset stack, and offline QR/barcode scanning.
- **PDF & Document Viewer (`feature:pdfviewer`)**: Continuous & single-page PDF viewing (`PdfRenderer` + 20 MB LRU cache), pinch/pan zoom, password-protected PDF unlock, in-PDF text search, non-destructive markup overlay & baked export (highlight, pen, marker, rectangle, arrow, line, text box, sticky note, reusable visual signature/initials, eraser), permanent rasterize-and-verify redaction, AcroForm interactive filling & flatten export, OCR text inspect/edit, native printing (`PrintManager`), and built-in offline readers for TXT, CSV, RTF, vCard, and OOXML (`.docx`, `.xlsx`, `.pptx`) with external `"Open with..."` handoff for other formats.
- **Offline Toolkit (`feature:tools`)**: 16 PDF, Image, and OCR/Data extraction utilities including Merge PDFs, Split/Extract, Reorder/Rotate/Crop/Blank Page, Watermark/Stamp, Header/Footer/Bates numbering, Bookmarks/TOC, Compress (with honest non-reducible reporting), Protect/Unlock AES-256 PDF, Metadata Inspect & Sanitize, Extract Embedded Images/Attachments, Compare PDFs, Best-effort PDF Repair, Images↔PDF conversion, Image batch resize/format conversion (`JPEG`/`PNG`/`WebP`, plus `HEIC` on API 28+), and OCR extraction to TXT/DOCX/CSV/XLSX/vCard.
- **Organizer & Instant Search (`feature:library`, `feature:search`)**: All/Inbox/Nested Folders/Collections/Tags/Smart Rules/Favorites/Archive/Trash views, batch multi-select actions, perceptual dHash duplicate detection, expiry reminders (`WorkManager`), and Room **FTS4** search with filters, saved searches, and index pause/resume/rebuild.
- **Private Encrypted Vault & Backups (`feature:settings`, `core:security`, `core:storage`)**:
  - Dedicated Vault file encryption using streaming AES-256-GCM (`CHV1` envelope), Android Keystore hardware master key wrapping, PBKDF2-HMAC-SHA256 (120,000 iterations) PIN key derivation, optional `BiometricPrompt` + `CryptoObject` unlock, configurable auto-lock timeout, and `FLAG_SECURE` screenshot/recents protection while the Vault screen is visible.
  - SAF-based `.chartisbackup` ZIP archives with `manifest.json` SHA-256 verification, optional `CHB1` AES-256-GCM passphrase encryption, and conflict-aware restore preview.

---

## Multi-Module Architecture

```
Chartis/
├── app/                     # MainActivity, Navigation shell, AppWidgetProvider, Shortcuts, Share receivers
├── core/
│   ├── common/              # Dispatchers, AppError, filename/byte/date helpers, pure-Kotlin OOXML/CSV/RTF/vCard
│   ├── database/            # Room DB v2, Entities, DAOs, FTS4 index (excludes vault docs), Migration 1→2
│   ├── security/            # AndroidKeyStore + PBKDF2 + Biometric VaultCryptoManager, session lock, temp cleanup
│   ├── storage/             # App-private directories, atomic writes, MediaStore/FileProvider SAF, .chartisbackup
│   ├── vision/              # Sobel/quad edge detection, Skia perspective warp, filters, dHash, EXIF decode
│   ├── ocr/                 # ML Kit bundled offline Latin OCR & Barcode engine, classifier & field/table parser
│   ├── pdf/                 # PdfRenderer LRU cache & PDFBox-Android engine (searchable PDF, edit, redact, forms)
│   ├── domain/              # Domain models, DocumentRepository, DataStore SettingsRepository, WorkManager jobs
│   └── ui/                  # Material 3 Light/Dark/Dynamic theme, shared Compose components, SignaturePadDialog
├── feature/
│   ├── home/                # Quick Scan/Import, draft recovery, pinned/recent docs, storage stats, customizable home
│   ├── scanner/             # CameraX document scanner & multi-page capture session workspace
│   ├── editor/              # Perspective crop & image enhancement studio
│   ├── pdfviewer/           # PDF/Office/Text viewer, annotations, redaction, AcroForms, OCR viewer
│   ├── tools/               # 16 offline PDF, image & OCR extraction utilities
│   ├── library/             # Library browser, folders/collections/tags, smart rules, duplicates, doc details
│   ├── search/              # Debounced FTS4 search, filters, saved searches, index controls
│   └── settings/            # Encrypted Vault UI, OCR pack status, naming templates, backup/restore, wipe
└── docs/
    ├── DEPENDENCIES_AND_LICENSES.md
    └── TEST_AND_PERFORMANCE_REPORT.md
```

---

## Supported Formats & Offline OCR Languages

| Category | Formats Supported |
| --- | --- |
| **Scan / Image Input & Export** | JPEG, PNG, WebP (and HEIC encoding on Android 9+ / API 28+) |
| **PDF Workflows** | PDF creation, searchable invisible OCR layer (`RenderingMode.NEITHER`), PDF 1.4–1.7 read/edit/merge/split/AES-256 protect/redact/forms |
| **Office & Structured Docs** | Native offline view/export for `.txt`, `.csv`, `.rtf`, `.vcf`, `.docx`, `.xlsx`, `.pptx`; external app handoff via `FileProvider` for `.doc`, `.xls`, `.ppt` |
| **Backups** | `.chartisbackup` (ZIP + SHA-256 `manifest.json`, optional AES-256-GCM `CHB1` encryption) |
| **Offline OCR Languages** | **Latin script** bundled offline (`com.google.mlkit:text-recognition:16.0.1`). Devanagari, Chinese, Japanese, and Korean require dynamic/separate script packs and are transparently shown as unavailable offline in the base build. |

---

## Privacy & Security Guarantees

- **Zero Internet Access in App Manifest**: Built for completely offline local processing (`CAMERA` + optional `POST_NOTIFICATIONS` only; `android:allowBackup="false"`).
- **Isolated Storage**: App-private files separated across `documents/`, `originals/`, `thumbnails/`, `pages/`, `vault/`, `signatures/`, and `drafts/`, cleaned on user deletion or full `Wipe All Data`.
- **Vault Isolation**: Vault-protected documents are encrypted at rest with per-file AES-256-GCM keys wrapped by Android Keystore / PIN PBKDF2, excluded from unauthenticated FTS4 search queries, and guarded by `FLAG_SECURE` when Vault UI is active.

---

## Build & Verification Commands

> **Prerequisite**: JDK 17 (`JAVA_HOME` pointing to JDK 17) and Android SDK 35 (`sdk.dir` in `local.properties`).

```powershell
# Assemble debug & R8-minified release APKs
.\gradlew.bat :app:assembleDebug :app:assembleRelease --no-daemon --no-configuration-cache

# Run all JVM unit tests
.\gradlew.bat testDebugUnitTest --no-daemon --no-configuration-cache

# Run Android Lint
.\gradlew.bat :app:lintDebug --no-daemon --no-configuration-cache

# Run on-device instrumentation & benchmark tests (requires connected ADB device)
.\gradlew.bat :core:database:connectedDebugAndroidTest --no-daemon --no-configuration-cache
.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon --no-configuration-cache
```

---

## Known Limitations & Prioritized Future Improvements

1. **Electronic Signatures vs. Digital Certificates**: Signatures drawn via `SignaturePadDialog` are visual ink overlays baked visually into exported PDFs rather than PKCS#12 / X.509 cryptographic signatures.
2. **Non-Latin OCR Script Packs**: Only Latin-script OCR is bundled offline in this zero-network APK (`com.google.mlkit:text-recognition:16.0.1`); adding dynamic on-demand script packs (or bundling CJK/Devanagari models selectively) is the top enhancement candidate if APK size permits.
3. **PDF Compression Scope**: Compression re-encodes rasterized images and strips redundant metadata; vector-heavy or already compressed PDFs cleanly report non-reducible size rather than degrading readability.
4. **Legacy Binary Office Files**: `.doc`, `.xls`, and `.ppt` are delegated to installed external viewers via `FileProvider` instead of bundled native binary converters (`.docx`/`.xlsx`/`.pptx` are handled natively).
5. **Release Signing**: `build.gradle.kts` currently configures release signing with the debug keystore fallback when release keystore environment variables are not supplied; configure a production upload keystore for Play Store distribution.

For full test logs, hardware benchmarks, and feature-by-feature verification status, see [docs/TEST_AND_PERFORMANCE_REPORT.md](docs/TEST_AND_PERFORMANCE_REPORT.md) and [docs/DEPENDENCIES_AND_LICENSES.md](docs/DEPENDENCIES_AND_LICENSES.md).
