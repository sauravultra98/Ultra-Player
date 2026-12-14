# Ultra Player

A modern Android video player (`minSdk 26` / `targetSdk 35`) built on **AndroidX Media3** and a custom **OpenGL ES 2.0 Shader Engine**, combining a complete **Ultra Player** power-user experience with **real-time video color & saturation grading**, a live **Multi-Theming Engine (Material 3 vs. ColorOS 17 Fluid Design)**, and an **in-built GitHub OTA Updater**.

---

## Download & Install
- **Direct APK (No `.zip`):** Download `UltraMxPlayer-v1.20.26.apk` directly from **[Releases → Latest](../../releases/latest)** and install, or update directly inside **Menu → Settings & OTA**.

---

## UI Previews

| Dual-Tone Pill Header & Folders | 3-Column Colorful AMOLED | Video List (Ultra Player Badges) | Card-Based Themes Studio |
| :---: | :---: | :---: | :---: |
| ![Dual-Tone Pill Header & Folders](docs/screenshots/home-dualtone-folders.svg) | ![3-Column Colorful AMOLED](docs/screenshots/home-grid-columns.svg) | ![Video List MX Pro](docs/screenshots/video-list-mxpro.svg) | ![Card-Based Themes Studio](docs/screenshots/themes-studio-cards.svg) |

| Circular Glass Avatar & Cropper | Clean Player (Custom Bars) | 3-Slider Saturation Studio | RadioButton Frosted Popups |
| :---: | :---: | :---: | :---: |
| ![About & Profile Cropper](docs/screenshots/about-profile-crop.svg) | ![Clean Player Custom Bars](docs/screenshots/player-clean-bars.svg) | ![Saturation & Filter Studio](docs/screenshots/player-filters.svg) | ![RadioButton Frosted Popups](docs/screenshots/player-radio-popups.svg) |

---

## Key Features

### Ultra Player Power-User Playback
- **Decoder Modes (`HW+` / `HW` / `SW`):** Switch hardware-accelerated (`HW+` with GPU shader post-processing, `HW` standard) and software-preferred (`SW`) decoding on the fly without losing playback position.
- **Precision Touch Gestures:**
  - Left vertical swipe: **Screen Brightness** (`0–100%`)
  - Right vertical swipe: **Media Volume & Software Boost** (`0–200%`)
  - Horizontal swipe: **Frame-accurate Scrubbing** with delta preview
  - Double-tap left/right: **Configurable Skip** (`5s / 10s / 15s / 30s`)
  - Long-press anywhere: **Instant 2.0x Speed Boost** (release to return)
  - Pinch-to-Zoom & Drag Pan (`50%–400%`) + Aspect Ratio cycle (`Fit`, `Fill`, `Stretch`, `16:9`, `4:3`, `Original`)
- **Control Lock & Kids Lock:** Lock on-screen controls with quick corner unlock or gesture lock.
- **Audio Engine:** Multi-track audio switcher, **5-band Equalizer** (*Flat, Bass Boost, Cinema, Voice, Night*), **200% Loudness Booster**, and **Audio Sync Offset** (`-2.0s` to `+2.0s`).
- **Subtitle Engine:** Auto-loads matching external `.srt` / `.vtt` / `.ass` / `.ssa` files, supports embedded tracks, file picker loading, **Subtitle Delay** (`-10s` to `+10s`), font size, vertical position, and background opacity.
- **PiP, Background Play, A-B Repeat, Sleep Timer & Frame Capture:** Full Picture-in-Picture with remote actions, background audio foreground notification, A-B loop markers, sleep timer, and filtered GPU screenshot capture to `Pictures/Ultra Player`.
- **Media Library & Network Streams:** Folder browser, All Videos list/grid toggle, search, sorting, playback resume badges, Favorites, and direct URL streaming (`HTTP/HTTPS/HLS/DASH/RTSP`).

### Real-Time Video Saturation & Filter Studio
Powered by a custom `GLES20` fragment shader (`SurfaceTexture` -> `GL_TEXTURE_EXTERNAL_OES`) with zero frame drops while adjusting sliders:
- **Saturation** (`0%–200%`), **Brightness**, **Contrast**, **Vibrance**, **Color Warmth**, **Tint**, **Gamma**, **Sharpness**, and **Vignette**.
- **1-Tap Presets:** *Original*, *Vivid HDR*, *Cinema*, *Anime Vibrant*, *Night Comfort*, *B&W Noir*.
- **Hold-to-Compare** original vs. graded frame and optional **Save as Default** across videos.

### Multi-Theming Engine (Material 3 vs. ColorOS 17 Fluid Design)
Switch design languages live from the top bar toggle or Settings:
- **Material 3 Expressive:** Tonal surface hierarchy, Material cards, crisp elevation, edge-to-edge bottom navigation bar, and Material You / custom accents.
- **ColorOS 17 Fluid Design:** Luminous translucent glass panels (`RenderEffect` backdrop blur on Android 12+ with graceful fallback), subtle 1px inner light borders, floating **Fluid Glass Bottom Capsule**, **Fluid Cloud Live Pill**, superellipse geometry, and spring-physics (`SpringAnimation`) interactions.
- Supports **System / Light / Dark / AMOLED Pure Black** modes and 4 curated accent themes (*Aqua Glass*, *Emerald Silk*, *Violet Mist*, *Sunset Amber*).

### Built-in OTA Updater
- Queries `update.json` on GitHub Releases (`releases/latest/download/update.json`), compares `versionCode`, displays release changelog, downloads the direct `.apk` with live progress, and launches Android's package installer via `FileProvider`.

---

## Building
Built automatically via GitHub Actions (`.github/workflows/build.yml`), publishing direct signed `.apk` releases and `update.json`:
```bash
gradle assembleRelease --no-daemon
```
