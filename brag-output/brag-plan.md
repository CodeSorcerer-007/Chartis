# Brag Plan: Chartis

## What is this app?
Chartis is a zero-internet, offline-first Android document scanner, searchable PDF & office utility suite, FTS4 OCR organizer, and AES-256-GCM Keystore vault.

## The angle
Scanning a 2-page PDF shouldn't require a cloud account, ads, or Wi-Fi. Chartis packs an entire desktop-grade PDF workbench, offline ML Kit Latin OCR, and hardware-backed encrypted vault into one private APK on your phone.

## Hook (first 2-3 seconds)
A tilted physical document drops onto a dark slate viewfinder (`#0B1120`), four corner markers snap cleanly in royal blue & teal, and headline typography locks in: **"Scan, OCR & lock PDFs — zero internet needed."**

## Key moments (the middle)
- Simulated **Chartis Scanner** mobile screen: user taps the blue Shutter button (`Capture page`), *Magic Doc* illumination sweep whitens background shadows, `Pages (1)` unlocks `Save`, exporting a **Searchable PDF (A4)**.
- Simulated **Viewer + Offline Toolkit**: 4 sequential feature cards arrive crisply onto beat windows (`Searchable PDF & Merge`, `Permanent Redaction & AES-256`, `Room FTS4 • 10 ms / 300 Docs`, `DOCX • XLSX • PPTX Offline`) while a highlighted OCR invoice card updates cleanly.
- Real measured benchmarks from on-device Pixel 3a XL runs (`431 ms` cold start, `10 ms` FTS4 search, `0` internet permissions).

## Outro / punchline
Private Encrypted Vault shield (`AndroidKeyStore + PBKDF2 120k + CHV1 AES-256-GCM`) clicks shut cleanly, revealing **Chartis — Private by Architecture** + **`CodeSorcerer-007/Chartis`**.

## User flow worth showing
**Capture** (CameraX quad detection + Shutter tap) → **Magic Doc & Save** (Auto perspective dewarp + Searchable PDF export) → **Search & Vault** (Offline OCR FTS4 search + Encrypted Vault lock).

## Tone
- Preset: `app-store` (refined with `polished` technical precision)
- Creative direction: crisp mobile product launch film grounded in dark Material 3 surfaces (`#0B1120`, `#1E293B`, `#1D4ED8`, `#5EEAD4`)
- Interpretation: energetic UI transitions paired with confident, readable holds (`>= 1.2s` settled text per scene) and restrained, non-flashy accents.

## Format: landscape — 1920x1080
## Duration: 18s (540 frames @ 30 fps)

## Visual identity (from the project)
- Background: `#0B1120` (Chartis Dark background) & `#111827` (surface)
- Accent: `#1D4ED8` / `#93C5FD` (primary) and `#0F766E` / `#5EEAD4` (secondary)
- Text: `#F1F5F9` (primary text) and `#CBD5E1` (muted body)
- Display font: `Inter`
- Body font: `Inter` + `JetBrains Mono` (metrics/pills)
- Strongest visual element: Chartis's real Scanner bottom bar (`Import | Manual | Capture page | Pages (1) | Save`) + Paper document perspective snap & AES-256 Vault card.

## Share copy (draft)
Built Chartis: an offline-first Android document scanner, searchable PDF toolkit, FTS4 OCR organizer, and AES-256-GCM vault with zero internet permissions.

## Audio direction
- Role: upbeat, crisp electronic pulse bed with clean UI interaction taps
- Music: `happy-beats-business-moves-vol-1-by-ende-dot-app.mp3` (120.19 BPM, CC BY 4.0)
- Music treatment: 0.4s soft fade-in, `0.38` gain under scenes, 1.5s fade-out at `16.5s–18.0s`
- Music cue guidance: bundled preset read (`happy-beats-business-moves-vol-1-by-ende-dot-app.music-cues.md`, 120.19 BPM). Strong cues inside window: `16.02s`, `17.02s`; beat grid every `0.50s` starting at `3.02s` (`3.02, 3.52, 4.02, ... 18.02`).
- Audio-reactive treatment: subtle (optional RMS aura modulation on stage glow; no waveform bars)
- SFX posture: sparse, low/medium high-frequency risk SFX locked to shutter tap, Magic Doc snap, sequential feature cards, and Vault shield lock
- Audio-coupled moments:
  - Scene 2 shutter click (`4.6s`), Magic Doc enhancement snap (`5.8s`)
  - Scene 3 sequential feature cards arriving on beats (`9.52s`, `10.02s`, `10.52s`, `11.02s`)
  - Scene 4 Vault shield lock & final Chartis logo landing (`16.02s` strong beat)
- Restraint rule: never play sharp high-frequency chimes on every label; keep SFX subordinate to crisp typography.

## Storyboard

### Scene 1 — Hook & Zero-Cloud Claim — 3.5s (`0.0s–3.5s`)
Tilted physical invoice sheet lands over the dark `#0B1120` workspace with glowing corner handles (`#5EEAD4`). Corner quad snaps straight, stamping `ZERO INTERNET PERMISSIONS`. Headline reveals cleanly word-by-word: **"Scan, OCR & Lock PDFs"** / *"100% offline inside Android."*
Sequential/interaction: yes — quad corners snap tight at `1.1s` after landing (`drop_001.ogg` / `impactSoft_medium_001.ogg`)
Audio intent: crisp opening arrival into the upbeat beat entering at `3.02s`
Audio-coupled idea: quad lock lands at `3.02s` beat
Music: upbeat (`happy-beats-business-moves-vol-1-by-ende-dot-app.mp3`)
Transition mood: clean whip/morph → Scene 2

### Scene 2 — Live Scanner Capture → Magic Doc — 5.0s (`3.5s–8.5s`)
Center-left simulated **Chartis Scanner** handset (`Capture presets: Document / Receipt / Book / ID Card`, bottom bar `Import | Manual | [Shutter] | Pages (0→1) | Save`) + right-hand live step callouts. Simulated cursor glides to the blue Shutter button and taps (`4.53s`), flash sweep activates *Magic Doc* illumination whitening on the preview sheet, `Pages (1)` turns active & blue `Save` enables, tapping Save outputs `invoice_2026_Document.pdf (Searchable PDF • A4)`.
Sequential/interaction: yes — cursor moves to shutter (`4.53s` click), Magic Doc sweep completes (`5.53s` switch), `Pages (1)` + `Save` badge updates (`6.52s`)
Audio intent: authentic tactile camera-to-PDF workflow
Audio-coupled idea: UI click (`click_003.ogg` at `4.53s`) + Magic Doc switch (`switch_007.ogg` at `5.53s`) + soft card slide (`card-slide-1.ogg` at `6.52s`)
Transition mood: carry across → Scene 3

### Scene 3 — Toolkit & 10 ms FTS4 OCR Workbench — 5.3s (`8.5s–13.8s`)
Left card displays an OCR-indexed page preview with live keyword match highlighting (`FTS4 Match • 10 ms`) + format support chips (`PDF • DOCX • XLSX • PPTX • HEIC`). Right column reveals 4 Chartis utility cards arriving neatly across alternating/spaced beats (`9.52s`, `10.02s`, `10.52s`, `11.02s`) and holding steady together for >2.5s so every card stays effortlessly legible:
1. **16 Offline Tools** — Merge, Split, Redact, AcroForms, Repair
2. **Bundled Latin OCR** — Invisible text layer + Invoice extraction
3. **10 ms FTS4 Search** — Tested across 300 indexed documents
4. **431 ms Cold Start** — R8 release APK (`72.26 MB`, 0 lint errors)
Sequential/interaction: yes — 4 cards slide in sequentially with soft card SFX
Audio intent: structured cadence showing capability breadth
Audio-coupled idea: beat-grid card arrivals (`card-slide-1.ogg` / `click_002.ogg`)
Transition mood: blur swap → Scene 4

### Scene 4 — Private Vault & Chartis Finale — 4.2s (`13.8s–18.0s`)
Dark security slate highlights **Private Encrypted Vault** card (`AndroidKeyStore + PBKDF2 120k + CHV1 AES-256-GCM • FLAG_SECURE`) as shield padlock snaps closed (`14.52s`). Screen resolves cleanly at **`16.02s` strong cue** into the **Chartis** emblem, headline **"Private by Architecture. Zero Cloud."**, and footer **`CodeSorcerer-007/Chartis • Kotlin + Jetpack Compose`** holding dead still until `18.0s`.
Sequential/interaction: yes — Vault lock shield latches (`14.52s`), Chartis mark locks on strong beat (`16.02s`)
Audio intent: reassuring finality with resonant bell hit
Audio-coupled idea: Vault lock + brand hit (`impactBell_heavy_000.ogg` at `16.02s`), music fades cleanly `16.5s–18.0s`

**Music mood for this video:** upbeat
**Audio summary:** An energetic 120 BPM electronic bed lifts Scene 2–3's tactile capture clicks and beat-locked toolkit cards before anchoring a crisp Vault bell resolution and gentle fade-out.
