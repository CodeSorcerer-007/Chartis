# Hyperframes Composition Brief: Chartis

## Objective
Create a crisp 18-second launch/brag video for **Chartis** (offline-first Android document scanner, PDF/office utility suite, FTS4 OCR organizer, and AES-256-GCM Keystore vault).

## Output
- Composition directory: `brag-output/composition/`
- Rendered video: `brag-output/brag.mp4`
- Format: landscape — `1920x1080`, `30` fps
- Duration: `18` seconds

## Source Material
- Project root: `E:\Chartis`
- Primary files read: `README.md`, `core/ui/src/main/kotlin/com/chartis/core/ui/ChartisTheme.kt`, `feature/scanner/src/main/kotlin/com/chartis/feature/scanner/ScannerScreen.kt`, `docs/TEST_AND_PERFORMANCE_REPORT.md`
- Product name: `Chartis`
- Tagline / strongest claim: `Privacy-first, offline-first Android document scanner, PDF suite, OCR & AES-256 vault — Zero internet permissions.`
- Key UI or visual moment to recreate: Simulated Chartis CameraX Scanner screen showing presets (`Document`, `Receipt`, `Book / Notes`, `ID Card`), live corner snap overlay, shutter capture, *Magic Doc* enhancement, `Pages (1)`, and `Save` to Searchable PDF (`A4`), plus Private Vault shield lock & verified benchmark cards.
- Copy that must appear verbatim:
  - `Chartis`
  - `ZERO INTERNET PERMISSIONS`
  - `Scan, OCR & Lock PDFs`
  - `Capture page`
  - `Pages (1)`
  - `Save`
  - `Searchable PDF`
  - `10 ms FTS4 Search`
  - `431 ms Cold Start`
  - `AndroidKeyStore + PBKDF2 120k + AES-256-GCM`
  - `CodeSorcerer-007/Chartis`

## Creative Direction
- Tone preset: `app-store` + `polished`
- Creative direction: precision mobile studio showcase grounded in Chartis Dark Material 3 theme
- Interpretation: clean typographic hierarchy, snappy GSAP `power4.out` / `expo.out` entrances, zero bounce/float slop, comfortable reading holds (`>= 1.2s` per block), and tactile transitions anchored to real product state changes.
- Angle: Desktop-grade document workflow running 100% locally on an Android phone with zero cloud calls.
- Hook: Skewed invoice sheet drops into dark viewfinder, snaps four cyan/blue corner markers (`ZERO INTERNET PERMISSIONS`), headline resolves cleanly.
- Outro / punchline: Encrypted Vault lock clicks shut into Chartis logo (`Private by Architecture. Zero Cloud.`) + `CodeSorcerer-007/Chartis`.
- Avoid: Generic SaaS claims, bouncing cards, purple-blob defaults, wireframe waveform bars, illegible rapid-fire text.

## Visual Identity
- Background: `#0B1120` (Chartis Dark `background`), `#111827` (surface), `#1E293B` (surfaceVariant)
- Text: `#F1F5F9` (ink), `#CBD5E1` (secondary ink)
- Accent: `#1D4ED8` (Chartis primary royal blue), `#93C5FD` (primary light), `#5EEAD4` (secondary teal)
- Display font: `Inter`
- Body font: `Inter`, `JetBrains Mono` for badges/code/stats
- Visual references from the project: Material 3 dark slate palette from `ChartisTheme.kt`, Scanner bottom bar (`Import | Manual | Shutter | Pages (1) | Save`) from `ScannerScreen.kt`, real Pixel 3a XL test numbers from `TEST_AND_PERFORMANCE_REPORT.md`.

## Storyboard Summary
1. `Scene 1 (hook)` — `0.0s–3.5s` (`3.5s`): Invoice card drops onto dark viewfinder, 4 corner markers snap straight (`ZERO INTERNET PERMISSIONS`), title *"Scan, OCR & Lock PDFs — 100% offline inside Android"* holds cleanly.
2. `Scene 2 (scanner)` — `3.5s–8.5s` (`5.0s`): Chartis Scanner UI frame (`Document | Receipt | Book / Notes | ID Card`) with simulated cursor tapping circular Shutter (`4.53s`), *Magic Doc* enhancement sweep brightening page (`5.53s`), `Pages (1)` + `Save` turning active and emitting `Searchable PDF • A4`.
3. `Scene 3 (workbench)` — `8.5s–13.8s` (`5.3s`): Left OCR document highlight card (`FTS4 Match • 10 ms`, `PDF • DOCX • XLSX • PPTX • HEIC`) paired with 4 crisp right-side capability/benchmark cards arriving across beats (`9.52s`, `10.02s`, `10.52s`, `11.02s`) and holding steady together through `13.8s`.
4. `Scene 4 (vault-outro)` — `13.8s–18.0s` (`4.2s`): Private Vault AES-256-GCM lock shield engages (`14.52s`) and transitions into Chartis emblem + `"Private by Architecture. Zero Cloud."` + `CodeSorcerer-007/Chartis` locked cleanly on `16.02s` strong beat through `18.0s`.

## Audio
- Audio role: upbeat crisp electronic music bed + sparse tactile UI/reveal SFX
- Music: `assets/music/happy-beats-business-moves-vol-1-by-ende-dot-app.mp3` (`data-volume="0.35"`, `data-fade-in="0.4"`, `data-fade-out="1.5"`)
- Music cue guidance: 120.19 BPM preset (`happy-beats-business-moves-vol-1-by-ende-dot-app.music-cues.json`): beat grid `3.02, 3.52, 4.02, ...`; strong cue at `16.02s`.
- SFX selected (low/medium HF risk):
  - `assets/sfx/impact/impactSoft_medium_001.ogg` (0.18s, warm, low HF) — quad lock & scene transition (`3.02s`, `8.52s`)
  - `assets/sfx/interface/click_003.ogg` (0.01s, low HF) — shutter tap (`4.53s`)
  - `assets/sfx/interface/switch_007.ogg` (medium HF) — Magic Doc toggle / Save (`5.53s`, `7.02s`)
  - `assets/sfx/casino/card-slide-1.ogg` (medium HF) — Toolkit feature cards (`9.52s`, `10.52s`)
  - `assets/sfx/impact/impactBell_heavy_000.ogg` (medium HF) — Vault lock + Chartis finale (`16.02s`)
- Restraint rule: zero overlapping harsh high-frequency hits; readability and hold times stay primary.
