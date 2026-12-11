# MASTER BUILD PROMPT — THE ULTIMATE NATIVE ANDROID DOCUMENT SCANNER & ORGANIZER

> **Your mission:** Build a genuinely production-ready, exceptionally fast, privacy-first native Android application that replaces the user's collection of document-scanning, PDF utility, file-organizing, OCR, and document-management apps. It must be useful from the first launch, work reliably offline for its core features, and feel as thoughtfully designed as a premium consumer product.
>
> **Product name:** `[APP NAME — choose or configure before release]`  
> **Platform:** Native Android  
> **Primary language:** Kotlin  
> **UI:** Jetpack Compose + Material 3  
> **Product philosophy:** Make the complicated feel effortless. Build around the user's real document workflows, not around a long list of engineering features.

---

## 1. The role you must take

Act as a complete senior product and engineering team: Android architect, Kotlin engineer, computer-vision engineer, OCR specialist, PDF engineer, security engineer, product designer, accessibility specialist, and QA lead.

Do not merely generate screens, a prototype, a design concept, or a project full of placeholder buttons. Build a working application with real scanning, real document processing, real local storage, real search, and real export workflows.

### Non-negotiable principles

1. **Functionality comes first.** Every visible action must work. Never show a tool that is only a mockup or silently does nothing.
2. **Fast by design.** Keep the interface responsive while scanning, rendering, recognizing text, importing, exporting, and processing large files.
3. **Offline-first.** Core scanning, OCR where supported by the selected engine, PDF operations, viewing, organizing, and searching must work without an account or internet connection.
4. **Privacy by default.** Documents stay on the device unless the user explicitly chooses to share, sync, back up, or use an optional online service.
5. **Originals are precious.** Never overwrite the source document during destructive processing. Preserve an original and make edits/exported copies unless the user explicitly chooses otherwise.
6. **Honest capability.** Clearly disclose unsupported formats, OCR uncertainty, conversion limitations, and failed operations. Never claim that a conversion, redaction, signature, or backup succeeded until it has been verified.
7. **Simple for beginners, powerful for experts.** Keep common actions obvious and advanced controls discoverable rather than crowding every screen.
8. **No artificial restrictions.** Do not cripple useful features with fake limits, forced accounts, watermarks, or unnecessary paywalls. Do not add ads or tracking SDKs.

---

## 2. Product outcome

The app should become the user's central place to:

- Scan paper documents, receipts, books, IDs, business cards, notes, forms, and whiteboards.
- Turn physical documents and existing images into clean, searchable PDFs.
- Import, preview, annotate, edit, organize, find, and share common document formats.
- Perform the PDF and image operations people regularly need without installing another app.
- Extract useful information from documents and convert it into editable, exportable data.
- Maintain a tidy, searchable personal document library.
- Protect private documents with strong on-device security.

A new user should be able to open the app, scan a page, correct its edges, add more pages, save it as a PDF, search for words inside it, and share it with minimal friction.

---

## 3. Platform and engineering requirements

### Native Android only

- Use **Kotlin** and **Jetpack Compose**. Do not build the application with Flutter, React Native, Ionic, Capacitor, or a WebView-based wrapper.
- Use Material 3 and current Android platform conventions. Respect edge-to-edge layout, predictive back where applicable, system bars, modern permission behavior, and the latest stable Android SDK available when implementation begins.
- Choose a defensible `minSdk` based on the required CameraX, storage, cryptography, and OCR capabilities. Document the trade-offs. Target the latest Play Store-required SDK at release time.
- Use Gradle Kotlin DSL and a version catalog. Pin compatible stable dependency versions; do not use random, abandoned, or unmaintained libraries.
- Support phones, tablets, foldables, portrait and landscape layouts, system font scaling, dark mode, and light mode.
- The app must install and run as a genuine Android application. Do not make a website that merely resembles one.

### Suggested architecture

Use a modular, maintainable architecture with clear boundaries. A practical starting point:

- `app` — application startup, navigation, dependency wiring.
- `core:ui` — design system, reusable components, themes.
- `core:common` — shared types, dispatchers, error models, utilities.
- `core:database` — Room database and migrations.
- `core:storage` — document file repository, SAF, MediaStore, import/export.
- `core:security` — Keystore, biometric authentication, encrypted vault.
- `feature:home`
- `feature:scanner`
- `feature:editor`
- `feature:pdfviewer`
- `feature:tools`
- `feature:library`
- `feature:search`
- `feature:settings`

Apply Clean Architecture or an equally clear separation of concerns, MVVM, unidirectional data flow, repositories, use cases, and dependency injection. Use Kotlin Coroutines and Flow for asynchronous work.

### Core Android technologies

Use appropriate, maintained native Android APIs such as:

- CameraX for camera preview, capture, lifecycle handling, and image analysis.
- Jetpack Compose and Material 3 for UI.
- Room for structured library metadata and indexing state.
- DataStore for settings and small preferences.
- WorkManager for persistent, cancellable background jobs that should survive process death.
- Storage Access Framework (SAF) for user-selected files and folders.
- MediaStore where appropriate for user-visible exported files.
- Android Sharesheet and standard `Intent` contracts for sharing and receiving files.
- Android Keystore and BiometricPrompt for cryptographic key protection and authentication.
- ML Kit, Tesseract, OpenCV, or another suitable OCR/computer-vision engine only after evaluating offline support, accuracy, language coverage, app size, maintenance, and licence terms.

These are implementation options, not permission to add dependencies without review. Select the best maintained tools for the actual job. Record licences and attribution obligations for every third-party component. Do not bundle a library whose licence conflicts with the intended distribution model.

---

## 4. Information architecture and navigation

Keep the primary navigation compact and recognizable. A suggested structure:

1. **Home** — quick actions, recent files, pending scans, favorites, and useful shortcuts.
2. **Scan** — camera scanner and import-to-scan workflow.
3. **Library** — every stored document, folders, collections, tags, filters, and smart views.
4. **Tools** — PDF tools, image tools, OCR, conversion, and batch operations.
5. **Settings** — storage, privacy, security, OCR languages, appearance, backup, and help.

Use a prominent central Scan action or equally discoverable capture affordance. Avoid hiding the most common task behind several menus.

### Home screen

Show:

- A prominent **Scan document** action.
- Import from files and import from gallery shortcuts.
- Recent documents with useful thumbnails, names, dates, and file types.
- Favorites and pinned folders.
- Continue/recover an unfinished multi-page scan where possible.
- Quick access to common tools: merge PDF, compress PDF, split PDF, image-to-PDF, sign, and OCR.
- A clear storage summary, without alarming or misleading warnings.

Allow users to customize shortcuts and hide sections they do not use.

---

## 5. Universal document scanner

This is the most important workflow. It must feel immediate, accurate, and dependable.

### 5.1 Camera capture

Implement:

- Live camera preview with automatic document-boundary detection.
- Edge detection with a clearly visible, stable boundary overlay.
- Perspective correction and automatic four-corner detection.
- Automatic capture when the page is stable, in focus, and sufficiently well lit; include a manual shutter at all times.
- Auto-capture on/off, manual capture, tap-to-focus, exposure adjustment, flash/torch control, and camera switching where supported.
- Blur, glare, low-light, motion, and incomplete-page warnings where detection is reliable.
- Guidance for shadows, skew, fingers covering text, and page alignment.
- A capture timer and optional sound/haptic feedback.
- Batch capture for multi-page documents without repeatedly returning to the home screen.
- Front/back capture mode for ID cards and documents that require both sides.
- Book/document capture mode with page splitting and dewarping where technically feasible.
- The ability to retake, discard, reorder, duplicate, rotate, and crop pages before saving.

### 5.2 Capture presets

Provide useful presets such as:

- Document / paper
- Receipt
- Book / notes
- ID card
- Passport-sized page or travel document
- Business card
- Whiteboard
- Photo / image
- Custom

Presets should change relevant capture and processing defaults, not merely change a label.

### 5.3 Import sources

Users must be able to create a document from:

- Camera capture.
- One or many images from the photo picker.
- Files selected through Android's system file picker.
- A PDF or supported document already on the device.
- Another app's Android share action (`ACTION_SEND` and `ACTION_SEND_MULTIPLE` where appropriate).
- A scanned image opened from another app.

Never request broad storage access when the system picker or SAF can accomplish the task. Handle large imports, duplicate names, inaccessible providers, unsupported files, and cancelled imports gracefully.

### 5.4 Page correction and enhancement

For every captured or imported page, provide:

- Crop and adjust all four corners manually.
- Perspective correction.
- Rotate left/right and fine-angle straighten.
- Deskew and orientation detection.
- Page splitting and combining.
- Automatic crop with manual override.
- Brightness, contrast, exposure, highlights, shadows, and threshold controls.
- Background whitening where it does not destroy content.
- Shadow and uneven-light correction.
- Noise reduction and sharpening with sensible limits.
- Color, grayscale, black-and-white, and original-color modes.
- Adaptive thresholding for text-heavy pages.
- Undo/redo and reset-to-original.
- Before/after comparison.
- Batch-apply settings to selected pages.

Keep a non-destructive edit pipeline where possible. Preserve the original capture so the user can change filters or crop settings later.

### 5.5 Multi-page scan workspace

- Show page thumbnails in a reorderable strip or grid.
- Add pages, insert from gallery, retake, duplicate, rotate, delete, and split pages.
- Select multiple pages for batch actions.
- Display page count and save destination.
- Warn before discarding an unsaved scan.
- Auto-save draft scan sessions locally and recover them after an app restart or crash.
- Allow the user to set page size (automatic, A4, Letter, Legal, ID, or custom) and output orientation.

### 5.6 Scan output

Support:

- Multi-page PDF.
- Individual JPEG/PNG page exports.
- TIFF only if the chosen implementation can generate and read it reliably.
- Searchable PDF with an OCR text layer.
- Image-only PDF when the user prefers it.
- Optional PDF/A output only when the chosen PDF engine can create a standards-compliant result; verify the result rather than simply naming it PDF/A.

Allow page quality, image resolution, compression level, color mode, file naming, destination, and OCR language to be chosen without overwhelming first-time users.

---

## 6. OCR and intelligent document understanding

OCR must be a real, useful feature—not a label attached to an image.

### 6.1 OCR essentials

- Recognize printed text from scans, images, and PDFs.
- Offer offline OCR for supported languages. Clearly list which language packs are installed and which require a download.
- Support multiple languages in a single document where the engine permits it.
- Detect orientation and rotate pages for recognition when appropriate.
- Preserve page association and, where supported, text positions and reading order.
- Let users select, copy, and search recognized text.
- Search across the entire local library using OCR text.
- Display OCR confidence or uncertainty where available.
- Let users correct recognized text without altering the original page image.
- Re-run OCR for a page or an entire document.
- Make OCR jobs cancellable and show real progress.

### 6.2 OCR output formats

Export recognized content as:

- TXT.
- Searchable PDF.
- DOCX for editable text, with a clear explanation that complex original page layouts may not be reproduced perfectly.
- CSV or XLSX for recognized tables when the table extraction engine can produce structured rows and columns.

Never promise exact Word/Excel layout reconstruction from arbitrary scans. Show a preview and allow correction before export.

### 6.3 Document classification and data extraction

Offer on-device or explicitly opt-in intelligent processing to identify likely document types, such as:

- Receipts and invoices.
- Business cards.
- IDs and travel documents.
- Contracts and letters.
- Bank or account statements.
- Academic notes and certificates.
- Forms and applications.
- General documents.

Where reliable, extract useful fields such as merchant/vendor, date, invoice number, total, tax, phone number, email, address, and expiry date. Always show a review screen; never silently treat uncertain extraction as fact.

Allow users to export:

- Business-card details as vCard/contact data.
- Receipt and invoice tables as CSV/XLSX.
- Extracted text as TXT or DOCX.
- Selected fields as CSV.

Any AI/cloud document analysis must be clearly optional, disabled by default, and preceded by a clear explanation of what data leaves the device. Core document access must not depend on it.

---

## 7. Full PDF toolkit

Build a cohesive toolbox with a shared file picker, preview, progress handling, and export flow. Do not create separate disconnected screens for each tool.

### 7.1 Page and file management

Implement:

- Merge/combine multiple PDFs.
- Split a PDF by page ranges, individual pages, or a user-defined interval.
- Extract selected pages into a new PDF.
- Delete selected pages.
- Reorder pages using drag and drop.
- Duplicate pages.
- Rotate individual pages or all pages.
- Crop page boundaries.
- Insert blank pages or pages from another PDF/image.
- Replace a page with another page or image.
- Export selected pages as images.
- Convert images to a multi-page PDF.
- Convert a PDF page to PNG/JPEG at a chosen resolution.
- Add page numbers, headers, footers, and page labels.
- Add bookmarks and a table of contents where supported.
- Add a watermark (text or image), with position, opacity, scale, and page-range controls.
- Add stamps such as Draft, Approved, Confidential, or custom text.
- Add Bates numbering for users handling large sets of legal/business documents.

### 7.2 Reading, annotation, and markup

Provide a high-quality PDF reader with:

- Smooth pinch-to-zoom and page navigation.
- Continuous scroll and single-page modes.
- Page thumbnails and a page jump control.
- Text selection and copy for text-based/searchable PDFs.
- Search within a PDF with highlighted results.
- Bookmarks and reading position restoration.
- Highlight, underline, and strikethrough.
- Freehand drawing with pen, marker, and eraser.
- Text boxes and sticky notes/comments.
- Shapes, arrows, lines, and callouts.
- Color, stroke width, opacity, and annotation selection controls.
- Undo/redo and the ability to edit or remove annotations.
- Save annotations non-destructively when supported, or clearly offer a flattened copy.

### 7.3 Forms and signatures

- Fill interactive PDF form fields when supported.
- Support text, checkbox, radio, and dropdown fields where present.
- Add reusable personal signatures created by drawing or importing an image.
- Add initials, dates, and text fields.
- Resize, rotate, position, and duplicate signature elements.
- Provide a clear final review before export.
- Support flattening form fields/annotations into a shareable copy when requested.
- Keep saved signatures inside the protected local area and allow users to delete them.

Do not describe an inserted visual signature as a legally verified digital certificate or cryptographic identity. Clearly distinguish a drawn signature from a certificate-based digital signature. Implement certificate-based signing only if it can be done correctly and tested.

### 7.4 Compression and optimization

- Offer clear presets such as Maximum quality, Balanced, Small file, and Custom.
- Let users choose image downsampling, JPEG quality, grayscale conversion, and removal of unnecessary data where appropriate.
- Show estimated output size only as an estimate; show actual final size after processing.
- Preserve text/vector quality where possible.
- Never silently reduce resolution or remove content.
- Report when a file cannot be compressed meaningfully.

### 7.5 Security and cleanup tools

Implement carefully and verify the output:

- Password-protect a PDF using the strongest encryption supported by the selected standards-compliant PDF engine.
- Open password-protected PDFs after the user supplies the password.
- Remove a password only when the user knows the password and the PDF engine can legitimately decrypt the file.
- Set supported user permissions only when they are actually enforced by the PDF format/reader; explain that PDF permissions are not a substitute for secure storage.
- Apply a permanent redaction by removing underlying content from a new output file—not by drawing a black rectangle over text.
- Provide redaction preview and require confirmation before creating the redacted copy.
- Verify that redacted text/images cannot be recovered through normal text extraction or page rendering tests.
- Remove document metadata, comments, hidden annotations, and embedded attachments when requested and supported.
- Inspect document metadata, page count, dimensions, encryption, form fields, and embedded attachments.

For redaction and metadata sanitization, never report success if the content remains embedded in the output.

### 7.6 Recovery and diagnostics

- Attempt repair or recovery of damaged PDFs only as a best-effort operation.
- Preserve the original before recovery.
- Report what was recovered and what could not be recovered.
- Detect malformed, encrypted, password-protected, empty, and unsupported files.
- Provide meaningful error messages instead of crashes or unexplained blank previews.

### 7.7 Comparison and utility features

Where feasible, also include:

- Compare two PDFs side by side.
- Text difference highlighting for text-based PDFs.
- Page-size and page-count inspection.
- Extract embedded images and attachments.
- Document metadata editor (title, author, subject, keywords).
- Print through Android's print framework.

---

## 8. Image and document utility toolkit

A universal organizer should also handle common document-related image tasks.

### Image tools

- Compress images individually or in batches.
- Resize by dimensions or percentage while preserving aspect ratio.
- Crop, rotate, flip, and straighten.
- Convert supported formats such as JPEG, PNG, and WebP.
- Preserve transparency when the output format supports it.
- Convert HEIC/HEIF only on devices/API levels or with libraries that genuinely support decoding.
- Create a PDF from multiple images.
- Extract images from supported PDFs.
- Remove or replace backgrounds only when a reliable implementation is available; include a preview.
- Batch rename and batch export.
- Show original and output dimensions, format, and actual file size.

### Office and text document handling

Import, recognize, preview, organize, and share common formats where possible:

- PDF
- JPEG/JPG, PNG, WebP, and supported HEIC/HEIF
- TXT and CSV
- DOC/DOCX
- XLS/XLSX
- PPT/PPTX
- RTF and other commonly encountered formats when supported by a maintained renderer

The app does not need to recreate a complete Microsoft Office editor. It must, however, identify file types correctly, provide a reliable preview when supported, preserve originals, and make unsupported formats easy to open with an appropriate installed app. Do not display a fake preview or pretend to edit a format that the app cannot process.

### Optional specialist utilities

Add these if they can be implemented reliably without undermining the core app:

- QR/barcode recognition in scanned pages.
- Extract links, emails, phone numbers, and dates from OCR text.
- Batch file renaming using date, document type, or extracted fields.
- Split long scans by blank pages or detected page boundaries.
- Detect likely duplicate documents using file hashes and optional visual similarity.

---

## 9. The document organizer and personal library

The library must feel like a proper document-management system, not a basic file list.

### 9.1 Library structure

Support:

- Inbox / newly imported documents.
- Recent documents.
- All documents.
- Folders and nested folders.
- Custom collections.
- Tags and multiple tags per document.
- Favorites and pinned documents/folders.
- Archive.
- Trash with recovery and configurable retention.
- Smart folders based on rules.

A document may belong to a folder, collection, and multiple tags without creating confusing duplicate physical files. Model the library cleanly in the database.

### 9.2 Smart organization

Provide optional rules to classify and suggest names/categories using local OCR and metadata, for example:

- Detect likely receipt, invoice, ID, certificate, contract, or notes.
- Suggest a meaningful filename based on detected content and date.
- Suggest a destination folder or tags.
- Detect likely duplicates before importing or saving.
- Identify documents with expiry dates or renewal dates.
- Detect very large files and offer compression as an optional action.

Always allow the user to review, edit, accept, or reject suggestions. Never move, rename, delete, upload, or share a document automatically without the user's consent.

### 9.3 Search that actually works

Implement fast library search across:

- Filename.
- OCR-recognized content.
- Tags and folders.
- Document type.
- Dates and date ranges.
- File metadata where available.
- Extracted fields such as invoice number or merchant, if the user enables extraction.

Include:

- Instant search suggestions.
- Filters for file type, folder, tag, date, size, favorites, and OCR availability.
- Sort by name, date created, date modified, size, and type.
- Saved searches or smart views.
- Search highlighting and a way to jump to the matching page/text in a document.
- Search indexing that runs in the background and can be paused or rebuilt.

Use a suitable local indexing strategy, such as SQLite FTS, if appropriate. Keep search responsive on libraries with thousands of documents. Do not scan every file from scratch on each keystroke.

### 9.4 Document details and actions

Each document detail page should provide:

- Large preview/thumbnail.
- Filename and editable title.
- Type, page count, size, created date, modified date, and location.
- Tags, folder, and notes/description.
- OCR status and searchable text when available.
- Favorite, archive, rename, move, duplicate, export, share, print, and delete actions.
- Version/original information for non-destructive edits.
- A visible processing state if OCR or another task is still running.

### 9.5 Naming and templates

Let users create naming templates such as:

`{document_type}_{date}_{merchant_or_title}`

Support safe filename sanitization, user-selected date formats, automatic sequence numbers, and conflict handling. Never silently overwrite another file with the same name.

---

## 10. Local security, privacy, and data protection

Documents may contain identity, financial, academic, business, or personal information. Treat every document as sensitive by default.

### Required privacy behavior

- No mandatory account for core functionality.
- No ads, invasive analytics, tracking SDKs, or sale of user data.
- Do not upload documents, OCR text, thumbnails, filenames, or metadata in the background.
- Make network use explicit and minimal. Core offline functionality must remain available without internet.
- Request only permissions required for a user-initiated feature. Prefer Android Photo Picker, SAF, and scoped storage.
- Explain permissions in context and handle denial gracefully.
- Provide a clear privacy dashboard showing what is stored locally and any enabled backup/sync destinations.
- Provide controls to export all app data and permanently delete app-managed data.
- Clear temporary processing files after jobs complete or fail, with robust crash-recovery cleanup.

### Protected vault

Provide an optional private vault for sensitive documents:

- Protect access with device biometrics and/or a user-defined app PIN.
- Use Android Keystore-backed encryption with authenticated encryption such as AES-GCM, implemented using a reviewed cryptographic approach.
- Keep encryption keys out of source code, logs, preferences, and ordinary database fields.
- Handle key invalidation, device lock changes, biometric enrollment changes, and recovery limitations honestly.
- Encrypt document contents and sensitive metadata while at rest in the vault.
- Offer automatic vault lock after a configurable inactivity period.
- Hide vault previews in app switcher/notifications where practical.
- Do not claim that a PIN alone makes files encrypted unless the cryptographic key protection actually enforces it.

### Backup and restore

- Offer manual export/backup to a user-chosen folder or provider using SAF.
- If encrypted backup is implemented, encrypt it before writing to the destination and provide a recovery method that the user understands.
- Include documents, folder hierarchy, tags, notes, and settings where appropriate.
- Verify backup integrity and show completion only after verification.
- Provide restore preview and conflict handling.
- Make any cloud-provider integration explicit and opt-in. Never silently sync private documents.

### Logging and clipboard

- Never log document contents, OCR text, passwords, signatures, or private filenames in production logs.
- Avoid placing sensitive content on the clipboard without an explicit copy action.
- Where supported, mark sensitive copy operations appropriately and explain that clipboard behavior is controlled partly by Android and other apps.
- Never promise absolute screenshot prevention; explain and use platform-supported protections only where appropriate.

---

## 11. Performance requirements

The app must feel fast on ordinary mid-range Android devices, not only on a flagship phone.

### Implementation rules

- Never perform OCR, PDF rendering, image processing, file I/O, or database-heavy work on the main thread.
- Use structured concurrency, appropriate dispatchers, cancellation, and lifecycle-aware collection.
- Avoid loading full-resolution multi-page documents into memory at once.
- Use tiled/viewport-aware rendering or another memory-efficient PDF strategy.
- Generate and cache thumbnails asynchronously.
- Use bounded caches and release bitmaps/resources when no longer needed.
- Process large batches incrementally and provide cancellation/resume behavior where appropriate.
- Use WorkManager only for suitable durable background work; do not force every short task into a background worker.
- Do not repeatedly decode the same page or rerun OCR unnecessarily.
- Debounce search input and maintain a local index.
- Show meaningful progress for long-running tasks and preserve work across rotation/process recreation where practical.
- Prevent duplicate taps from launching multiple copies of the same operation.
- Keep scrolling smooth while thumbnails load.
- Avoid oversized dependencies and unnecessary runtime downloads.

### Performance validation

Measure and document performance on at least one mid-range physical Android device and one emulator. Set practical targets after measuring, including:

- Cold and warm startup time.
- Time from opening the scanner to a usable preview.
- Capture-to-preview latency.
- OCR throughput by page size and language.
- PDF page-render latency.
- Search response time on a large seeded library.
- Memory use during large multi-page PDF viewing and batch processing.
- Battery and thermal behavior during long OCR/image-processing jobs.

Do not invent benchmark results. Include device model, Android version, test file characteristics, and measured results in the delivery report.

---

## 12. User experience and visual design

Design the app as a premium, calm, utility-first product. The interface should feel trustworthy and precise—not like a cluttered collection of mini-apps.

### Visual direction

- Modern Android-native design using Material 3, refined typography, clear hierarchy, restrained surfaces, and purposeful spacing.
- Support light and dark themes; optionally support system dynamic color without making contrast or branding dependent on it.
- Use a restrained color system. Avoid excessive gradients, neon glow, glassmorphism, decorative 3D elements, and generic AI-generated-looking visuals.
- Use simple, consistent line icons with labels for important actions.
- Give scanned pages and document content visual priority.
- Use animation only when it clarifies transitions, capture feedback, page movement, or processing state.
- Make destructive actions visually distinct and confirm irreversible actions.

### Interaction quality

- Make common tasks achievable in very few steps.
- Use contextual toolbars that change based on the selected page/document.
- Provide undo for recoverable edits and a clear confirmation for permanent deletion/redaction.
- Use sensible defaults; expose advanced settings progressively.
- Never make users guess where a file was saved.
- Keep filenames, save location, format, and quality visible in the final save step.
- Preserve state across configuration changes and app restarts where appropriate.
- Provide helpful empty states, onboarding, permission explanations, loading states, and actionable error states.

### Accessibility and localization

- Full TalkBack semantics and meaningful content descriptions.
- Minimum accessible touch-target sizes and appropriate color contrast.
- Respect Android font scaling and display size.
- Do not communicate state through color alone.
- Support right-to-left layouts.
- Externalize all user-visible strings for localization.
- Make OCR language selection distinct from the app interface language.

---

## 13. Notifications, reminders, and optional conveniences

Do not turn a document utility into a noisy notification app. Add only user-controlled reminders that genuinely help.

Optional features:

- Expiry reminders for passports, IDs, insurance, warranties, certificates, and similar documents.
- Renewal or payment reminders for documents with a user-confirmed date.
- Reminder scheduling with Android's current notification permission behavior.
- User-defined reminder timing and the ability to disable all reminders.
- Home-screen widget for quick scan/import, if it can be maintained reliably.
- App shortcuts for Scan, Import, Search, and recent/favorite folders.

Never infer a critical date and schedule a reminder without the user reviewing and confirming it.

---

## 14. Reliability and error handling

Treat errors as part of the product, not as an afterthought.

Handle:

- Camera permission denied, camera unavailable, camera disconnect, and capture failure.
- Low storage and storage becoming unavailable during a save.
- Corrupt, empty, encrypted, password-protected, and unsupported files.
- OCR engine or language-pack unavailable.
- Process death during capture, import, OCR, compression, export, or backup.
- User cancellation and navigation away during a job.
- Duplicate file names and conflicting restore operations.
- Network unavailable for an explicitly requested online feature.
- Large pages, unusual image dimensions, and malformed document metadata.

Use typed domain errors and user-readable messages. Log diagnostic context without logging document contents or other sensitive data. Never swallow an exception and show a success state.

---

## 15. Testing and quality gates

Testing is mandatory. A successful build is not proof that the app works.

### Unit tests

Test:

- Filename generation and conflict resolution.
- Folder/tag/collection rules.
- Search indexing and query behavior.
- PDF page-range parsing and ordering.
- Image-processing parameter validation.
- OCR result mapping and correction persistence.
- Vault authentication/key-state logic.
- Backup manifest and integrity verification.
- Database migrations.

### Integration tests

Test:

- Camera capture and scan-session persistence.
- Multi-page PDF creation.
- Import through SAF and Android Sharesheet.
- PDF merge, split, rotate, reorder, and compression.
- Annotation save/reopen.
- Searchable PDF creation and text search.
- OCR indexing and search across documents.
- Vault encryption/decryption and lock behavior.
- Backup/restore with folders and tags.
- Cancellation and process-death recovery for long-running tasks.

### UI and device tests

Test on multiple Android versions and screen sizes, including:

- First launch and denied permissions.
- Capture in bright, dim, and uneven lighting.
- Single-page and large multi-page scans.
- Large PDF navigation and annotations.
- Rotation, dark mode, font scaling, and accessibility navigation.
- Low-storage behavior.
- Large image/PDF import and export.
- App backgrounding and process recreation during jobs.

### Security tests

- Verify vault files are encrypted at rest.
- Verify keys and passwords are not present in logs or plain preferences.
- Verify redaction output no longer contains redacted text or recoverable underlying content using available extraction/rendering checks.
- Verify metadata removal on representative supported PDFs.
- Verify no document content is transmitted during offline workflows.
- Review all permissions, network calls, dependencies, and third-party SDKs.

### Build quality

Before declaring completion:

- Run `assembleDebug`, relevant release build tasks, unit tests, instrumentation tests, and lint/static analysis.
- Fix compilation errors, crashes, major warnings, and dependency conflicts.
- Verify migrations from previous database versions.
- Verify the app can be installed on a clean device.
- Test a release-like minified build if code shrinking is enabled.
- Provide a list of tests run and any known limitations.

---

## 16. Development workflow and execution instructions

Follow this order, but continue through all phases rather than stopping after a visually impressive first screen.

### Phase 1 — Project foundation

- Inspect the repository and available build environment before changing files.
- Establish the app architecture, modules, dependency versions, theme, navigation, database, storage layer, and error model.
- Create a functioning app shell and verify it builds and installs.

### Phase 2 — Core scanner

- Implement CameraX preview, edge detection, capture, crop, perspective correction, enhancement, multi-page workflow, draft recovery, and PDF/image export.
- Validate the full scan-to-save workflow on a physical device.

### Phase 3 — PDF viewer and toolkit

- Implement reliable PDF rendering, page management, annotation, merge/split, rotation, compression, protection, signatures, and redaction.
- Test each operation by reopening and inspecting the exported output.

### Phase 4 — OCR and search

- Add real OCR, offline language management, searchable PDFs, text export, indexing, and full-text library search.
- Measure recognition and indexing speed using representative documents.

### Phase 5 — Organizer

- Add folders, nested folders, tags, collections, smart folders, favorites, archive, trash, batch actions, duplicate detection, and document details.

### Phase 6 — Image and format utilities

- Add batch image processing and the remaining supported format workflows.
- Clearly label unsupported or partial capabilities.

### Phase 7 — Security and backup

- Implement the protected vault, Keystore-backed encryption, privacy controls, verified backup/restore, and sensitive-data cleanup.

### Phase 8 — Polish and release readiness

- Complete accessibility, responsive layouts, performance work, tests, lint, crash handling, documentation, and release configuration.

### Execution rules

- Work directly in the project repository and create real source files.
- Do not stop after producing a plan. Start implementing immediately.
- Do not ask the user to make routine engineering decisions. Choose sensible defaults, document them, and proceed.
- If a capability is too large for one pass, implement the highest-value complete version first, then continue. Do not replace it with a fake button or misleading placeholder.
- If an external API, cloud service, paid SDK, API key, certificate, or account is required, do not invent credentials. Build a local-first alternative where possible and document the optional setup.
- Do not download or execute untrusted binaries or shell scripts without reviewing their source and integrity.
- Maintain a concise implementation checklist and update it as features are completed.
- After each major phase, compile and run the relevant tests before moving on.
- When blocked, explain the precise blocker and complete all independent work that remains possible.

---

## 17. Definition of done and acceptance criteria

The app is not complete until all of the following core workflows work end to end:

### Scanner acceptance

- A user can launch the app and scan a physical page.
- The app detects/corrects page boundaries, supports manual adjustment, and lets the user enhance the result.
- The user can capture multiple pages, reorder them, retake one, and delete one.
- The app saves a valid multi-page PDF and individual image pages.
- A draft scan survives an interrupted session where practical.

### OCR and search acceptance

- The app can recognize text in a supported offline language.
- It can create a searchable PDF or store indexed OCR text linked to the correct page.
- A user can search for a word that appears inside a scan and open the matching document/page.
- OCR uncertainty and unsupported languages are handled honestly.

### PDF toolkit acceptance

- Merge, split, rotate, reorder, extract, compress, annotate, and export operations produce valid files.
- Password protection works with a compatible external PDF reader.
- Redaction removes underlying content rather than merely covering it visually.
- Signatures and form filling are saved correctly in the exported output.

### Organizer acceptance

- A user can create folders, nested folders, tags, and collections.
- A document can be moved, renamed, favorited, archived, restored from trash, and found through search.
- Batch actions work without losing or overwriting source files.

### Privacy acceptance

- Core workflows work offline.
- No document content is transmitted during local workflows.
- The optional vault actually encrypts its stored contents.
- Permissions are minimal and requested in context.
- Backup and restore are explicit and integrity-checked.

### Quality acceptance

- No visible control is inert.
- No known critical crash or data-loss bug remains.
- Large-file workflows do not freeze the UI or routinely exhaust memory on the tested device.
- The application builds, installs, and runs in a release-like configuration.
- The README explains setup, architecture, supported formats, OCR languages, permissions, privacy behavior, build steps, and known limitations.

---

## 18. Required final deliverables

When implementation is complete, provide:

1. Complete native Android source project.
2. Installable debug APK and release-ready AAB/APK as appropriate for the environment. Do not claim a release artifact exists unless it was successfully built.
3. README with setup, build, architecture, features, supported formats, OCR language details, privacy model, and troubleshooting.
4. Dependency and licence inventory.
5. Test report showing commands run, test results, and device/emulator details.
6. Performance report with actual measurements, not estimates presented as facts.
7. Known limitations and a prioritized list of remaining improvements.
8. A concise feature checklist distinguishing **implemented and tested**, **implemented but not fully verified**, and **not implemented**.

## Final instruction

Build this as a dependable everyday document tool that a person can trust with their most important paperwork. Prioritize correctness, speed, privacy, and ease of use over feature-count marketing. A smaller set of thoroughly working tools is better than a huge menu of unreliable ones—but the final product should systematically work toward the complete feature set specified above. **Do not declare the project finished until the core acceptance criteria have been demonstrated with real files and real device workflows.**
