# Ultra Player

A modern Android video player (`minSdk 26` / `targetSdk 35`) built on **AndroidX Media3** and a custom **OpenGL ES 2.0 Shader Engine**, combining a complete **Ultra Player** power-user experience with **real-time video color & saturation grading**, a live **Multi-Theming Engine (Material 3 vs. ColorOS 17 Fluid Design)**, and an **in-built GitHub OTA Updater**.

---

## Download & Install
- **Direct APK (No `.zip`):** Download the latest `UltraMxPlayer-v….apk` directly from **[Releases → Latest](../../releases/latest)** and install, or update directly inside **Menu → Settings & OTA**.

---

## UI Previews

| Folders (Light) | Folders (Dark) | Videos (Light) | Videos (Dark) |
| :---: | :---: | :---: | :---: |
| ![Folders Light](docs/screenshots/folders-light.jpg) | ![Folders Dark](docs/screenshots/folders-dark.jpg) | ![Videos Light](docs/screenshots/videos-light.jpg) | ![Videos Dark](docs/screenshots/videos-dark.jpg) |

| Themes (Light) | Themes (Dark) | About (Light) | About (Dark) |
| :---: | :---: | :---: | :---: |
| ![Themes Light](docs/screenshots/themes-light.jpg) | ![Themes Dark](docs/screenshots/themes-dark.jpg) | ![About Light](docs/screenshots/about-light.jpg) | ![About Dark](docs/screenshots/about-dark.jpg) |

---

## Key Features

### Ultra Player Power-User Playback
- **Decoder Modes (`HW+` / `HW` / `SW`):** Switch hardware-accelerated (`HW+` with GPU shader post-processing, `HW` standard) and software-preferred (`SW`) decoding on the fly without losing playback position.
- **Precision Touch Gestures:**
  - Left vertical swipe: **Screen Brightness** (`0–100%`)
  - Right vertical swipe: **Media Volume & Software Boost** (`0–200%`)
  - Horizontal swipe: **Frame-accurate Scrubbing** with delta preview
  - Double-tap left/right: **Configurable Skip** (`5s / 10s / 15s / 20s / 30s / 60s`); keep tapping to add up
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
- **Clear Lens (optional glass style):** Live glass bars, chips and buttons across all four tabs and the player, five new folder card styles, and a separate player layout. Off by default; switching it off restores the previous look.
- Supports **System / Light / Dark / AMOLED Pure Black** modes and 4 curated accent themes (*Aqua Glass*, *Emerald Silk*, *Violet Mist*, *Sunset Amber*).

### Built-in OTA Updater
- Queries `update.json` on GitHub Releases (`releases/latest/download/update.json`), compares `versionCode`, displays release changelog, downloads the direct `.apk` with live progress, and launches Android's package installer via `FileProvider`.

#### Publishing an update
1. In `app/build.gradle.kts`, raise `versionCode` and `versionName`.
2. In `CHANGELOG.md`, add a section titled `## v<versionName>`. Its text is the "what's new" shown in the app's update popup.
3. Push to `main`. GitHub Actions builds the APK, checks its version and signature, publishes it with `update.json`, and only then removes the previous APK. Installed apps offer the update the next time they are opened.

Installed apps only accept updates signed with the same key. That key is stored in the repository's Actions cache; `keep-signing-key.yml` reads it twice a week so GitHub does not delete it.

---

## Building
Built automatically via GitHub Actions (`.github/workflows/build.yml`), publishing direct signed `.apk` releases and `update.json`:
```bash
gradle assembleRelease --no-daemon
```
