# Changelog

## v1.31.7
- Smoother after every jump: the picture no longer stands still while the sound starts, which took about a quarter of a second with Bluetooth and longer when opening a video.
- Customize popups in the tabs and in the player are blurred again on all phones with blur. On some phones they were just see-through.
- Slider knobs in the Customize popups use your accent colour.
- About: the border around the profile photo is thinner (3 dp).

## v1.31.6
- Fixed: holding the profile icon closed the app.
- Player popups in Clear Lens are now dark frosted glass with white writing, so names and numbers stay readable over any video.
- The player's Customize popup no longer blurs the whole screen. Only the popup is glass, and you see every change on the player.
- Reset moved to the top left in the Customize and Color popups, away from Done and Close.
- About: the first card has a soft picture of your profile photo and a glass plate like the folder cards.

## v1.31.5
- Jumping in a video is smoother: the play button and the loading circle no longer flicker on every jump, quick skips no longer pile up, and big videos load less after each jump.
- Jumps land closer to the place you chose, and a skip can no longer end where it began.
- Playlists show the size of all their videos together.
- About: What's New always shows the newest three versions, and the buttons look like the ULTRA Player logo.
- Dialogs, the video menu and the Customize windows follow the Popup Menu Blur and opacity settings.
- The glass behind the ULTRA Player logo is 5% bigger.

## v1.31.4
- Videos that are still downloading now show up, marked with an arrow in front of the name. For this, allow "All files access" when the app asks, or later with Show Downloading Videos in the filter menu.
- They are found in every folder, not only in Download and Movies, and the list updates when you come back to the app.
- Deleting a video that is not in Android's own list no longer fails.

## v1.31.3
- Clear Lens player: the circles right beside Play are 15% bigger, so the buttons step down in size from the middle to the outside.

## v1.31.2
- The player's customize popup is much smaller. The tab names sit in two short rows with Reset and Done beside them, and it covers less of the video.
- All tab names are visible at once, also when the phone is upright.
- Seekbar tab: thumb and style choices take one line each.

## v1.31.1
- Seek bar Color Glow has a new look: your accent colour turning white at the end, with a soft light behind it. No dot, and it no longer moves.
- Less heat and battery use: videos without a filter are drawn in a much lighter way, also with glass switched on.
- Background play no longer decodes the picture, only the sound.
- The player asks the screen for 60 Hz, unless the video itself has more pictures per second.
- 60 FPS mode rests while paused and when the phone gets hot.
- The screen can now turn off by itself while a video is paused or over.
- After a video that only works with the software decoder, the next one goes back to the decoder you chose.

## v1.31.0
- Skipping adds up: double tap a side, then keep tapping for 20, 30, 40 seconds and more. Only the progress bar appears, with the skipped part lit up.
- Two more skip steps in Settings: 20 and 60 seconds.
- New seek bar style Color Glow with moving colours. The styles are now Classic, Segments, Liquid and Color Glow.
- New switch in the player's Title and Icons tabs: Circles Behind Title Icons.
- Title bar icons now hide right away when you switch them off.

## v1.30.3
- Player > Customize > Icons: choose a separate icon pack for all icons to the right of the title.
- The HW / SW button can be customized like the other icons: its own pack or your own picture. It now also follows the iOS pack.
- Changing the pack of a single icon shows right away.
- The Play button keeps its own pack or picture when you play or pause.

## v1.30.2
- Player customize popup: the settings now scroll, so everything on the Icons tab can be reached.
- The live preview there is much smaller and shows only the part you are changing.
- The tab names are readable again. Swipe the row to see them all.

## v1.30.1
- New background choice in Themes > Background: Blur. Frosted glass cards and bars on a calm page, without the colour glow.
- Blur is neutral by default. Pick a colour or move Color Tint to add some.

## v1.30.0
- New in Themes: Background. Choose what is behind all tabs and Settings: Original, Plain, Glow or Photo, with a live preview.
- Plain and Glow: use your accent colour, seven ready-made colours or your own, with a strength slider.
- Photo: use any picture from your gallery, with sliders for blur and fade.
- Original keeps the background you have now.

## v1.29.0
- New optional glass style "Clear Lens" for the four tabs and the player. It is off by default: turn it on in Themes > Theme, Brightness & Colors. Turning it off brings your current look back.
- New folder cards for Clear Lens: Cinema, Stack, 3 Cards, Folder Tab and Mini. Classic stays available. Swipe the videos on 3 Cards and Folder Tab to look through a folder.
- The original "3 Cards" folder style has the new look too, also with Clear Lens off.
- New player layout with Clear Lens: separate glass pieces, a full-width title and circled icons. Double tap the title to hide or show the icons.
- New sliders for the space between the player buttons (Customize > Icons).
- Live previews in the Themes tab, Settings and all customize popups, including the player.
- Real switches instead of the wide ON / OFF buttons.
- Smoother scrolling and tab switching.
- The List/Grid and folder style choices in the options sheet work again.
- The player's title and seek bars now share one width and one height slider in Settings.
- Removed the dual-tone header.

## v1.22.7
- **Removed Rainbow & Glass Seek Bars, Fixed Play/Pause Resize Jump & Added Side-by-Side `Title` & `Progress` Tabs (`PlayerActivity`, `PreferencesManager`)**:
  1. **Clean Classic Seek Bar (`PlayerActivity`)**: Removed `RainbowSeekBarDrawable`, `GlassSeekBarDrawable`, and the Seek Style chips.
  2. **Play/Pause Button Never Resizes (`PlayerActivity`)**: Called `applyPlayerIconPadding()` immediately after every `b.btnPlayPause.setImageDrawable(...)` update (`onIsPlayingChanged` and `sameVideo` resume) so the `ScaledGlyphDrawable` wrapper and user glyph scale stay locked on Play ↔ Pause toggle.
  3. **Side-by-Side `Title` & `Progress` Tabs (`PlayerActivity`, `PreferencesManager`)**: Reorganized the Player customize popup into 5 tabs — **`Bars` | `Title` | `Progress` | `Icons` | `Play Core`** — so both Title Bar and Progress Bar settings are directly reachable from any long press.

## v1.22.6
- **1:1 Rainbow & Glassmorphic Seek Bars, 200% Overflow Icon Glyph Scaling, Remembered Customize Tab, Icon Pack Moved to `Icons` Tab, Custom Play Core Color Picker, Larger Tabs & Non-Overlapping 10s Double-Tap OSD (`PlayerActivity`, `PreferencesManager`, `MainActivity`)**:
  1. **1:1 Rainbow & Glassmorphic Seek Bars (`PlayerActivity`)**: Replaced gradient placeholders with custom `RainbowSeekBarDrawable` (distinct hard-cut solid segments matching the Storage Pool bar) and `GlassSeekBarDrawable` (translucent frosted outer capsule, recessed groove, glowing white fill, and radiant white dot thumb).
  2. **200% Icon & Background Scaling (`PlayerActivity`, `PreferencesManager`)**: Raised all button & glyph caps to **`200%`** (`72 dp` for title icons) and added `ScaledGlyphDrawable` with `clipChildren = false` so glyphs cleanly surpass the frosted circle background without clipping.
  3. **Remembered Customize Tab & Larger Tabs (`PlayerActivity`, `MainActivity`, `PreferencesManager`)**: Persisted active Player customize tab (`playerCustomizeTab`), moved the **Icon Pack** row inside the **`Icons`** tab, and enlarged all tab buttons everywhere (`minHeight = 38–40 dp`, `10 dp` vertical padding, `12–12.5 sp`).
  4. **Custom Play Button Core Color (`PlayerActivity`, `PreferencesManager`)**: Added **`Custom`** color chip with preset swatches and hex input popup in **`Play Core`**.
  5. **Non-Overlapping 10s Double-Tap OSD (`PlayerActivity`)**: Shifted `osdCenterCard` upward (`-92 dp`) so double-tap 10s forward/rewind never overlaps the center Play button.

## v1.22.5
- **Top/Bottom Offset Retention Fix, 160% Center Button & Glyph Max, Play Core Circle Controls, Compact 4-Tab Player Customize Popup & 3 Seek Bar Styles (`PlayerActivity`, `PreferencesManager`)**:
  1. **Top & Bottom Offset Retention Fix (`PlayerActivity`)**: Fixed `applyCinemaControlInsets()` overwriting saved `playerTopBarOffsetDp` and `playerBottomBarOffsetDp` back to `0` when cinema bars were disabled.
  2. **160% Center Button & Icon Glyph Max (`PreferencesManager`, `PlayerActivity`)**: Raised both `Center Button` and `Center Glyph` slider caps to **`160%`**.
  3. **Play Core Color Circle Controls (`PreferencesManager`, `PlayerActivity`)**: Added toggle to show/hide the circle behind Play/Pause plus **`Core Inset`** (size), **`Core Opacity`** (blur/alpha), and **`Core Color`** chips (`Accent`, `Frost`, `Glass`, `Cyan`, `Purple`, `Pink`).
  4. **Compact 4-Tab Player Customize Popup (`PlayerActivity`)**: Reorganized `showBarCustomizeDialog()` into 4 compact tabs: **`Bars`**, **`Icons`**, **`Play Core`**, and **`Seek`**.
  5. **3 Seek Bar Styles (`PreferencesManager`, `PlayerActivity`)**: Added **`Classic`**, **`Rainbow`** (multi-color storage-bar style matching the About tab), and **`Glass`** (glassmorphic translucent outer pill with recessed groove and bright white dot thumb).

## v1.22.4
- **Frosted Play/Pause Background for Colorful & Accent Packs, Player UI Persistence Fix & Non-Black Translucent Video Size/Quality Pills (`PlayerActivity`, `VideoAdapter`)**:
  1. **Play/Pause Visibility (`PlayerActivity`)**: Switched `b.btnPlayPause` to the same frosted glass circle background as the other transport buttons when using **Colorful** or **Accent** packs (no solid red inner circle hiding the red Play/Pause icon).
  2. **Player UI Changes Retained (`PlayerActivity`)**: Re-applies `applyPlayerTheme()` on every `onResume()`, always applies saved center/side button scales unconditionally (even at `1.0f`), and triggers `requestLayout()` + `updateHudBlurRegions()`.
  3. **Videos Size & Quality Pills Never Black (`VideoAdapter`)**: Replaced `FrostedGlassBackdropDrawable` on the small size and quality pills (which cached `8×3` black placeholder pixels on bind) with crisp translucent frosted glass `GradientDrawable` pills.

## v1.22.3
- **Dynamic Accent-Tinted Glass Icon Pack Derived From All 15 Transparent Colorful Icons (`PlayerIconPack`)**:
  - Updated the **Accent** pack (`pack == 3`) to dynamically HSV hue-shift all 15 transparent `ic_cl_*.webp` frosted glass icons (including `HW+`, `HW`, `SW`, `PLAY`, `PAUSE`, `FWD10`, `REW10`, `NEXT`, `PREV`) to the user's active accent color while keeping pure white text and frosted glass highlights crisp white.
  - Zero extra APK size — cached in memory via `LruCache` per `(resId, accentColor)` and dynamically updates for any preset or custom accent color.

## v1.22.2
- **All 15 True Transparent Colorful Layered Icons Over Live Frosted Circles + Fixed `HW+`/`HW`/`SW` Refresh Bug (`drawable-nodpi/ic_cl_*.webp`, `PlayerIconPack`, `PlayerActivity`)**:
  - Embedded all **15 uploaded transparent-background PNGs** (`back`, `pip`, `filters`, `audio`, `subtitles`, `aspect`, `hw_plus`, `hw`, `sw`, `prev`, `rew10`, `play`, `pause`, `fwd10`, `next`) as crisp `192×192` alpha WebP (~175 KB total) floating directly on top of the live frosted glass circle backgrounds (no baked dark circles, full live scaling with `Title Glyph`, `Center Glyph`, and `Side Glyph`).
  - Horizontally mirrored `ic_cl_prev` so `|▶` displays cleanly as `|◀`.
  - Fixed `SW` stuck bug by calling `applyDecoderButtonStyle()` after every decoder mode change (init, manual switch, and SW fallback).

## v1.22.1
- **Restored Live Frosted Glass Circle Backgrounds & Clean Transparent Vector Icons Across All 4 Packs (`PlayerIconPack`, `PlayerActivity`)**:
  - Removed the baked dark-circle WebP drawables (`ic_cf_*.webp`) that darkened the buttons, distorted `PAUSE`, and cleared the frosted circle background even when switching back to **Stock**.
  - `applyPlayerIconPadding()` now unconditionally restores the live frosted glass circular background on every title-bar and transport button across `Stock`, `Plumpy`, `Colorful`, and `Accent`, with crisp transparent vector/Canvas icons (including the layered `HW+`/`HW`/`SW` CPU chip, `|◀`/`▶|` Prev/Next, and balanced `10s` seek) floating cleanly on top.

## v1.22.0
- **Exact Custom Colorful Layered Art Icon Pack (`drawable-nodpi/ic_cf_*.webp`, `PlayerIconPack`, `PlayerActivity`)**:
  - Embedded all **11 high-resolution uploaded frosted glass icons** (`HW+`, `HW`, `SW`, `Back`/`Prev`/`Next`, `PiP`, `Filters/Palette`, `Audio`, `Subtitles`, `Aspect`, `Rewind 10s`, `Play`) compressed cleanly to `256×256` WebP (~97 KB total).
  - Rendered with anti-aliased `BitmapShader` circular masking and calibrated per-icon `cropScale` so every icon fills its circular badge edge-to-edge with zero black/white borders or corner watermarks.
  - `NEXT` uses horizontally mirrored `ic_cf_back`; `FWD10` and `PAUSE` use the matching polished layered vector drawables so `"10"` always reads forwards cleanly.

## v1.21.99
- **Dual-Layer `HW+`/`HW`/`SW` CPU Chip Icon, Polished Icon Geometry Across All 4 Packs, Separate Center & Side Glyph Controls, Folder Resume/Play Pill Height & Matched Frosted Size/Quality Pills (`PlayerIconPack`, `PlayerActivity`, `PreferencesManager`, `VideoAdapter`, `MainActivity`)**:
  1. **Custom Dual-Layer `HW+`/`HW`/`SW` CPU Chip Icon (`PlayerIconPack`, `PlayerActivity`)**: Matches the reference screenshot with 3 pins per side, pack-aware gradient body (`Stock`, `Plumpy`, `Colorful`, `Accent`), centered `HW+`/`HW`/`SW` text inside the chip, and a frosted translucent bottom-right corner square for layered packs.
  2. **Polished Geometry & Optical Weight (`PlayerIconPack`)**: Softened triangle corners (`CornerPathEffect`) on `PLAY`/`PREV`/`NEXT`, enlarged `BACK` arrow to match `PiP`/`Aspect`, thickened and re-balanced `10s` seek arc + arrowhead + centered `"10"` text.
  3. **Separate Center & Side Icon Glyph Controls (`PlayerActivity`, `PreferencesManager`)**: Added **`Center Glyph`** (`60..140%`) and **`Side Glyph`** (`60..140%`) sliders alongside **`Title Glyph`** without changing button circle backgrounds.
  4. **Folder Resume / Play Red Pill Height (`VideoAdapter`, `MainActivity`, `PreferencesManager`)**: Added **`Resume Height`** (`20..48 dp`) slider on `Play Button` & `Frosted Footer` tabs and applied size, height, and radius to both **Resume** and **Play** red pills.
  5. **Videos Tab Size & Quality Frosted Pills (`VideoAdapter`)**: Fixed dark/black fallback on the Size Blur Pill with light translucent frosted glass tinting, and matched the video quality pill (`1080p`/`4K`) to the exact same +12% size, padding, and frosted glass blur background.

## v1.21.98
- **Fixed `NEW` & +12% Size Pill Overlap, Separated Footer / Resume / Meta Pill Radii, Added Chip Icon to `HW+` Button & Proportional Title Bar Icon Sizing (`item_video_cinematic.xml`, `PreferencesManager`, `VideoAdapter`, `PlayerActivity`, `MainActivity`)**:
  1. **Zero `NEW` & Size Pill Overlap (`item_video_cinematic.xml`, `VideoAdapter`)**: Wrapped `tvNewBadge` inside a horizontal `leftBadgesGroup` so the +12% frosted size pill always sits cleanly beside `NEW`.
  2. **Independent Corner Radii Across Tabs (`PreferencesManager`, `VideoAdapter`, `MainActivity`)**: Split corner radius preferences into separate **`Footer Radius` / `Bar Radius`**, **`Resume Rad`**, and **`Pill Radius`** controls so adjusting one never mutates the others.
  3. **`HW+` Hardware Chip Icon (`PlayerActivity`)**: Added a pack-tinted `ic_storage_chip` icon inside the `HW+` frosted glass circle button so it reads like a real icon instead of plain text.
  4. **Uniform Proportional Title Bar Icons (`PlayerActivity`)**: Made `applyPlayerIconPadding()` strictly proportional to actual button pixel sizes and normalized `FIT_CENTER` scaling so all title bar icons match in size and both **`Title Icon Size`** and **`Icon Glyph`** work smoothly.

## v1.21.97
- **HW+ Frosted Theme Background & Title Icon Size Sync, Dedicated `Folder Card` Height Tab & +12% Video Size Blur Pill (`PlayerActivity`, `VideoAdapter`, `MainActivity`, `PreferencesManager`)**:
  1. **HW+ / HW / SW Button (`PlayerActivity`)**: Switched to the exact same frosted glass circular background as the other title-bar icons, cleared tint/elevation, synced width/height/text size live with **`Title Icon Size`**, and applied pack-aware text tinting.
  2. **Dedicated `Folder Card` Tab (`MainActivity`, `PreferencesManager`)**: Added **`Folder Card`** as the first tab in **Customize Folder Cards** (`Folder Card` | `Carousel` | `Folder Pill` | `Meta Pills` | `Play Button` | `Frosted Footer`) with **`Folder Card H`**, **`Video Card H`**, and **`Card Border`** front and center.
  3. **Videos Tab Size Blur Pill (+12%) (`VideoAdapter`, `MainActivity`)**: Adjusted the frosted size blur pill scale from +20% to **+12%**.

## v1.21.96
- **Fixed Folder & Video Tab Customization Persistence, Subtitle Rebind Crash, HW+ Icon Pack Styling, Separate Icon Glyph Size, Swap 10s ↔ Prev/Next, Size Blur Pill & About Controls (`VideoAdapter`, `PlayerIconPack`, `PlayerHolder`, `PlayerActivity`, `MainActivity`, `PreferencesManager`)**:
  1. **Homepage/Folder & Videos Tab Controls Fixed (`VideoAdapter`, `PreferencesManager`)**: Removed the `folderPillTarget` / `videoPillTarget` tab gates that caused pill sizes, radii, play buttons, and footers to revert whenever switching tabs in the customize popup. Fixed `folderPillTarget` clamping (`0..4`).
  2. **Folder Tab Video Card Height & Bottom Radius (`VideoAdapter`, `MainActivity`, `PreferencesManager`)**: Added **`Video Card H`** (`28..96 dp`) slider and wired `folderBottomThumbRadiusDp` to the Folder tab's bottom video thumbnails.
  3. **Videos Tab Size Blur Pill Toggle (`VideoAdapter`, `MainActivity`)**: Added **`Size Blur Pill (+20%)`** toggle inside **Customize Video Cards** to display the video size in a frosted blurred pill (+20% larger).
  4. **HW+ / HW / SW Button Icon Pack Styling (`PlayerIconPack`, `PlayerActivity`)**: Decoder button now adopts `Stock`, `Plumpy`, `Colorful`, and `Accent` layered pill styling matching the active icon pack.
  5. **Separate Icon Glyph Size (`PlayerActivity`, `PreferencesManager`)**: Added **`Icon Glyph`** slider (`60..140%`) to scale the icon inside the button circle without enlarging its background.
  6. **Swap 10s ↔ Prev/Next Toggle (`PlayerActivity`, `PreferencesManager`)**: Added toggle in the player bar customize popup to swap `PREV`/`NEXT` with `REW10`/`FWD10`.
  7. **About Tab Button Width, Font Size & Pitch-Black Storage Pool (`MainActivity`, `PreferencesManager`)**: Added **`Button Width`** (`0..260 dp`) and **`Button Font`** (`10..20 sp`) sliders; switched **Video Storage Pool** card to pitch-black `#08090B` with live card radius.
  8. **Subtitle Rebind Crash Fix (`PlayerHolder`)**: Uses `SeekParameters.EXACT` when rebuilding ExoPlayer with sideloaded subtitle configurations to prevent `IllegalStateException: Children enabled at different positions`.

## v1.21.95
- **4 Player UI Icon Packs, Category-Only Customize Tabs, About Tab Long-Press Customize & Pitch-Black About Cards (`PlayerIconPack`, `PreferencesManager`, `PlayerActivity`, `MainActivity`)**:
  1. **4 Player UI Icon Packs (`PlayerIconPack`, `PlayerActivity`, `MainActivity`)**: Added resolution-independent vector/Canvas icon packs matching the reference mockups — **`Stock`**, **`Plumpy`** (soft rounded glossy white 3D), **`Colorful`** (multi-color dual-layer glassmorphic), and **`Accent`** (dual-layer glassmorphic dynamically tinted to your active accent color). Selectable from both **Themes** and the **Player UI** long-press customize popup.
  2. **Category-Only Customize Tabs (`MainActivity`)**: Removed `"All Pills"` tab so each customize tab controls only its own category — Folders: `Carousel` | `Folder Pill` | `Meta Pills` | `Play Button` | `Frosted Footer`; Videos: `Video Cards` | `Play / Resume` | `Frosted Bar` | `Meta Pills`.
  3. **About Tab Long-Press Customize (`MainActivity`, `PreferencesManager`)**: Long-pressing the profile avatar on the **About** tab opens a compact popup to adjust **`Avatar Size`** (`68..120 dp`), **`Button Height`** (`32..56 dp`), and **`Card Radius`** (`8..32 dp`).
  4. **Pitch-Black About Cards (`MainActivity`)**: Switched dark-theme About card fills to pitch black (`#08090B`) with delicate hairline borders.

## v1.21.94
- **Duration Pill on Already-Played Videos (`VideoAdapter`)**: Kept `midBadgesRow` + `tvDuration` visible (with +20% size and padding) on already-played / resume videos in the **Videos** tab (`CinematicVH`), keeping `NEW` hidden.

## v1.21.93
- **Duration Pill +20%, Hide Unused Preview Strip & Live Blur on Player Customize Popup (`VideoAdapter`, `MainActivity`, `PlayerActivity`)**:
  1. **Videos Tab Duration Pill +20% (`VideoAdapter`)**: Increased `tvDuration` text size by 20% (`8.5f` → `10.2f`, `10.5f` → `12.6f`) and scaled pill padding proportionally.
  2. **Removed Unused Mini Preview Strip (`MainActivity`)**: Hidden `previewCard` inside the Folder/Video customize dialogs.
  3. **Live Window Blur on Player Customize Popup (`PlayerActivity`)**: Enabled Android 12+ `FLAG_BLUR_BEHIND` with `blurBehindRadius` driven by `prefs.popupMenuBlur`.

## v1.21.92
- **Segmented Pill Tab Bar in Customize Popups (`MainActivity`)**: Replaced the `Target Pill` `Spinner` dropdown with the sleek horizontal scrollable **segmented pill tab bar** matching the concept image (rounded hairline container, solid accent active pill with bold white text). Tapping any tab filters sliders live for that element.

## v1.21.91
- **Strict Tab-Level Persistence, Target-Filtered Video Sliders & 3-Dot Overlap Fix (`PreferencesManager`, `VideoAdapter`, `MainActivity`)**:
  1. **Tab-Isolated Resume Pill Prefs (`PreferencesManager`, `VideoAdapter`, `MainActivity`)**: Split `resumePillSizePct` into `folderResumePillSizePct` and `videoResumePillSizePct` so Folder and Video tab customizations never overwrite each other when switching tabs.
  2. **Filtered Video Tab Sliders (`MainActivity`)**: Added `visibleForTargets` to every Video customize slider so changing the target shows only relevant controls.
  3. **Fixed 3-Dot Overlap on Video Cards (`VideoAdapter`)**: Capped `CinematicVH.tvActionPill` `maxWidth`, `height`, and horizontal padding with `ellipsize = END` so scaling up the Resume pill never overlaps the 3-dot menu icon.

## v1.21.90
- **Resume Pill Size Control on Both Tabs (`PreferencesManager`, `VideoAdapter`, `MainActivity`)**: Added a **`Resume Pill`** slider (`70%..130%`) to both the **Folders** and **Videos** tab customize popups, wired live to the **`▶ Resume • XX:XX`** pill on `5 Cards Pills` folders and `CinematicVH` video cards.

## v1.21.89
- **Dropdown-Filtered Customize Sliders & Carousel Height (`MainActivity`)**: Added `visibleForTargets` filtering in `showCompactGridCustomizeDialog` so selecting an item in the **Target Pill** dropdown shows only the controls that apply to that element, and renamed `Card Height` to **`Carousel Height`** (`50..200 dp`).

## v1.21.88
- **Restore Original Pill Styling & Remove `Pill Bg` Chips (`MainActivity`, `VideoAdapter`)**: Removed the `Pill Bg` chip selector from both customize dialogs and restored the original clean accent/frosted glass backgrounds on `folderPill`, header meta pills, 5-card `playBtn`, and `CinematicVH.actionHalo`. Kept carousel card count (`3..5`) and carousel border controls intact.

## v1.21.87
- **Fix All 4 Customize Popup Root Causes: Pill Bg Chips, Target Pill Index Alignment, Live Carousel Controls & Synced Preview (`VideoAdapter`, `MainActivity`)**:
  1. **Added `Pill Bg` Selector Chips (`MainActivity`, `VideoAdapter`)**: Added compact **`Glass` / `Accent` / `Dark` / `Clear`** chips inside both Folder and Video customize dialogs and wired `folderPillBgStyle` across `folderPill`, header meta pills, and `playBtn`.
  2. **Fixed Folder `Target Pill` Index Mapping (`VideoAdapter`)**: Aligned every check to the dropdown (`0 = All Pills`, `1 = Folder Pill`, `2 = Meta Pills (Size/Quality)`, `3 = Play Button`, `4 = Frosted Footer`) and scaled `playBtn` inner icon padding proportionally.
  3. **Wired Carousel Sliders (`VideoAdapter`)**: Connected `folderCarouselBorderAlpha` to the 5-card carousel rims and `folderCarouselCardCount` (`3..5`) to hide outer flanks when set to `3` or `4`.
  4. **Synced Live Mini Preview (`MainActivity`)**: Updated `updatePreview()` to reflect `Pill Bg`, `Target Pill`, border, blur, frost height, chip/pill size, and radius live.

## v1.21.86
- **Fix `Saurav Ultra` Pill Text Color (`MainActivity`)**: Removed the late `b.tvProfileName.setTextColor(palette.textPrimary)` override so the logo-style accent pill always displays crisp **white** bold text in both Light and Dark themes.

## v1.21.85
- **Logo-Style Profile Pill, Decoupled Footer Radius & Saturation-Style Player Customize Popup (`MainActivity`, `VideoAdapter`, `PlayerActivity`)**:
  1. **`Saurav Ultra` Pill (`MainActivity`)**: Styled identically to the **ULTRA Player** logo pill using `ThemeEngine.applyPillSurface(palette.primary, white@45, 999f, palette.primary)` with crisp bold white text.
  2. **Decoupled Chip vs Footer Radius (`VideoAdapter`)**: Adjusting chip/pill radius no longer modifies the frosted footer corner radius unless **`Frosted Footer` / `Frosted Bar`** (or `All Pills`) is explicitly selected in the **Target Pill** dropdown.
  3. **Saturation-Style Player Customize Popup (`PlayerActivity`)**: Matched `showBarCustomizeDialog` to `filterStudioSheet` with adaptive light/dark frosted gradient, `24dp` corner radius, and theme-aware `palette.textPrimary` labels, tracks, reset buttons, and default ticks.

## v1.21.84
- **Modernized +10s OSD Pill, Dark Frosted Player Customize Popup & Light-Theme Saurav Ultra Pill (`PlayerActivity`, `MainActivity`)**:
  1. **Modernized `+10s / -10s` OSD Pill (`PlayerActivity`)**: Replaced the tall square card with a sleek rounded frosted glass pill (`cornerRadius = 999dp`, compact horizontal padding, hairline white rim, elevation).
  2. **Player Bar Customize Popup Contrast (`PlayerActivity`)**: Switched the customize dialog card to a translucent dark frosted glass surface with crisp white labels, visible inactive tracks, and visible white default tick markers regardless of light/dark app theme.
  3. **Light-Theme `Saurav Ultra` Pill (`MainActivity`)**: Gave the profile name pill above **`Check OTA`** a distinct frosted slate gradient (`#E8EEF5` → `#D5DFEC`), `#94A3B8` border, and `#0F172A` bold text in light theme so it pops clearly.

## v1.21.83
- **Carousel & Pill Customization Fixes, 50dp Min Card Height & Pill Background Styles (`PreferencesManager`, `VideoAdapter`, `MainActivity`)**:
  1. **Resume / Play Pill Fix (`VideoAdapter`)**: Removed `scaleX`/`scaleY` clipping on `CinematicVH.actionHalo`, replaced with clean proportional padding scaling and wired `videoPillBgStyle` (`Glass`, `Accent`, `Dark`, `Clear`).
  2. **50dp Min Card Height (`PreferencesManager`, `VideoAdapter`, `MainActivity`)**: Lowered `folderCardHeightDp` minimum from `85 dp` to **`50 dp`**.
  3. **Carousel & Bottom Card Controls (`PreferencesManager`, `VideoAdapter`, `MainActivity`)**: Added `Carousel Cards` (`3..5`), `Carousel Border` (`0..220`), and `Bottom Rad` (`0..24 dp`) sliders to the Folder customize popup and wired them into `FolderAdapter.submit()` `styleKey`.
  4. **Separated Folder Pill vs Meta Pills Targets (`MainActivity`)**: Updated the Folder **Target Pill** dropdown to separate `Folder Pill`, `Meta Pills (Size/Quality)`, `Play Button`, and `Frosted Footer`.
  5. **Pill Background Style Preferences (`PreferencesManager`, `VideoAdapter`)**: Added `folderPillBgStyle` and `videoPillBgStyle` (`Glass`, `Accent`, `Dark`, `Clear`).

## v1.21.82
- **5-Card Header Pills Wiring, Higher Player Bar Blur Max (200%) & Frosted Glass Profile Name Pill (`VideoAdapter`, `PreferencesManager`, `PlayerActivity`, `MainActivity`)**:
  1. **5-Card Header Pills Wired (`VideoAdapter`)**: Connected `folderChipSizePct`, `folderPillSizePct`, `folderPillRadiusDp`, `folderCardBorderAlpha`, and `folderPillTarget` directly to all 5-card carousel header pills (`[📁 Folder]`, count, size, `4K • HD`, `NEW`, and `⋮`).
  2. **Higher Player Bar Blur Max (`PreferencesManager`, `PlayerActivity`)**: Increased **Bar Blur** slider and `playerBarBlurPct` range from `0..100%` to **`0..200%`** (`0..3.3x` blur strength).
  3. **Frosted Glass Profile Name Pill (`MainActivity`)**: Styled the **`Saurav Ultra`** pill above **`Check OTA`** with a translucent frosted glass `TOP_BOTTOM` gradient, hairline white rim, and subtle elevation matching the folder card frosted pills.

## v1.21.81
- **Complete Chip/Pill Wiring & Live Mini Preview (`VideoAdapter`, `MainActivity`)**:
  1. **Folder Card Chip & Pill Wiring (`VideoAdapter`)**: Wired `folderChipSizePct`, `folderPillSizePct`, `folderPillRadiusDp`, `folderCardBorderAlpha`, and `folderPillTarget` directly into the folder card header chips (`Videos`, `Size`) and 5-card play button (`playBtn`).
  2. **Live Mini Preview in Customize Popups (`MainActivity`)**: Added a live preview strip at the top of both **Folder** and **Video** customize dialogs showing border, frosted blur/height, chip size, pill size, and corner radius updating in real time alongside the card list as you drag any slider.

## v1.21.80
- **Tab-Level Isolation, Default Indicators + Per-Tweak Reset, Folder Chip Size, Reference Profile Card, Frosted Dropdown & Top-Header Player Customize Popup (`PreferencesManager`, `VideoAdapter`, `MainActivity`, `PlayerActivity`)**:
  1. **Tab-Level Isolation (`MainActivity`)**: Folder card tweaks now strictly update `folderAdapter` (removed `Video Height` from Folder dialog) and Video card tweaks strictly update `videoAdapter`.
  2. **Default Tick Indicator & Per-Tweak Reset (`MainActivity`, `PlayerActivity`)**: Overlaid a crisp vertical default tick marker on every SeekBar track and added a compact **`↺`** reset button next to every slider value label.
  3. **Folder Card Chip Size Tweak (`PreferencesManager`, `VideoAdapter`, `MainActivity`)**: Added `Chip Size` (`70..130%`) slider and wired it into `FolderAdapter.submit()` `styleKey`.
  4. **Reference About Profile Card (`MainActivity`)**: Rebuilt `profileCard` to match the shared reference image — large left circular avatar inside a thick frosted halo ring, and two stacked wide full-pill buttons on the right (**`Saurav Ultra`** pill + solid accent **`Check OTA`** pill).
  5. **Rounded Frosted Dropdown (`MainActivity`)**: Applied rounded translucent gradient + hairline border (`setPopupBackgroundDrawable`) to the **Target Pill** `Spinner` dropdown.
  6. **Compact Player Customize Popup with Top Icons (`PlayerActivity`)**: Moved **`↺` Reset** and **`✓` Done** into circular icon buttons in the top header row alongside the title to save vertical space in landscape.

## v1.21.79
- **Fix Live Customization Controls, Target Pill Dropdown & Logo-Style Check OTA Button (`PreferencesManager`, `VideoAdapter`, `MainActivity`, `PlayerActivity`)**:
  1. **Live Controls Fixed (`VideoAdapter`, `MainActivity`, `PlayerActivity`)**: Added all folder and video customization prefs (`Border`, `Pill Size`, `Pill Radius`, `Pill Target`, `Frost Blur`, `Frost Height`, `Card Height`, `Video Height`) to `FolderAdapter.submit()` and `VideoAdapter.submit()` `styleKey`s so changes rebind immediately; replaced full pool-clearing `renderCurrentView()` during slider drags with direct `notifyDataSetChanged()` for instant smooth preview without scroll reset; and bumped SeekBar height from `22dp` → `30dp` across customization dialogs.
  2. **Target Pill Dropdown (`PreferencesManager`, `MainActivity`, `VideoAdapter`)**: Added a sleek **Target Pill** dropdown (`Spinner`) in both **Folder** and **Video** customize popups (`All Pills`, `Play Button` / `Play / Resume Pill`, `Frosted Footer` / `Frosted Bar`, `Header Pills` / `Meta Pills`).
  3. **Logo-Style Check OTA Button (`MainActivity`)**: Styled **`Check OTA`** with `ThemeEngine.applyPillSurface(palette.primary, white@45, 32f, palette.primary)` and bold white text to match the **ULTRA Player** logo pill.

## v1.21.78
- **Unified 2-Column Customizations, Edge Blend, Long-Press Profile Popups, Expanded What's New & Instant Scrub Preview (`PreferencesManager`, `PlayerActivity`, `VideoAdapter`, `MainActivity`)**:
  1. **Player UI Long-Press Popup (`PlayerActivity`, `PreferencesManager`)**: Added **Bar Blur** (`0..100%`), **Corner Radius** (`0..48 dp`), **Title Icon Size** (`28..52 dp`), **Bar Border** (`0..200`), **Edge Blend** (`0..100%` horizontal edge fade & margin blend), lowered minimum **Height** from `56 dp` → **`40 dp`**, unified **Width** and **Height** so both bars follow the same sliders, and removed the duplicate bar sliders from Themes.
  2. **Expandable Options Popup (`PlayerActivity`)**: Increased visible Options limit from `9` to **`12`** (`11` + `More ▾` / `Less ▴`).
  3. **Folder Tab Profile Long-Press Popup (`MainActivity`, `VideoAdapter`)**: Long-pressing the profile avatar on the **Folders** tab opens a compact **2-column** popup for `Card Border`, `Pill Size`, `Pill Radius`, `Frost Blur`, `Frost Height`, `Card Height`, and `Video Height`.
  4. **Videos Tab Profile Long-Press Popup (`MainActivity`, `VideoAdapter`)**: Long-pressing the profile avatar on the **Videos** tab opens a compact **2-column** popup for `Video Border`, `Pill Size`, `Pill Radius`, `Bar Blur`, `Bar Height`, and `Video Height`.
  5. **About / Profile Card Polish (`MainActivity`)**: **What's New** is now expanded by default, the profile card shows only the **`Check OTA`** button, and tapping the profile avatar/name opens a popup for **`Edit Name`** and **`Gallery Photo`**.
  6. **Instant Progress Bar Scrub Preview (`PlayerActivity`)**: Fixed the dropped-frame condition while actively dragging, lowered throttle (`1500ms` → `350ms`), and added direct file-path + `OPTION_CLOSEST` fallbacks so preview frames appear instantaneously.
  7. **Compact 2-Column Grids**: All player, folder, and video customization dialogs render in sleek 2-column grids to fit more controls on a single screen.

## v1.21.77
- **Compact Bar Customize Popup & Split Player Button Size Sliders (`PreferencesManager`, `PlayerActivity`)**: Refactored the long-press **Customize Title Bar / Progress Bar** dialog into a sleek 2-column compact layout with tighter vertical spacing (`22dp` pill SeekBars, `11sp` labels), split **Player Button Size** into **Center Button** (`playerButtonSizeScalePct`) and **Other Buttons** (`playerSideBtnSizeScalePct`) sliders for `Play` vs `Prev/10s/Next`, and synced slider thumbs on **Reset Defaults**.

## v1.21.76
- **Symmetric Profile Card Layout (`MainActivity`)**: Rearranged the About tab top `profileCard` into a sleek 3-column layout with the circular profile avatar & name in the center, `✎ Edit Name` and `Themes` stacked on the **left**, and `Gallery Photo` and `Check OTA` stacked on the **right**. Removed default MaterialButton vertical insets (`insetTop = 0`, `insetBottom = 0`) and set a uniform `32dp` pill height so all 4 buttons align identically.

## v1.21.75
- **8-Item UI & Gesture Polish: Pill Sliders, Progress Bar Thickness, Player Button Size, Triple-Tap Collapse (Videos & Floating Nav), Inline Storage Pool Expansion & Merged Profile Card (`PreferencesManager`, `PlayerActivity`, `VideoAdapter`, `MainActivity`)**:
  1. **Saturation-Style Pill Sliders (`PlayerActivity`)**: Upgraded long-press player bar popup sliders to thick pill saturation-style seekbars (`seekbar_thumb_pill` + `8dp` rounded track, `splitTrack = false`).
  2. **Progress Bar Thickness Control (`PlayerActivity`)**: Added a `Progress Bar Thickness` slider (`2..14 dp`) inside the long-press bottom progress bar popup with live preview and reset.
  3. **Player Button Size Control (`PlayerActivity`, `PreferencesManager`)**: Added a `Player Button Size` slider (`70%..130%`, persisted via `playerButtonSizeScalePct`) scaling `Play`, `10s`, `Prev`, and `Next` transport buttons on init and live.
  4. **Triple-Tap Collapse on Videos Tab (`VideoAdapter`)**: Triple-tapping the 3-dot button on video cards in `CinematicVH` collapses/expands the card (`< 450ms`), while preserving single-tap menu opening (`340ms` delay).
  5. **Triple-Tap Collapse on Floating Navigation Bar (`MainActivity`)**: Triple-tapping any tab on the floating bottom nav (`navFolders`, `navVideos`, `navStreams`, `navAbout`) collapses the bar into a `58dp` circular frosted halo FAB showing that tab's icon.
  6. **Inline Storage Pool Expansion (`MainActivity`)**: Clicking `+N More ▾` / `Less ▴` on the **Video Storage Pool** card now expands folders inline inside the card instead of opening a popup dialog.
  7. **Merged About & Profile Card (`MainActivity`)**: Hidden `aboutAppCard`, merged `Theme & Settings` and `Check OTA` into `profileCard` as a second row, and reduced all 4 buttons by ~30% (`btnPadV = 6dp`, `btnPadH = 8dp`, `textSize = 9.5f`).
  8. **Larger Video Storage Pool Elements (+15%) (`MainActivity`)**: Scaled up header, icon, headline, pill bar, summary, and mini pill sizes inside the **Video Storage Pool** card by 15%.

## v1.21.74
- **10-Item Polish Bundle: Bulletproof Thumbnails, Expandable Player Options, Long-Press Bar Customization, Triple-Tap Collapse, Modern Popups/Themes & Redesigned About Tab (`MediaScanner`, `PreferencesManager`, `PlayerActivity`, `VideoAdapter`, `MainActivity`)**:
  1. **Thumbnails (`MediaScanner`)**: Switched cache to `thumbs_v3`, added direct file-path fallback when content URI decoding fails, and tried multiple timestamps including `OPTION_CLOSEST` so all videos render thumbnails.
  2. **Expandable Player Options (`PlayerActivity`)**: Capped the Options sheet at `9` toggles (`8` + `More ▾` / `Less ▴`).
  3. **Long-Press Player Bar Customization (`PlayerActivity`, `PreferencesManager`)**: Long-pressing `playerTopBar` or `playerBottomBar` opens a live slider dialog to adjust width (`%`), height (`dp`), and vertical offset (`dp`) with Reset.
  4. **Triple-Tap Collapse (`VideoAdapter`)**: Triple-tapping the 3-dot button on `5 Cards` / `5 Cards Pills` folders collapses/expands the card (single tap still opens the menu).
  5. **Modern Header 3-Dot Popup (`MainActivity`)**: Upgraded `showViewOptionsSheet` pills to the logo-style 3-stop accent gradient and frosted unselected pills with `1px` hairline rims.
  6. **Removed Dual-Tone Header Toggle (`MainActivity`)**: Removed the redundant toggle from Themes.
  7. **Modern Themes Tab Buttons (`MainActivity`)**: Updated `addChipRow` chips to match the latest logo pill style.
  8. **Videos Tab Frost Bar (-5%) (`VideoAdapter`)**: Tightened `glassFooter` vertical padding slightly further.
  9. **Scroll Behind Top Bar Fix (`MainActivity`)**: Fixed `updateTopScrollLayout` to honor `prefs.cinematicScrollTopBar` in 3/5-card modes.
  10. **Redesigned About Tab (`MainActivity`)**: Rebuilt `Video Storage Pool` with the bold `GB | Total GB` headline, thick multi-segment rounded pill bar, summary line, rounded folder legend pills with `+N More ▾` dialog, sleek dark pill buttons, and collapsible **What's New (Last 3 Versions)** card.

## v1.21.73
- **Fine-Tune Video Card Height (+10%) & Blur Footer (-5%) (`VideoAdapter`)**: Increased `CinematicVH` video card height by `10%` in 5-card mode (`0.70f` → `0.77f`, min `140dp`) and tightened `glassFooter` vertical padding (`8dp`/`7dp` normal, `5.5dp`/`5dp` compact) so the frosted blur bar is ~5% sleeker.

## v1.21.72
- **30% Shorter Video Cards in 5-Card Mode, Expand All / Collapse All Toggle & Thumbnail on Collapsed Video Rows (`PreferencesManager`, `MainActivity`, `VideoAdapter`)**: Reduced `CinematicVH` video card height by `30%` when `folderCarouselStyle >= 1`; added a context-aware frosted **`Collapse All` / `Expand All`** pill chip at the end of the filter row (both cinematic and classic modes) plus **Collapse All / Expand All Folders** in `showFolderMenu`; and kept the real video thumbnail visible (`70dp` sleek row with frosted glass strip + `forceRefresh()`) when a video card is collapsed instead of rendering blank.

## v1.21.71
- **Collapse Card to Row (Folders & Videos) & Matched Videos Tab Frost Layer (`PreferencesManager`, `MainActivity`, `VideoAdapter`)**: Added persisted **Collapse Card to Row / Expand Card** toggles in both the folder 3-dot menu (`showFolderMenu`) and the video 3-dot menu (`showVideoMenu`, single and multi-select); collapsing a `5 Cards` / `5 Cards Pills` folder card shows only the sleek header row, while collapsing a video card hides the big thumbnail/scrim/badges and leaves a compact row with title, metadata, play/resume button, and `⋮`; and matched `CinematicVH.glassFooter` frost elevation (`6dp`), `15dp` corner radius, and post-layout `forceRefresh()` to the Folder tab frosted footer.

## v1.21.70
- **Sleeker 5-Card Banner Height (-7%), Context-Aware Themes Tab & Live Carousel Previews (`VideoAdapter`, `MainActivity`)**: Reduced the 5-card carousel banner height by ~7% (`136dp` → `126dp`) for a wider cinematic aspect ratio; reorganized **Homepage Folder & Icon Style** in Themes so only applicable toggles appear (carousel options only for 1 column, `4 Rows / 3 Rows` only for `3 Cards`, `Folder & Icon Shape` only for classic/grid layouts); and added a live miniature preview window dynamically reflecting **3 Cards**, **5 Cards**, **5 Cards Pills** (with `▶ Resume` pill + progress bar + mini thumbnails), or classic/grid cards.

## v1.21.69
- **Fix 5-Card Symmetry Bug (`Gravity.START` Bitmask) & Delicate Hairline Borders (`VideoAdapter`)**: Fixed the `Gravity.HORIZONTAL_GRAVITY_MASK` bug in `make5Card` (switched to `Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK`) so both `5 Cards` and `5 Cards Pills` now apply `marginStart` correctly to `ivOuterL` and `ivInnerL`, displaying all **5 symmetrical cards** (2 left + center hero + 2 right); and refined the carousel card rims to delicate uniform hairline borders matching the reference image (hero `alpha 136`, inner `96`, outer `64`).

## v1.21.68
- **Fix 5-Card Carousel Horizontal Swipe Scrolling (`VideoAdapter`)**: Intercepted horizontal drag gestures via a custom `FrameLayout.onInterceptTouchEvent` / `onTouchEvent` so swiping left/right works smoothly even when the gesture starts on top of the clickable hero card or play button (with 5-layer parallax translation while keeping taps and vertical `RecyclerView` scrolling intact).

## v1.21.67
- **Guaranteed 5 Visible Carousel Tiers, New `5 Cards Pills` Toggle & Matched Frosted Blur (`PreferencesManager`, `MainActivity`, `VideoAdapter`)**: Added explicit `translationZ` and symmetrical `2dp`/`30dp`/`62dp` tier offsets so all 5 carousel cards (`-2`, `-1`, hero `0`, `+1`, `+2`) are unmistakably visible on every screen width; added the new **`5 Cards Pills`** toggle option (`folderCarouselStyle = 2`) in Themes featuring the frosted glass footer with hero title/meta, haloed accent `▶ Resume • XX:XX` pill, inset `3.5dp` progress bar, and 3 compact bottom thumbnail cards with centered play triangles + `+N more videos`; and matched the folder card footer's frosted glass blur formula directly to the Videos tab `CinematicVH` glass footer.

## v1.21.66
- **5-Card Folder Carousel Polish & 4% Cinema Bar Padding (`VideoAdapter`, `PlayerActivity`)**: Fixed symmetrical 5-card carousel spacing (`marginStart/End = 66dp` hero, `34dp` inner flanks, `4dp` outer flanks) so all 5 cards are unmistakably visible on every screen width; enlarged header pills by ~5%; refined crisp `1.1dp`/`1px` hairline glass borders across the 5 cards and added smooth horizontal swipe scrolling; lightened the overlapping frosted glass footer for both Light and Dark themes; widened the footer bar to `4dp` card edge padding with a shorter sleek height (`38dp` mini thumbnails); and reduced Cinema Bars top/bottom player control padding from `10%` to `4%`.

## v1.21.65
- **10% Top/Bottom Padding on Player Controls When Cinema Bars Active (`PlayerActivity`)**: Added `applyCinemaControlInsets` so toggling **Cinema Bars** ON smoothly animates `playerTopBar` down by `10%` of viewport height and `playerBottomBar` up by `10%` in lockstep with the `2.35:1` letterbox bars (refreshing GL HUD blur regions continuously), restoring `0dp` margins cleanly when toggled OFF.

## v1.21.64
- **Fix Black Blur Window on Videos Tab (`FrostedGlassBackdropDrawable`, `VideoAdapter`)**: Added `forceRefresh()` to bypass the `24ms` capture throttle whenever a video thumbnail finishes loading so `glassFooter` immediately blurs the real thumbnail instead of keeping an initial black frame cached, and lightened the frosted footer tint/fallback for an airy translucent glass look.

## v1.21.63
- **1:1 Showcase 5-Card Folder Card Design (`VideoAdapter`)**: Upgraded the `5 Cards` toggle mode in `FolderVH` to match the reference showcase card exactly — dark diagonal accent-to-charcoal container (`24dp` corners, `1px` rim, soft shadow), rounded-rectangle solid accent folder pill with uppercase name, outlined glass metadata pills (`Videos`, `Size`, highest quality `4K • HD` / `1080p`), `NEW` badge, circular frosted `⋮` menu button, upright 5-card stepped pyramid carousel with centered frosted play button, and an overlapping frosted glass bottom footer featuring the single-line hero title + inline metadata and 4 mini rounded 16:9 thumbnail preview cards with `+N more` count. `3 Cards` mode remains unchanged.

## v1.21.62
- **Multi-Select Highlight in Videos, Frosted Multi-Select Popup & 5-Card Stepped Folder Carousel Toggle (`PreferencesManager`, `VideoAdapter`, `MainActivity`)**: Added clear multi-select highlighting on `CinematicVH` cards (`3dp` accent border, subtle accent tint overlay, `✓ SELECTED` badge, dimmed unselected cards); updated the bottom multi-select bar to a compact frosted pill with `All`, `Clear`, and an accent **`Options ⋮`** button that opens the same frosted liquid-glass popup menu cleanly above the bar; and added a **3 Cards / 5 Cards** carousel toggle in Themes (`folderCarousel5Card`) implementing the symmetrical 5-card stepped pyramid carousel (`-2`, `-1`, hero `0`, `+1`, `+2`) while keeping the 3-card layout unchanged when toggled off.

## v1.21.61
- **Fix Crash When Selecting 2/3 Folder Columns in Themes (`VideoAdapter`, `MainActivity`)**: Fixed `IllegalStateException` (`The specified child already has a parent`) when switching Homepage Folder Columns to 2 or 3 with acrylic folder cards enabled by restricting the single-column horizontal `acrylic_header_row` mutation to `homeGridColumns == 1`, detaching `tvNewBadge` from its actual parent safely before reparenting, and removing the premature `notifyDataSetChanged()` call before `refreshAll()` swaps the `GridLayoutManager`.

## v1.21.60
- **Multi-Video Selection Popup Actions & 2-Column Grid Alignment Fixes (`MainActivity`, `VideoAdapter`)**: Updated `showVideoMenu` so tapping the 3-dot menu while multiple videos are selected displays batch actions for all selected items — including **Mark as New**, **Add to Favorites**, **Share** (`ACTION_SEND_MULTIPLE`), **Copy to Folder**, **Move to Folder**, **Select All**, **Clear Selection**, and **Delete** — and added a quick **New** action to the bottom multi-select bar; fixed all 2/3-column `CinematicVH` card alignments with symmetric `5dp` margins, balanced card height (`0.88x` width), tighter `5dp` glass footer insets/padding, smaller badges/icons (`28dp` play button, `26dp` overflow menu, compact `▶ RESUME` and `▶ XX:XX` pills), and scaled typography so titles and controls never crowd or overlap.

## v1.21.59
- **Fix Black Unplayed Thumbnails, Lighter Video Scrim, Synced PiP Floating Window UI & Logo-Style About Buttons (`MediaScanner`, `VideoAdapter`, `PlayerActivity`, `MainActivity`)**: Switched thumbnail disk cache to `thumbs_v2`, rejected near-black frames from both disk cache and OS-cached `loadThumbnail` so unplayed videos fall through cleanly to `MediaMetadataRetriever` (retrying at `35%` and `55%` if needed), and stopped caching black frames; lightened the video card gradient scrim (`#1A`/`#33`); synced PiP aspect ratio with `pixelWidthHeightRatio` / `cinemaBarsEnabled`, enabled seamless resize on API 31+, and hid OSDs and ghost GL HUD blur regions inside PiP while restoring them on exit; and restyled the 4 About tab buttons to match the `ULTRA Player` logo pill (3-stop accent gradient, `3dp` frosted glass outer halo, `1px` minimal hairline rim, zero thick Material stroke, bold white text).

## v1.21.58
- **Silky-Smooth Player UI Frosted Glass Blur (`VideoGlSurfaceView`)**: Upgraded `sampleFrostedBlur` from a sparse 24-tap spiral to a dense 64-tap deterministic golden-angle Gaussian disk (preserving the exact blur radius and frosted tint, with softer center weighting) and masked `uSharpness` out inside `hudMask` regions so Player UI top/bottom glass bars never show dotty or pixelated undersampling on sharp 4K frames. All other app blurs remain untouched.

## v1.21.57
- **2.35:1 Letterbox / Cinema Bars & Title Bar PiP Floating Window Toggle (`activity_player.xml`, `PreferencesManager`, `PlayerActivity`)**: Wrapped the video surfaces (`aspectFrame` and `glSurfaceView`) in a solid `#000000` `videoContainer` with default `FIT` scaling and animated top/bottom `2.35:1` letterbox overlays (`cinemaBarTop` / `cinemaBarBottom`) positioned below subtitles and controls; added a persisted **"Cinema Bars"** toggle in Player Controls & Screen Options with smooth `260ms` height transitions and automatic resize/PiP handling; and added a frosted glass **Floating Window (PiP)** toggle button (`btnPipWindow`, `ic_pip`) immediately next to the `HW+` decoder button in the player title bar (plus a matching `"Floating Window"` option in the Player Controls sheet).

## v1.21.56
- **True Circular Profile Avatar, Faster Thumbnail Loading & Frosted Scrub Preview on Screen Swipe (`MainActivity`, `MediaScanner`, `PlayerActivity`)**: Rendered custom profile avatars into a center-cropped circular `RoundedBitmapDrawable` inside the `3dp` frosted glass outer halo ring so the image is a true circle instead of an octagon; added a persistent JPEG disk cache (`cacheDir/thumbs`), expanded memory cache (`maxMemory/10`, 4 worker threads), and prioritized Android OS-cached thumbnails (`640x360`) for unplayed videos to drastically speed up thumbnail loading; and restyled the Player UI scrub preview card with translucent frosted glass matching the player bars while attaching it to the root layout so horizontal middle-of-screen swipes display the same centered scrub preview window even when controls are hidden.

## v1.21.55
- **Refined Logo Icon, Minimal Logo/Dock Borders & Circular Frosted Profile Avatar (`ic_logo_frosted_play`, `MainActivity`)**: Matched `ic_logo_frosted_play.xml` to the clean frosted circle play button on folder video banners; minimized `ULTRA Player` logo halo border (`1px` hairline, `5dp` inset, matching the floating play button); fixed `ivProfileAvatar` to stay cleanly circular with a subtle frosted glass background and `1px` rim; and minimized the floating bottom navigation bar and selected tab pill borders to `1px` hairlines.

## v1.21.54
- **Glassmorphic Logo Icon Options, +3dp Logo Halo, Matching Profile Avatar & Crisp Pill/About Borders (`ic_logo_frosted_play`, `ic_logo_glass_prism`, `PreferencesManager`, `MainActivity`)**: Added selectable **ULTRA Player Logo Icon** options (`None`, `Frosted Play`, `Glass Prism`) in Themes; widened the `ULTRA Player` glass halo border by `+3dp` (`7dp` inset); applied the same frosted glass halo background to the top-right profile avatar and shrunk it by 20% (`45dp`); and applied a slightly darker `1.2dp` border across the floating dock, selected tab pill, and About tab cards & buttons for better visibility in both Light and Dark modes.

## v1.21.53
- **Audio/Subtitle Language Labels, 3D Folder Card Edge Shadow, Bold Glass-Halo Logo & Refined Selected Tab Pill (`PlayerActivity`, `VideoAdapter`, `MainActivity`)**: Added `formatTrackLabel` so audio and subtitle selectors always display human-readable language names plus label/channel info (e.g., `Hindi • 5.1`, `English • Forced`); added a subtle 2-step dark outer edge shadow strictly on `FolderVH` cards for 3D depth without muddying the glass interior; made `"ULTRA Player"` fully bold with a double-layered frosted glass halo pill matching the Play FAB; and replaced the chalky selected bottom-nav pill with a sleek translucent glass pill (`1px` hairline rim).

## v1.21.52
- **Inset Video Footer Progress Bar, Lighter Glass Blur, Default-Visible Chips & Blurred Video Popup (`item_video_cinematic.xml`, `VideoAdapter`, `MainActivity`)**: Placed `progressWatched` inset below the title and `Resume` button inside the vertical `glassFooter` (`4dp` tall, `12dp` horizontal margin); lightened `glassFooter` blur tint for an airy frosted look; changed `filterChipsHiddenByLogo` default to `false` so action chips show by default on Folders and Videos tabs; and added live screen-region capture + 2-pass blur behind the `showVideoMenu` `PopupWindow`.

## v1.21.51
- **Design 06 Elevated Glass Footer Video Cards & Mark as New (`item_video_cinematic.xml`, `VideoAdapter`, `PreferencesManager`, `MainActivity`)**: Redesigned Videos tab cinematic cards to an inset elevated frosted glass footer (`FrostedGlassBackdropDrawable` over the thumbnail) with `1px` specular rim, frosted glass halo rings behind the circular Play button (NEW/unplayed) and `Resume • XX:XX` pill (in-progress), `NEW` + duration badges floating above the footer, `CONTINUE WATCHING` badge, and `3dp` footer progress bar; added **"Mark as New"** to the video options popup (`prefs.markAsNew`) to clear resume progress and `CONTINUE WATCHING` state.

## v1.21.50
- **No-Overlap Action Chips & Subtle Dual-Tone Folder Card Top Frost (`MainActivity`, `VideoAdapter`)**: Added a layout-change listener on `headerContainer` in `updateTopScrollLayout` with `6dp` breathing room so the first folder card sits cleanly below the action chips at rest (scrolling under them only when scrolled); and added a subtle dual-tone `topHeaderFrost` gradient band along the top header zone of `FolderVH` cards.

## v1.21.49
- **Always-On Glass on Themes & About Tabs + Improved Aggressive Blur (`ThemeEngine`, `FrostedGlassBackdropDrawable`, `MainActivity`)**: Added `forceGlass` so Themes and About tabs always use translucent frosted glass cards, `0dp` elevation, and scroll behind the header & floating dock even when `Aggressive Glassified Blur` is off; reduced About/Themes button shadows and borders (`1px`); raised Light Mode frosted tint alphas (`116/88` header/chips, `124/96` dock) and increased `aggressive` blur radii to `(4, 3)` at `1/8` scale to melt scrolled dark text cleanly.

## v1.21.48
- **Redesigned Themes Tab Medallions & Cards (`MainActivity`, `ic_theme_contrast`, `ic_theme_grid`, `ic_theme_layers`, `ic_theme_play`)**: Upgraded the Themes tab cards to `24dp` rounded frosted glass with `56dp` double-layered glass halo medallions, soft ambient colored glow, crisp vector glyphs (`contrast`, `2x2 grid`, `stacked layers`, `rounded play`, and `Aa`), subtle `1px` borders on badge pills, and `34dp` circular glass chevron buttons.

## v1.21.47
- **Light Mode Folder Halo, Scrub Preview Placement & 165Hz Smoothness (`VideoAdapter`, `PlayerActivity`, `FrostedGlassBackdropDrawable`, `MainActivity`)**: Made the `FolderVH` outer glass halo clearly visible in Light Mode (`#64748B` -> `#475569` slate glass with `1px` rim); attached `scrubPreviewCard` to `controlsOverlay` so it anchors directly above the seekbar instead of the top of the screen and drops stale async frames; and optimized `FrostedGlassBackdropDrawable` (`1/8` downsample, reusable `IntArray` buffers, `24ms` capture throttle) + `RecyclerView` caching (`10` views) for buttery 165Hz scrolling.

## v1.21.46
- **Glass-Halo Folder Icon & YouTube-Style Seekbar Scrub Preview (`VideoAdapter`, `PlayerActivity`)**: Styled `FolderVH`'s `iconBadge` to match the double-layered glass halo + solid accent inner circle of the Play FAB with a crisp white minimal folder icon; and added a YouTube-style live thumbnail + timestamp/delta seconds preview card (`scrubPreviewCard` via background `MediaMetadataRetriever`) that tracks the seekBar thumb while scrubbing.

## v1.21.45
- **Modernized Folder, Video Pill, Storage Pill & Themes Icons (`ic_folder`, `ic_video`, `ic_storage_chip`, `ic_nav_themes`, `VideoAdapter`)**: Replaced the boxy folder icon with a sleek dual-tone rounded vector (`ic_folder.xml` with recessed back tab + elevated front pocket); updated `ic_video.xml` to a rounded video-frame with centered play triangle; replaced the floppy-disk `ic_storage_chip.xml` with a modern dual-bay SSD/storage drive icon; and modernized `ic_nav_themes.xml` to an outlined palette with crisp swatch dots.

## v1.21.44
- **Player-UI Style Liquid-Glass Video Options Popup (`MainActivity`)**: Replaced the default Android `PopupMenu` in `showVideoMenu` with a `24dp` rounded frosted liquid-glass `PopupWindow`, `1px` minimal hairline rim, video title header, and modern pill action rows with icons & ripples matching the Player UI sheets.

## v1.21.43
- **Modern 3D Layered Folder Card Icon (`VideoAdapter`)**: Replaced the flat Material folder vector in `FolderVH` with a modern multi-layered 3D depth drawable (`createModernFolderDrawable`) featuring a recessed back tab, peeking frosted document sheet, gradient front pocket, and top specular highlight tinted with the active theme accent.

## v1.21.42
- **Idle-State Glass Pills (`FrostedGlassBackdropDrawable`, `MainActivity`)**: Erased capture bitmaps to `Color.TRANSPARENT` and preserved alpha across `fastBoxBlur` so `Search`, the 3-dot menu, and action chips (`Watched`, `My List`, `4K / HD`, `File Explorer`) no longer turn opaque black in the idle unscrolled state; switched Dark mode `aggrGlass` pill tints to a translucent white frost sheen (`52 -> 16` alpha) so the ambient crimson header glow shines through cleanly.

## v1.21.41
- **Restore Carousel Video Thumbnail Border (`VideoAdapter`)**: Restored the original `2.5dp` white (`#B8FFFFFF` in Dark mode) frame on carousel video thumbnails while keeping the minimal `1px` border on the carousel play button and all other glass elements.

## v1.21.40
- **Minimal 1px Borders Everywhere (`MainActivity`, `VideoAdapter`, `ThemeEngine`)**: Switched folder tab action chips, `Search` & 3-dot menu pills, `FolderVH` cards/top-lip/icon-badge/metadata-pills, carousel thumbnails & play button, `fabResumePlay`, `bottomNavContainer`, and `frostedGradientDrawable` cards to subtle `1px` hairline borders and flat elevation.

## v1.21.39
- **Minimal 1px Borders Across Player UI (`PlayerActivity`)**: Replaced thick `1dp–1.2dp` borders and heavy `3dp–16dp` 3D elevations on `playerTopBar`, `playerBottomBar`, transport & floating buttons, `btnPlayPause` halo/core, `btnDecoder`, `btnPlayerTools`, `pill2xSpeed`, and popup sheets (`playerToolsSheet`, `filterStudioSheet`, `playerSelectorSheet`) with subtle `1px` hairline borders and flat-glass elevation.

## v1.21.38
- **True Translucent Glass Cards, Rich Ambient Mesh & Transparent Header/Chip/Dock Blur (`ThemeEngine`, `VideoAdapter`, `MainActivity`)**: Added a 3-orb ambient mesh canvas behind all tabs when `Aggressive Glassified Blur` is active; dropped card surface opacity to genuinely translucent glass (`#5CFFFFFF` / `78–96` alpha Light, `#4A1E202B` / `58–74` alpha Dark) with crisp white specular rims and `0dp` elevation so Android drop-shadows don't muddy translucent cards; made `headerContainer` backdrop translucent; and lowered `Search`, filter chips, and floating dock tint alphas (`76/52` Light, `28/28` Dark) so live blurred content pops through clearly.

## v1.21.37
- **Minimal OSD Border & Deep Creamy Aggressive Glass Blur Everywhere (`PlayerActivity`, `MainActivity`, `ThemeEngine`, `VideoAdapter`)**: Reduced the brightness/volume OSD card & icon border to a minimal `1px` hairline; enabled `Themes` and `About` tabs to scroll behind `headerContainer` and `bottomNavContainer` when `Aggressive Glassified Blur` is active; added `themesTabContainer` to live glass backdrop providers (`headerSourceProvider`, `dockSourceProvider`, `chipSourceProvider`); and tuned `frostedGradientDrawable`, `FolderVH`, `headerContainer` pills, unselected filter chips, and the floating bottom dock to match the deep creamy live-blur look in both Light and Dark modes.

## v1.21.36
- **Revert 10s Seek Icons & Aggressive Glassified Blur Across All Tabs (`MainActivity`, `ThemeEngine`, `VideoAdapter`, `FrostedGlassBackdropDrawable`, `PreferencesManager`)**: Reverted `ic_replay_10` / `ic_forward_10` to `v1.21.33` icons; added an **"Aggressive Glassified Blur (All Tabs)"** toggle (`aggressiveGlassBlur`) that enables a 3-pass creamy backdrop blur, ambient glowing canvas behind all 4 tabs (`Folders`, `Videos`, `Themes`, `About`), and translucent frosted glass surfaces across folder cards, video cards, Themes cards, and About cards.

## v1.21.35
- **Centered Liquid-Glass OTA Update Popup (`OtaBottomSheet`)**: Converted the OTA updater from a bottom sheet into a centered floating liquid-glass popup dialog (`styleDialogWindow`, `24dp` frosted card, circular accent icon medallion, scrollable changelog box, rounded `ScaleDrawable` download progress bar, and cancel-lock during active download).

## v1.21.34
- **Modern Rounded 10s Seek Icons (`ic_forward_10.xml`, `ic_replay_10.xml`)**: Replaced the outdated blocky 10s rewind/forward icons with sleek rounded-stroke circular arc and geometric `10` vectors.

## v1.21.33
- **Restore Non-Stretched Carousel, Frosted OSD Icon Circle & Rounded Progress Bar End-Caps (`VideoAdapter`, `PlayerActivity`, `ThemeEngine`)**: Reverted folder `coverflow_deck` and `headerRow` back to the non-stretched `v1.21.31` layout; added richer frosted glass sheen to the brightness/volume OSD icon circle (`osdVerticalIcon`); and switched `ThemeEngine.createProgressDrawable` from `ClipDrawable` to `ScaleDrawable` so the red progress bar keeps rounded circular end-caps at every fill level.

## v1.21.32
- **Top-Aligned Carousel with Frosted Header Overlay, Player OSD Icon Glass Pill & Luminous Header/Chip Glass (`VideoAdapter`, `PlayerActivity`, `MainActivity`, `FrostedGlassBackdropDrawable`)**: Extended folder `coverflow_deck` up to touch the top of the card with `headerRow` (icon, title, metadata pills) floating on top over a frosted gradient scrim; added a circular frosted glass pill behind the brightness/volume icon (`osdVerticalIcon`); and matched `topSearchPill`, `headerMenuPill`, and unselected filter chips to the luminous Player UI title bar glass recipe without opaque fallback fills.

## v1.21.31
- **Full Header & Filter Chip Live Blur, Frosted Card/TopLip Sheen, Halo FAB Blur & Modern Dock Icons (`MainActivity`, `VideoAdapter`, `activity_main.xml`)**: Enabled scrolling behind `headerContainer` on Folders & Videos tabs so `topSearchPill`, `headerMenuPill`, and filter chips blur live on scroll; added `FrostedGlassBackdropDrawable` to `fabResumePlay` outer halo and unselected filter chips; added frosted glass sheen to folder `topLip` and `cardFrostSheen` behind the carousel; and replaced bottom dock icons with modern rounded vectors (`ic_nav_folders`, `ic_nav_videos`, `ic_nav_themes`).

## v1.21.30
- **Restore Folder Notch/Carousel, Glass Halo FAB & Confined Neutral Popup UI (`VideoAdapter`, `MainActivity`, `PlayerActivity`, `ThemeEngine`)**: Reverted folder notch and carousel sizing/clipping while keeping improved metadata pills; styled `fabResumePlay` with the player UI double-layered glass halo; confined player popup blur strictly to the open popup sheet rect (no full-screen blur beside the popup); removed blue tint from popup sheets/tracks; unified popup SeekBars with the player UI seekbar; upgraded popup radio buttons to modern glass pill rows; and made the brightness/volume OSD a full circular stadium pill (`999f`).

## v1.21.29
- **Fix Light Mode Depth, Notch Cut, Pill Contrast & Floating Dock Blur (`MainActivity`, `VideoAdapter`, `FrostedGlassBackdropDrawable`)**: Tuned Light Mode canvas to `#EAEEF4` so white folder cards, stepped `topLip` back-tabs, and cool-slate hairlines pop with real 3D depth; seated the top-left crimson notch flush in its recessed groove; softened `iconBadge` to blush glass; clipped `coverflow_deck` flanking thumbnails cleanly inside card bounds; and upgraded `FrostedGlassBackdropDrawable` to `1/4` scale with overlap bounds checks to eliminate smear artifacts on the floating bottom dock.

## v1.21.28
- **Title Bar Screen Aspect Ratio Toggle (`PlayerActivity`, `activity_player.xml`)**: Replaced the title bar floating-window (PiP) button with a quick Screen Aspect Ratio toggle (`ic_aspect` / `cycleAspectMode()`).

## v1.21.27
- **Live Frosted Backdrop Blur on Floating Dock, Header Pills & Player Brightness/Audio OSD (`FrostedGlassBackdropDrawable`, `MainActivity`, `VideoAdapter`, `PlayerActivity`)**: Added `FrostedGlassBackdropDrawable` for true live frosted backdrop blur behind `bottomNavContainer`, `topSearchPill`, and `headerMenuPill` in both Light and Dark mode; matched Light/Dark folder card white specular rims, stepped back-tabs, and glossy white-rimmed metadata pills/shadows; and extended GPU liquid-glass blur + translucent styling to the player brightness, volume, and seek OSD cards (`osdVerticalCard`, `osdCenterCard`).

## v1.21.26
- **Eliminate Dual-Tone Glass Pills & Upgrade 25-Tap Spiral Blur (`ThemeEngine`, `VideoGlSurfaceView`, `PlayerActivity`)**: Fixed `ThemeEngine.applyPillSurface` so translucent glass fills (`alpha < 120`) stay true translucent glass instead of blending opaque white/gray dual-tone gradients; upgraded `sampleFrostedBlur` to a smooth 25-tap golden-angle spiral Gaussian blur with frosted luminance scatter (eliminating stipple/ring artifacts); and restored Themes-controlled `progressThicknessDp`, `playerTopBarHeightDp`, and `playerBottomBarHeightDp`.

## v1.21.25
- **Concept 8 GPU Liquid-Glass Player HUD & Popup Blur (`VideoGlSurfaceView` + `PlayerActivity`)**: Added per-region SDF 17-tap Gaussian blur in the OpenGL video shader behind the top ribbon, bottom ribbon, outer transport circles, and `86dp` Play halo ring (`64dp` crimson core), upgraded popup backdrop blur, added `10` labels to `ic_replay_10`/`ic_forward_10`, aligned Light/Dark popup frost translucency, and added a `"Liquid Glass Player HUD Blur"` toggle in Themes -> Video Player settings.

## v1.21.24
- **Flexible MKV Cluster Header Parsing (`MkvClusterSeekMap`)**: Updated `parseClusterHeader` to skip optional `CRC-32` (`0xBF`), `Void` (`0xEC`), `Position` (`0xA7`), and `PrevSize` (`0xAB`) elements before `Timecode` (`0xE7`) inside MKV Clusters so ongoing/muxed MKVs with those elements can seek cleanly.

## v1.21.23
- **Ongoing Download Seek Fix (`MkvClusterSeekMap`)**: Removed the `5%` minimum offset clamp (`coerceIn(0.05, 0.95)`) and fixed `found == null` to shrink `hiPos` below `est` instead of advancing `loPos` into undownloaded `0x00` bytes, so seeking within the downloaded portion of pre-allocated MKVs works instead of snapping to `0`.

## v1.21.22
- **Ongoing / Partial Download Playback (`PlayerHolder`)**: Fixed `Unexpected IllegalStateException: No valid varint length mask found` when playing ongoing/pre-allocated MKV downloads. Added zero-padded/partial download detection (`FLAG_DISABLE_SEEK_FOR_CUES` to avoid seeking to undownloaded `Cues`) and graceful `RESULT_END_OF_INPUT` / `noCues` fallback in `Extractor.read`.

## v1.21.21
- **Fix `SeekMap` Floor Contract (`MkvClusterSeekMap`)**: Fixed the root cause of remaining snap-to-zero seeks (`res > req` causing `PREVIOUS_SYNC` to fall back to `pos=0`). `MkvClusterSeekMap.getSeekPoints` now always returns `floor <= requestedTimeUs` (with optional `ceil >= requestedTimeUs`), satisfying ExoPlayer's `SeekMap` contract.

## v1.21.20
- **Bracketed Interpolation & Full-Window Cluster Caching (`MkvClusterSeekMap`)**: Upgraded `MkvClusterSeekMap` to cache all Clusters discovered in each scan window, bracket `loPos`/`hiPos` from `clusterCache` using linear interpolation instead of resetting to `0..fileLen`, pick the closest Cluster to the target timestamp, and log `mkvSeek` resolutions for diagnostics.

## v1.21.19
- **Wider 8MB Cluster Scan Fallback (`MkvClusterSeekMap`)**: Added an `8MB` window fallback when a `2MB` scan misses a large Cluster, plus `clusterCache.floorEntry` fallback before returning `SeekPoint.START`, eliminating intermittent snap-to-zero seeks on large MKV clusters.

## v1.21.18
- **Unindexed MKV/WebM Cluster-Aligned Seeking (`MkvClusterSeekMap`)**: Added `MkvClusterSeekMap.kt` to scan real EBML Cluster headers (`0x1F 0x43 0xB6 0x75`) and `0xE7` timestamps on local `.mkv`/`.webm` files missing `Cues`, and wired it into `PlayerHolder.kt` so seeking lands cleanly on Cluster boundaries without snapping back to `pos=0` or throwing `ParserException`.

## v1.21.17
- **Detailed Player Error Cause Logging**: Added `cause=` (`cause.javaClass.simpleName:cause.message`) to `onPlayerError` in `PlayerActivity.kt`.

## v1.21.16
- **Reverted Byte-Offset SeekMap Wrapper & Added Error Logging**: Removed the `ConstantBitrateSeekMap` wrapper in `PlayerHolder.kt` (which caused `ParserException` / `state=1` on MKV/MP4 cluster seeks) and added `onPlayerError` logging in `PlayerActivity.kt`.

## v1.21.15
- **ConstantBitrateSeekMap Fallback for Unseekable Containers**: Wrapped `DefaultExtractorsFactory` (`PlayerHolder.kt`) so any extractor emitting `SeekMap.Unseekable` with known `durationUs > 0` and `input.length > 0` (such as MKV/WebM without `Cues`) is upgraded to `ConstantBitrateSeekMap`, and added `ext=` to `trackInfo` logs (`PlayerActivity.kt`).

## v1.21.14
- **Exact Seeking & Track Diagnostics**: Switched `SeekParameters` to `SeekParameters.EXACT` (`PlayerHolder.kt`) and added `trackInfo` debug logging (`sampleMimeType`, `containerMimeType`, `duration`, `isCurrentMediaItemSeekable`) on `STATE_READY` (`PlayerActivity.kt`).

## v1.21.13
- **Restored MKV Cues Seeking Across All Videos**: Removed `MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES` from `PlayerHolder.kt` (which caused `MatroskaExtractor` to return `Unseekable` on normal MKV files), while keeping `FileDataSource` (`Uri.fromFile`) and `SeekParameters.PREVIOUS_SYNC`.

## v1.21.12
- **FileDataSource Random-Access Seeking Fix**: Updated `PlayerHolder.buildMediaItem` (`PlayerHolder.kt`) to use `Uri.fromFile(File(videoPath))` whenever the local file is readable instead of `content://` `ContentDataSource`, ensuring exact file length and random-access seeking for progress bar drags and 10s jumps.

## v1.21.11
- **MKV/WebM Seek Snap-Back Fix**: Added `MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES` on `DefaultExtractorsFactory` (`PlayerHolder.kt`) so incomplete or unindexed MKV/WebM files use `ConstantBitrateSeekMap` instead of resetting `pos=0` on broken Cues.

## v1.21.10
- **Fixed Seekbar Snap-Back to 0**: Switched `ExoPlayer` `SeekParameters` in `PlayerHolder.kt` from `CLOSEST_SYNC` to `PREVIOUS_SYNC` so seeking in unindexed or partially downloaded videos lands on the nearest preceding keyframe instead of snapping back to `pos=0`.

## v1.21.9
- **3D Carousel Rows Option (4 Rows Default / 3 Rows +40% Height)**:
  - Added `acrylicFolderRows` (`PreferencesManager.kt`, default `4`) and a `3D Carousel Rows` selector (`4 Rows (Default)` / `3 Rows (+40%)`) in Themes -> Homepage Folder & Icon Style when `3D Acrylic Folder Cards (Carousel)` is enabled (`MainActivity.kt`).
  - Scaled `coverflow_deck` (`84dp -> 120dp`), `ivHero` (`78dp -> 112dp`), flanking thumbnails (`108x66dp -> 122x94dp`), `scrimView`, and `playCircleContainer` (`36dp -> 42dp`) by ~40% when `3 Rows` is selected (`VideoAdapter.kt`).

## v1.21.8
- **Removed Carousel 3-Dot Indicator**: Removed the 3-dot pagination indicator (`dotsRow`) from `coverflow_deck` (`VideoAdapter.kt`).

## v1.21.7
- **Oval-Clipped Play Blur & Storage-Pool-Matched About Cards**:
  - Added oval `ViewOutlineProvider` + `clipToOutline = true` on `playCircleContainer` and `playBlurDisc` (`VideoAdapter.kt`) to eliminate the square blur artifact behind the hero Play circle.
  - Applied `ThemeEngine.applyCardSurface(..., clickableRipple = false)` to `profileCard`, `aboutAppCard`, and `aboutChangelogCard` (`MainActivity.kt`) so all About tab cards match the Storage Pool card surface.

## v1.21.6
- **Smooth Coverflow Carousel Swiping**: Removed child click listeners on `ivHero` and `playCircleContainer` that were intercepting touch events, and added live horizontal drag tracking (`ACTION_MOVE`) + vertical-scroll handoff + smooth snap-back/swipe animation on `coverflow_deck` (`VideoAdapter.kt`).

## v1.21.5
- **Restored Light Mode Folder Pill Contrast**: Restored Light mode `metaPillsRow` (`VideoAdapter.kt`) to `#EBFFFFFF -> #D7E4E8F0` with crisp `#2E0F172A` rim border so `Videos` and `Size` pills stand out cleanly against the Light folder card.

## v1.21.4
- **Smoked Frosted Dark Mode Back Tab**: Softened `topLip` in Dark mode (`VideoAdapter.kt`) to a subtle smoked frosted glass tint (`#241C1C22 -> #10141418`, `1dp` `#2EFFFFFF` rim) so it blends cleanly on AMOLED Dark.

## v1.21.3
- **Glass Logo Border, Scroll-Safe Folder Open, Crystal Back Tab, Deeper Bottom Dock Blur & Compact About**:
  - Added `1.2dp` white specular glass border on `ULTRA Player` logo pill (`MainActivity.kt`).
  - Restricted folder opening to center video tile (`ivHero` / `playCircleContainer`) in `VideoAdapter.kt` so scrolling never accidentally opens folders.
  - Upgraded `iconBadge` depth & accent shadow blur (`6dp` elevation, `28dp` radial glow), crystal glass `topLip` (`1.2dp` white rim), and 5% wider horizontal spacing (`14dp` margins).
  - Deepened liquid blur translucency (`115..226`) on floating bottom dock (`ThemeEngine.kt`).
  - Expanded What's New (`tvAboutChangelogBody`) with latest changelogs and reduced About button size by 20% (`MainActivity.kt`).

## v1.21.2
- **Themes Icon Size, Videos Tab Chip Overlap Fix & 3-Layer Folder Depth**:
  - Increased Themes tab medallion symbol icon size (`◐`, `⊞`, `≡`, `▶`) to `24sp` (`MainActivity.kt`), keeping `Aa` at `18sp`.
  - Fixed initial Videos tab filter-chip overlap by re-running `updateTopScrollLayout()` via `headerContainer.post` after `kmFilterChipsRow` lays out.
  - Added 3-layer physical folder depth to `FolderCard` (`VideoAdapter.kt`): `10dp`-inset back stepped `topLip`, `22dp`-rounded `TL_BR` frosted `cardShape`, `40x8dp` recessed groove with `30x4dp` glowing `palette.primary` notch, and `48dp` radial accent glow behind the `38dp` circular `iconBadge`.

## v1.21.1
- **Readable Frosted Player Popups, GPU Video Blur, 2-Border Folder Stack & Glass Dark Icon Badge**:
  - **Player Popups (`VideoGlSurfaceView.kt`, `PlayerActivity.kt`)**: Added real GPU 9-tap Gaussian blur (`uBackdropBlur` / `setPopupBlur`) in `VideoGlSurfaceView` plus `RenderEffect` on `directSurfaceView` + `aspectFrame` so the actual video frame behind open popups blurs cleanly. Fixed `tvFilterTitle`, `tvToolsTitle`, `tvSelectorTitle`, `filterPageIndicator`, and close buttons to use `palette.textPrimary` / `palette.textSecondary` (with shadow removed) so Light mode titles like `Display Color & Saturation` are sharp and readable.
  - **2-Border Folder Cards & Glass Dark Icon Badge (`VideoAdapter.kt`)**: Simplified the top edge of `FolderCard` to 2 clean borders (`topLip` + `cardShape`) with a single glossy top-left `acrylic_top_notch` capsule, replaced the dark dual-tone `iconBadge` with a frosted glass oval (`#2EFFFFFF -> #0EFFFFFF`, `1.2dp` white rim, dynamic `accent` tint on `ivFolder`).

## v1.21.0
- **Frosted Glass Pills, Stronger Blur Across UI & Compact About Profile**:
  - **Homepage Glass Pills (`VideoAdapter.kt`, `MainActivity.kt`)**: Converted `metaPillsRow` (`22 Videos`, `6.12 GB`), `topSearchPill`, `headerMenuPill`, and unselected filter chips from opaque neumorphic fills to translucent frosted glass pills with white specular rims.
  - **Carousel Glass Borders & Play Button Blur (`VideoAdapter.kt`)**: Increased coverflow thumbnail glass borders to `2.5dp`, and upgraded the hero play circle with a blurred frosted glass disc (`RenderEffect` on API 31+) + `1.5dp` white rim ring behind a crisp white Play icon.
  - **Player Popup Blur & Overall Blur (`PlayerActivity.kt`, `ThemeEngine.kt`)**: Replaced opaque neumorphic dialog/sheet fills with smoky translucent frosted glass, applied up to `72f` video backdrop blur (`aspectFrame` + `subtitleView`) and HUD dimming when player popups open, enabled `FLAG_BLUR_BEHIND` (`28..64`) + `FLAG_DIM_BEHIND` on styled dialogs, and deepened translucency across dual-tone headers and floating bottom docks.
  - **Compact About Card (`MainActivity.kt`)**: Removed the preset profile icon picker row (`tvChooseAvatarLabel` + `avatarPickerRow`) above `Edit Name` / `Gallery Photo` and shrunk `ivProfileAvatar` to `56dp` for a compact layout.

## v1.20.99
- **Clean Smoked Dark Border, Smooth Cascading Lips & Black-Frame Fix**:
  - Removed the red outer accent ring on Dark mode `FolderCard` (`VideoAdapter.kt`), restoring a clean neutral smoked glass rim (`#CC141418`, `46` white border alpha), smoothed `topLipOuter` / `topLipInner` curved stroke edges without top black bars, and tucked flanking coverflow thumbnails (`108x66dp`, `14°` tilt) seamlessly behind the `48dp`-inset hero card.
  - Added `isNearBlackFrame` retry at 35% duration in `MediaScanner.loadThumbnail` (`MediaScanner.kt`) so dark fade-in frames no longer render solid black thumbnails.

## v1.20.98
- **Exact Replica Homepage FolderCards (4+ Cards Fit)**:
  - Upgraded `FolderVH.bind` (`VideoAdapter.kt`) with crisp 2-step cascading top-edge glass tabs (`topLipOuter` + `topLipInner` with `1dp` rims), seated top-left jewel notch (`32dp x 5.5dp`), Material vector icons (`ic_video` & `ic_storage_chip`) inside frosted glass metadata pills, `38dp` circular folder medallion, diagonal gloss reflection on `ivHero`, and compact `84dp` coverflow deck (`90x64` flanking cards with `18°` tilt, `56dp` side margin `78dp` hero) so 4 full folder cards + 5th peeking behind the dock fit on screen.
  - Defaulted `filterChipsHiddenByLogo = true` in `MainActivity.kt` (triple-tap `"ULTRA Player"` restores the filter bar anytime) and filtered out `durationMs == 0` black previews when playable frames exist.

## v1.20.97
- **AMOLED Dark FolderCard Frame & 44dp Icon Badge**: Updated `FolderVH.bind` (`VideoAdapter.kt`) with `#141215` dark surface, subtle top crimson wash, `1.5dp` accent-tinted outer border, and `44dp` circular glowing folder icon badge.

## v1.20.96
- **Reverted Themes Icons & Compact Glass About Cards**: Reverted Themes tab medallion icons to clean gradient ovals, made About tab cards (`profileCard`, `aboutAppCard`, `aboutChangelogCard`) compact with frosted glass + `TL_BR` theme-accent sheen, and collapsed `aboutAppCard` and `aboutChangelogCard` bodies by default (tap to expand).

## v1.20.95
- **2-Step Cascading Top-Edge Depth & Glassmorphic Themes Icons**: Upgraded `FolderCard` (`VideoAdapter.kt`) with a two-step cascading top-edge glass stack (`topLipOuter` + `topLipInner`), and upgraded Themes tab medallion icons (`MainActivity.kt`) to 3D glassmorphic ovals with top specular gloss and colored ambient shadows.

## v1.20.94
- **Top-Edge Depth Lip & High-Contrast Glass Pills**: Added a stepped `topDepthLip` layer to `FolderCard` (`VideoAdapter.kt`) and updated `metaPillsRow` with cool-tinted frosted glass fill (`#FFE4E8F0`) and a crisp `#2E0F172A` rim in Light mode.

## v1.20.93
- **Top-Edge Notch & Crisp Glass Pills**: Positioned `acrylic_top_notch` directly on the top-left card border edge (`clipChildren = false`, `translationY = -12dp`), and replaced emoji prefixes in `metaPillsRow` with crisp `▶` / `▣` icons, `4dp` elevation, and glossy white rim borders.

## v1.20.92
- **Folder Notch Glow & Glossy Glass Pills**: Added a diffused theme-accent glow halo + shadow (`outlineSpotShadowColor` / `outlineAmbientShadowColor`) to `acrylic_top_notch`, and upgraded `metaPillsRow` pills to translucent frosted glass with a top-half white gloss highlight band.

## v1.20.91
- **Translucent Glass FolderCard & Resume-Frame Thumbnails**: Updated `FolderVH.bind` (`VideoAdapter.kt`) with translucent frosted glass tint (`#CC141418` / `#E0FFFFFF`) and diagonal `TL_BR` theme-accent sheen, and updated `MediaScanner.loadThumbnail` (`MediaScanner.kt`) to extract and cache video frames at `lastPositionMs` when available.

## v1.20.90
- **Dynamic Theme Accent & Recessed Groove Notch**: Replaced hardcoded `#E11D48` in `FolderVH.bind` with dynamic `palette.primary` + `accentLight` across the top-left recessed groove notch, `iconBadge`, `NEW` pill, and card shadow glow, plus glossy `3dp`-elevated metadata pills.

## v1.20.89
- **2dp Glass Rim, Smooth Swipe & Accent Glow**: Increased thumbnail foreground rim border to `2dp`, added `160ms` decelerate slide+fade animation on coverflow swipe, and added subtle crimson ambient/spot shadow glow on folder cards.

## v1.20.88
- **Visible Thumbnail Rim Borders**: Moved the `1.5dp` white specular rim border on `ivHero`, `ivLeft`, and `ivRight` to `foreground` so it draws crisply on top of the video thumbnail bitmaps.

## v1.20.87
- **Swipeable 3-Card Coverflow**: Added horizontal swipe gesture on `coverflow_deck` in `FolderVH.bind` to cycle through folder videos and update thumbnails, title, duration, and pagination dots while keeping the 3-card fanned layout intact.

## v1.20.86
- **Frosted Glass Metadata Pills & Icon Depth**: Upgraded `FolderVH` metadata pills (`📹 Videos`, `💾 Size`, `NEW`) with frosted glass gradients, `2dp`–`3dp` elevation, and icons, and added blush gradient + `3dp` elevation on `iconBadge`.

## v1.20.85
- **Reliable 3-Card Fanned Coverflow & Card Margins**: Replaced `ViewPager2` (which clipped offscreen pages) with the 3-card fanned `FrameLayout` (`ivLeft` + `ivRight` at `rotationY = ±22°` + `ivHero` + 3 pagination dots), and added `12dp` horizontal margins and `1.2dp` `#1F000000` outer border on `cardRoot`.

## v1.20.84
- **Fix Pill Order & Flanking Peek Cards**: Forced `tvNewBadge` (`NEW`) to always render last on the right after `[Videos] [Size]`, and disabled `clipToOutline` on `cardRoot` with `56dp` peek padding so left and right flanking cards are clearly visible.

## v1.20.83
- **Coverflow Flanking Peek Fix**: Updated `ViewPager2` peek padding to `68dp` with `-28dp` `translationX` and `clipChildren = false` so left and right flanking cards peek cleanly behind the center hero card.

## v1.20.82
- **Startup Crash Fix (`ViewPager2`)**: Fixed `IllegalStateException: Pages must fill the whole ViewPager2 (use match_parent)` by setting `MATCH_PARENT` height on coverflow page items in `FolderVH.bind`.

## v1.20.81
- **Interactive Swipeable 3D Coverflow Carousel**: Upgraded `FolderVH.bind` to a `ViewPager2` carousel with `64dp` peek padding, `offscreenPageLimit = 2`, and a dynamic 3D `PageTransformer` (`rotationY = ±22°`, `scale = 0.80..1.0`, `alpha = 0.86..1.0`, and smooth overlay fade).

## v1.20.80
- **Folder Card Padding & Pill Alignment**: Added `10dp` horizontal padding on `coverflow_deck`, shrunk flanking cards to `88dp×72dp`, aligned all 3 header pills to `22dp` height, centered the `28dp×4dp` crimson notch above the `36dp` folder icon, and applied the pill header consistently even when no previewable thumbnails exist.

## v1.20.79
- **4-Card Compact Folder Layout**: Shrunk `FolderVH` coverflow deck to `96dp` (`90dp` hero, `72dp` flanking wings), `34dp` folder icon badge, and `8dp` card spacing so 4 full folder cards fit on screen.
- **Right-Aligned Metadata Pills**: Replaced plain `tvFolderMeta` subtitle with compact `Videos` and `Size` pills next to `NEW`.
- **Skip `.trashed-` Previews**: Filtered out `.trashed-` files when selecting folder coverflow previews.

## v1.20.78
- **Complete 3D Coverflow Folder Cards**: Added top-left crimson notch (`32dp×4dp`), bottom gradient scrim + subtle hero video title (`10.5sp`), and 3 pagination dots on `FolderVH.bind`, with compact `104dp` deck height so 4 folder cards fit comfortably on screen.

## v1.20.77
- **Frosted-Glass Top Header Pills**: Styled `topSearchPill` and `headerMenuPill` with translucent frosted glass (`#99121216` dark / `#CCFFFFFF` light) and `1dp` specular rim borders.

## v1.20.76
- **Vertical 3D Acrylic Folder Card Layout**: Fixed `FolderVH.bind` so `cardRoot` switches to `VERTICAL` orientation with the header row on top and the 3-card coverflow carousel centered below.
- **2-Tap Hide / 3-Tap Restore Filter Chips**: Updated `tvAppTitle` click gesture so double-tapping hides `kmFilterChipsRow` and triple-tapping restores it immediately.

## v1.20.75
- **Inline 3-Card Coverflow Folder Cards**: Added an inline 3-card fanned coverflow thumbnail carousel (`110dp×88dp` angled side wings + `112dp` center hero thumbnail with frosted play button and duration badge) inside `FolderVH.bind` when `acrylicFolderCardsEnabled` is enabled.
- **Hidden Filter Chip Bar**: Hid `kmFilterChipsRow` on Folders and Videos tabs so the first folder card starts directly below the top header.

## v1.20.74
- **Pure Single-Tone Glass Filter Chips**: Replaced `ThemeEngine.applyPillSurface` on inactive filter chips in `buildKmFilterChips()` with a clean flat frosted-glass `GradientDrawable` so there is no dual-tone banding.

## v1.20.73
- **3D Acrylic Folder Cards**: Implemented `acrylicFolderCardsEnabled` in `FolderVH.bind` with `22dp` frosted acrylic glass, `1.2dp` specular rim, `10dp` elevation, and `#BE123C` folder icon.
- **Frosted Glass Home Filter Chips**: Updated `buildKmFilterChips()` inactive chips to translucent frosted glass (`#29FFFFFF` dark / `#D2FFFFFF` light) with specular rim borders.

## v1.20.72
- **3D Acrylic Folder Cards Toggle**: Added `"3D Acrylic Folder Cards (Carousel)"` toggle under **Themes → Homepage Folder & Icon Style**.

## v1.20.71
- **Strict Liquid-Glass Player Buttons**: Cleared `backgroundTintList` on all player HUD buttons (`btnBack`, `btnFilters`, `btnAudio`, `btnSubtitles`, `btnPip`, transport circles, and `btnPlayPause`) and applied pure white-alpha frosted glass circles with `1.2dp` specular rims, plus a `12dp` frosted halo ring around the crimson `Play/Pause` core.
- **3D Acrylic Folder Cards Preference**: Added `acrylicFolderCardsEnabled` preference in `PreferencesManager`.

## v1.20.70
- **Double-Layered Glass Play/Pause Halo**: Updated `btnPlayPause` with an outer frosted glass halo ring and inset cherry-red glass core (`LayerDrawable`).
- **Popup White Controls**: Locked `filterPageIndicator`, `btnCloseSelector`, and `btnCloseTools` to crisp `#FFFFFF` in both Dark and Light modes.

## v1.20.69
- **Concept 8 HUD White Text & Icons Lock**: Locked all player HUD text (`tvVideoTitle`, `tvCurrentTime`, `tvTotalTime`, `tvSelectorTitle`, `tvToolsTitle`, `tvFilterTitle`) and icons (`btnBack`, `btnFilters`, `btnAudio`, `btnSubtitles`, `btnPip`, transport buttons) to crisp `#FFFFFF` with subtle dark drop shadow in both Dark and Light modes, and matched `btnFilters` to the frosted glass circle style.

## v1.20.68
- **Concept 8 Liquid-Glass Player HUD**: Redesigned `playerTopBar` and `playerBottomBar` as floating stadium-rounded liquid-glass ribbons (`20dp` horizontal / `14dp` vertical margins, `999f` corner radius, specular rim), with frosted circular transport buttons, glowing crimson `Play/Pause` and `HW+` pills, and a frosted `Options` pill.

## v1.20.67
- **4s Long-Press Restore Fix**: Disallowed parent touch interception on `tvAppTitle` so holding for 4 seconds reliably restores `kmFilterChipsRow`.
- **Colorful 3D Glassmorphic Logo**: Upgraded `ULTRA Player` logo pill to a multi-stop iridescent glassmorphic gradient (`#00E5FF` → `#8A2BE2` → `#FF007F`) with `1.5dp` rim and `10dp` 3D elevation.

## v1.20.66
- **Logo Gesture for Filter Chips**: Double-tapping `ULTRA Player` logo on Folders/Videos tabs hides `kmFilterChipsRow`; holding/long-pressing the logo for 4 seconds restores it.

## v1.20.65
- **Permanent Filter Chips on Folders & Videos**: Kept `kmFilterChipsRow` permanently visible on both Folders and Videos tabs, with `headerContainer.bottom` (fallback `156dp`) clearance so the first card starts cleanly below the chips when top-scroll is enabled.

## v1.20.64
- **Filter Chips on Folders Homepage**: Restored `kmFilterChipsRow` (`All`, `Watched`, `My List`, `4K / HD`, `File Explorer`) on the first tab homepage (`currentTab == Tab.FOLDERS && activeFolder == null`).

## v1.20.63
- **Exact Top-Scroll Clearance**: Used `headerContainer.bottom` (fallback `116dp`) for `recyclerView` top padding when `cinematicScrollTopBar` is enabled so the first card always starts cleanly below the top action buttons.

## v1.20.62
- **Search Bar Close Fix**: Clicking `btnClearSearch` (`X`) now hides `searchBarCard` and dismisses the keyboard.
- **Light Mode Borders & Accent Frost**: Added `#1C000000` minimal borders on Themes tab cards in Light Mode and a subtle white + chosen accent gradient backdrop across all tabs.
- **Consistent Top-Scroll Toggle**: Extracted `updateTopScrollLayout()` and called it on every tab switch (`renderCurrentView`) as well as `applyTheme`.

## v1.20.61
- **Static Clickable Top Header**: Brought `headerContainer` to front with `16dp` elevation so top action buttons remain clickable when `cinematicScrollTopBar` is enabled, and scoped top-scroll to the Videos tab and inside-folder view.

## v1.20.60
- **Light Mode Minimal Border Outlines**: Added subtle `#1C000000` border outlines on Light Mode `bottomNavContainer` and `tvAppTitle` so frosted pills stay crisp.
- **Scroll Videos Behind Top Bar Toggle**: Added `cinematicScrollTopBar` toggle in Themes so users can scroll videos behind `headerContainer` while keeping default start position below top options.
- **Player Logo Selection in Cinematic Mode**: Allowed `prefs.logoPillStyle` selection to apply in Cinematic mode.

## v1.20.59
- **More Aggressive Light Mode Frost**: Increased Light Mode frosted dock alpha range to `75%..100%` across all 4 tabs and boosted `ULTRA Player` logo pill frost to `#EBFFFFFF`.

## v1.20.58
- **Keep Videos Below Top Action Menu**: Constrained `swipeRefresh` below `headerContainer` (`layout_constraintTop_toBottomOf="@id/headerContainer"`) so folders and videos never overlap the top action menu.

## v1.20.57
- **ColorOS 17 Liquid-Glass Frosted Dock**: Upgraded `bottomNavContainer` to a multi-stop liquid-glass frosted gradient with `1.5dp` specular rim and `35%..100%` blur alpha range.
- **Frosted Top Header Backdrop**: Added a frosted-tinted gradient to `headerContainer` so scrolled videos do not clash with top action menus.

## v1.20.56
- **Scroll-Behind Top Navigation Bar**: Constrained `swipeRefresh` to `parent` top with `96dp` top padding on `recyclerView` so videos scroll up smoothly behind the top header bar just like the bottom dock.

## v1.20.55
- **Video Card Border & 5% Shorter Height**: Added a minimal `1dp` border (`#26FFFFFF` dark / `#1F000000` light) on `CinematicVH` cards and reduced card height by ~5% (`2.37f` aspect ratio).
- **Cinematic 2-Column Grid**: Enabled `prefs.videoGridColumns` in Cinematic mode so 2-column grid works properly.
- **Single Dock Blur Alpha Slider**: Connected `bottomBarBlurIntensity` directly to the frosted dock's alpha (`35%..95%`) in `applyTheme()`, and removed the redundant Roundness and Liquid Intensity sliders from Themes.

## v1.20.54
- **Continue Watching & Resume on All Played Videos**: Removed the `pos == 0` restriction in `CinematicVH.bind` so every played video with saved progress displays the `▶ CONTINUE WATCHING` badge and `▶ Resume` CTA pill.

## v1.20.53
- **Hidden Filter Chip Bar on Folders & Videos**: Hid `kmFilterChipsRow` on Folders and Videos tabs so cards start directly below the top header.
- **Balanced Frosted Dock Tints**: Tuned `bottomNavContainer` to `#CC121216` (80% dark) with white specular rim and `#E0FFFFFF` (88% light) with subtle dark outer border (`#14000000`) for crisp edges against `#FAFAFA`.

## v1.20.52
- **Frosted Dock Scrim**: Increased `bottomNavContainer` frosted glass opacity (`#D9111115` dark / `#E6FFFFFF` light with crisp specular rim) so scrolling text underneath is cleanly diffused without clashing with dock icons and labels.

## v1.20.51
- **Full-Screen Scroll-Behind Across All Tabs**: Updated `activity_main.xml` constraints so `swipeRefresh` (Folders/Videos), `homeThemesScroll` (Themes), and `aboutScroll` (About) extend to `parent` bottom behind the floating frosted-glass `bottomNavContainer` dock, while keeping `fabResumePlay` cleanly above the dock.

## v1.20.50
- **Frosted-Glass Dock Across All Tabs**: Applied the semicircular frosted-glass floating dock (`#B3121215` dark / `#B8FFFFFF` light) across all tabs and modes.
- **Themes Tab First Row Expanded**: Pre-expanded `"Theme, Brightness & Colors"` by default in `renderHomeThemesTab()`.
- **Frosted-Glass ULTRA Player Logo**: Applied frosted-glass pill styling with specular rim to `tvAppTitle` in cinematic mode.

## v1.20.49
- **Inside-Folder Full-Screen Feed**: Automatically hides the filter chip row and folder header bar when inside a folder (`activeFolder != null`) so 4–5 widescreen video cards fit cleanly on screen.
- **Semicircular Stadium Dock**: Updated `bottomNavContainer` to `999f` corner radius with `clipToOutline = true` for 100% semicircular stadium-rounded ends.
- **Sharp 1280×720 Video Thumbnails**: Upgraded `MediaScanner.loadThumbnail` from `320×200` / `280×170` to `1280×720` for crisp, non-blurry video thumbnails.

## v1.20.48
- **Cinema-Wide 2.25f Cards & Scroll-Behind Dock**: Updated `CinematicVH` to `2.25f` aspect ratio with `10dp` spacing, restored FPS in video metadata, added `110dp` bottom `recyclerView` padding so cards scroll behind the frosted-glass bottom navigation dock.
- **Themes Tab Liquid-Glass Redesign**: Redesigned Themes cards with `22dp` frosted liquid-glass surfaces, `48dp` colored gradient icon medallions, live preview badges, `30dp` circular `›` chevrons, and a glowing crimson `"Open Playback & OTA Settings"` CTA button.

## v1.20.47
- **Cinematic UI Refinements**: Updated to sleek `1.85f` widescreen aspect ratio, `14dp` corners, `10dp` side / `14dp` bottom margins, crisp `1dp` rim border, crimson header ambient glow, and larger `▶ CONTINUE WATCHING` (`11sp`) and `▶ Resume` (`36dp` height, `13sp`) pills.

## v1.20.46
- **Unified 16:9 Overlaid Cinematic Video Cards**: Added `item_video_cinematic.xml` & `CinematicVH` with full-bleed `16:9` thumbnail, gradient scrim, overlaid `▶ CONTINUE WATCHING` / `1080p` badge, `▶ Resume` / `NEW` pills, duration badge, and flush `3dp` `#E11D48` progress bar.

## v1.20.45
- **Updated Cinematic UI**: Styled `ULTRA Player` as a `#E11D48` stadium pill, restored the `Search` pill, and updated filter tabs to `34dp` stadium pills (`#E11D48` active, `#141416`/`#F4F4F5` inactive).

## v1.20.44
- **Removed Duplicate Top Nav**: Hid `topCinematicNavRow` in `updateNavSelection()` so only the bottom navigation bar is shown.
- **Full-Width Cinematic Card & Progress Bar**: Removed card padding, added dark scrim behind title/meta, and made the `3dp` Cherry Red progress bar span full-width.

## v1.20.43
- **16:9 Full-Width Cinematic Video Cards**: Enlarged video cards to true 16:9 full-width (`18dp` corners, `4dp` light-mode elevation) with `3dp` Cherry Red (`#E11D48`) progress bars when **Cinematic UI Mode** is enabled.
- **Bottom Navigation Restored**: Kept the navigation bar at the bottom in **Cinematic UI Mode**.

## v1.20.42
- **Cinematic UI Mode Toggle**: Added **Cinematic UI Mode (Top Nav & 16:9 Cards)** toggle under **Themes** with Cherry Red (`#E11D48`) accent, pitch-black AMOLED (`#000000`) / crisp off-white (`#FAFAFA`) surfaces, `▶ ULTRA` header, top navigation row with active indicator dot, and underline filter tabs.

## v1.20.41
- **Floating Bottom Nav 3D Pill**: Styled the active bottom navigation tab with a bright white (light) / frosted dark-glass (dark) 3D pill and accent-colored icon/label.
- **Enhanced 3D Glass Contrast**: Boosted 3-stop `TL_BR` specular contrast in `frostedGradientDrawable` when **3D Glassmorphic UI** is enabled.

## v1.20.40
- **3D Glassmorphic UI Across App (ColorOS 17)**: Extended 3-stop `TL_BR` 3D specular glassmorphic gradients to all cards, folder cards, video cards, and sheets via `frostedGradientDrawable`, with a **3D Glassmorphic UI (ColorOS 17)** toggle in the **Themes** tab.

## v1.20.39
- **Accent 3D Logo Pill Option**: Added **Accent 3D** to **ULTRA Player Logo Pill Style** under **Themes**, featuring a 3D `palette.primary` background, crisp white text, and a minimal subtle border.

## v1.20.38
- **50% Taller Themes Tab Bars**: Increased vertical padding (`18dp`) on collapsible Themes option rows and increased default `styleThemedSeekBar` track thickness from `6dp` to `9dp`.
- **Clean Light Theme Frosted Glass**: Removed black shadow-bleed and darkened gradients on Light theme pills/cards (`ThemeEngine.applyPillSurface`, `frostedGradientDrawable`, `applyCardSurface`) so controls look like bright frosted glass instead of grey shadows.

## v1.20.37
- **Collapsible Themes Tab Rows**: Collapsed all Themes tab option groups into single-row headers that expand/collapse on tap (`expandedThemeCards` preserves open state during live edits).

## v1.20.36
- **ULTRA Player Logo Pill Style Selector**: Added **Multicolor Glow**, **Folder Border**, and **No Border** toggle in the **Themes** tab to customize the header brand pill rim.

## v1.20.35
- **About Tab Button Bug Fixed**: Removed lines that overwrote `btnPickAvatarPhoto`/`btnCheckOtaFromAbout` backgrounds and `btnEditProfileName`/`btnOpenSettingsFromAbout` text colors, restoring 3D rounded pills with crisp white `14sp` bold text on all four buttons.
- **360° Iridescent Bloom ULTRA Player Pill**: Added a custom hardware-safe `Drawable` with 3-step iridescent outer bloom, `1.5dp` cyan/violet/magenta/peach rim, frosted fill, specular sheen, and heavy wide `ULTRA` + regular `Player` typography.
- **Separated Search & Circular Overflow Button**: Extracted `headerMenuPill` (`⋮`) into its own `40dp` circular glass button beside `topSearchPill`.
- **Upgraded Filter Chips**: Updated `All`, `Watched`, `My List`, `4K / HD`, and `File Explorer` to `14sp`, `24dp` radius, scarlet 3D gradient + outer red glow when active, and frosted `#1A1D24`/`#EEF1F6` glass pills when inactive.

## v1.20.34
- **About Tab Button Labels Fixed**: Explicitly set `Edit Name`, `Theme & Settings`, `Gallery Photo`, and `Check OTA` labels with `14sp` bold white (`#FFFFFF`) centered typography on all four About tab pill buttons.

## v1.20.33
- **Liquid Glass ULTRA Player Pill**: Removed all accent colors from `tvAppTitle` and applied a pure translucent liquid glass gradient with a subtle white specular rim.
- **About Tab White Button Text**: Forced `Color.WHITE` text on all four About tab buttons.

## v1.20.32
- **Iridescent 1.5dp Rim on ULTRA Player Pill**: Implemented `LayerDrawable` with `1.5dp` cyan-violet-magenta (dark) / pastel (light) gradient rim and frosted inner glass fill.
- **About Tab MaterialButton 3D Pill Fix**: Applied native `MaterialButton` `backgroundTintList`, `cornerRadius = 999dp`, `strokeColor`, `elevation`, and `ColorStateList.valueOf(Color.WHITE)` so all About buttons are rounded 3D pills with crisp white text.

## v1.20.31
- **About Tab 3D Pill Buttons Fixed**: Set `cornerRadius = 999dp` and `setTextColor(Color.WHITE)` after `applyPillSurface` on About tab `MaterialButton`s.
- **Translucent Glassmorphic Cards**: Lowered default card alpha in `frostedGradientDrawable` (`195/170` elevated, `165/140` standard) for a true glassmorphic look.
- **ULTRA Player Pill Glow**: Added `12dp` elevation, cyan/pink shadow glow, and text `shadowLayer` to `tvAppTitle` in ColorOS 17 mode.

## v1.20.30
- **ColorOS 17 ULTRA Player Pill**: Styled `tvAppTitle` with `ULTRA Player` typography and iridescent glass pill surface in ColorOS 17 Fluid mode.
- **About Tab 3D Accented Buttons**: Cleared `MaterialButton.backgroundTintList` so all About tab buttons render the 3D accented `applyPillSurface` style.
- **Inward Sound/Brightness OSD**: Moved `osdVerticalCard` margins to `145dp` (30% closer to Previous/Next buttons).

## v1.20.29
- **Accented 3D Ultra Player Pill**: Updated `tvAppTitle` to white text on a 3D `palette.primary` glassmorphic pill.
- **Compact About Tab & 3D Glass Buttons**: Reduced About card padding to `12dp` and applied 3D glassmorphic pill surfaces to About tab action buttons.
- **Inward Sound/Brightness OSD**: Moved `osdVerticalCard` margins to `110dp` so they sit right next to Previous/Next buttons.

## v1.20.28
- **3D Glassmorphic Pill Buttons**: Added `TL_BR` specular highlight-to-shadow gradient, `5dp` elevation, and `clipToOutline` to `ThemeEngine.applyPillSurface`.
- **Accent-Colored Ultra Player Title**: Updated `tvAppTitle` to use `palette.primary`.
- **Inward Sound & Brightness OSD**: Increased `osdVerticalCard` horizontal margins from `48dp` to `68dp`.

## v1.20.27
- **Complete Storage Ring**: Removed arc gaps in `updateAboutStorageCard()` so the multicolor storage pool ring forms a complete closed circle.
- **Side Brightness & Volume OSD**: Positioned brightness OSD on the left (next to Previous) and volume OSD on the right (next to Next) with `48dp` notch-safe margins.

## v1.20.26
- **About Tab Video Storage Pool Card**: Added a multicolor glowing glass ring, total video size, device storage progress bar, and folder legend pills in the **About** tab.

## v1.20.25
- **Restored OTA Release & Updated Repo URL**: Updated `OTA_URL` and `GITHUB_REPO` to `sauravultra98/Ultra-Player` and republished the `latest` GitHub release.

## v1.20.24
- **Fixed Bottom Multi-Select Bar Position**: Constrained `multiSelectBar` with `ConstraintLayout.LayoutParams` (`bottomToTop = b.bottomNavContainer.id`) so it sits cleanly at the bottom right above the floating navigation bar.

## v1.20.23
- **Ultra Player Branding**: Updated remaining `UltraMx` references in `activity_main.xml` (header, profile, About card) and `README.md` to **Ultra Player**.
- **Centered Vertical Sound/Brightness OSD**: Centered `osdVerticalCard` on screen when adjusting volume or brightness.
- **Swipe Seek Progress Bar Styling**: Applied `ThemeEngine.createProgressDrawable` to `osdCenterProgress` so horizontal swipe-seek progress matches all other progress bars.
- **Bottom-Only Multi-Select Bar**: Removed the top `Actions` popup when selecting videos so multi-select actions appear exclusively in the bottom bar.

## v1.20.22
- **Rebranded to Ultra Player + New Icon**: Renamed app to **Ultra Player** across UI/strings/docs and redesigned the launcher icon (`ic_launcher_background.xml` & `ic_launcher_foreground.xml`).
- **Notch-Safe Vertical OSD**: Moved brightness/volume vertical OSD pills `48dp` inward from screen edges to clear display notches/cutouts.
- **Bottom Multi-Select Action Bar**: Added a frosted bottom action bar (`Move`, `Copy`, `Delete`, `All`, `Clear`) when videos are selected.
- **Contour Glow on Click**: Added primary-colored shadow contour glow & elevation pulse on press in `ThemeEngine.attachSpringTouch`.

## v1.20.21
- **Vertical Side Brightness & Volume OSD**: Redesigned `osdVerticalCard` into a vertical side pill (left side for brightness, right side for volume) with a vertical progress bar styled identically to the saturation/color progress bars.

## v1.20.20
- **Bottom Bar Roundness up to 80dp**: Extended **Bottom Bar Roundness** slider range to `0–80 dp`.
- **MP4/fMP4 Edit-List Seek Fix**: Added `FLAG_WORKAROUND_IGNORE_EDIT_LISTS` for `Mp4Extractor` and `FragmentedMp4Extractor` in `PlayerHolder` to fix videos that snap back to `0` when seeking.

## v1.20.19
- **Bottom Bar Roundness Slider**: Added **Bottom Bar Roundness** (`0–36 dp`) slider under the **Themes** tab to customize the homepage bottom navigation bar corner radius.
- **ColorOS 17 Theme Refinement**: Enhanced `COLOROS_17_FLUID` ambient tint, glass surface alpha, and luminous border contrast across cards, bars, and dialogs.

## v1.20.18
- **Seek Reset Fix**: Enabled `setConstantBitrateSeekingAlwaysEnabled(true)` on `DefaultExtractorsFactory` and `SeekParameters.CLOSEST_SYNC` on `ExoPlayer` so seeking or switching decoders on unindexed/large videos does not reset playback position to `0`.

## v1.20.17
- **Popup Frost Preview & Alpha/Blur Sliders**: Added a live **Popup Frost Preview** card in the **Themes** tab alongside **Popup Frost Alpha / Opacity**, **Popup Menu Blur**, and **Player UI Opacity** sliders.
- **Dark Mode Popup Tint Fix**: Replaced slate-blue dark mode popup colors (`#1E293B` / `#141B29`) with neutral dark (`#18181B` / `#101012`) in `ThemeEngine.frostedGradientDrawable`.

## v1.20.16
- **60 FPS Temporal Frame-Blending**: Added real-time OpenGL temporal frame-blending (`uFrameAlpha` + `GL_BLEND`) to `VideoGlSurfaceView` when **60 FPS** is enabled, smoothing 24fps/30fps offline videos at 60Hz.

## v1.20.15
- **Player UI & Popup Blur/Opacity Sliders**: Added **Player UI Opacity**, **Popup Menu Opacity**, and **Popup Menu Blur** progress bar sliders under the **Themes** tab, wired to player controls, OSD cards, player sheets, and styled dialogs.

## v1.20.14
- **HW Button Accent**: Matched `HW` (`btnDecoder`) accent color to `palette.primary` for consistency with `btnFilters`.
- **Retained Zoom & Decoder**: Preserved screen size/zoom (`130%` etc.) and `HW`/`SW`/`HW+` selection across all videos.
- **Popup Blur & Corners**: Increased player UI popup frosted blur opacity by ~50% for better readability, and added blur-behind with rounded corners and `clipToOutline` on video screen popups/sheets.
- **Multi-Select Video Actions**: Added **Select All**, **Move Selected**, **Copy Selected**, and **Delete Selected** actions in the video list selection menu.

## v1.20.13
- **Fixed 8h+ Video Duration, Thumbnail & Played Progress:** Probed `MediaMetadataRetriever` metadata even when `MediaStore.Video.Media` reports `0ms` duration so 8+ hour videos show exact duration, thumbnail, and played progress bar.
- **Fixed Search on Folders Tab:** Searching from the Folders tab now searches across all videos and hides `swipeRefresh` when `No Videos Found` is displayed.
- **Unified Player Accent & Font:** Applied `palette.primary` to `seekBar.thumbTintList` and `ThemeEngine.applyFontRecursively` to the full `playerRoot`.

## v1.20.12
- **Fixed Top Bar Clipping & Uniform `HW` Pill Size:** Added `clipChildren=false`, `clipToPadding=false`, `20dp` edge padding on `playerTopBar`, and removed `1.15x` icon-pack scaling on circular pill buttons so all top-bar and transport circles match `btnDecoder` cleanly without clipping.
- **Material 3 Solid Surfaces (No Blur):** `ThemeEngine.applyCardSurface` and `PlayerActivity` `RenderEffect` blur now apply frosted glass blur only when **ColorOS 17 Fluid** is selected, keeping **Material 3** solid and clean.
- **8h+ Video Duration, Thumbnail & Completion Progress:** Added `MediaMetadataRetriever` metadata probing (`probeVideoMeta`) and positive hash IDs in `MediaScanner` so 8+ hour direct-scanned videos display duration, thumbnail, and watched progress bars.
- **Long-Press Multi-Video Selection & Batch Delete:** Long-pressing any video in the list or inside a folder enters multi-selection mode with visual highlight and a header **Delete (N)** action.

## v1.20.11
- **Frost-Blue Glass Pills & Stronger Blur:** Added cool frost-blue gradient tint (`#F2F7FF` → `#E0ECFF` Light / `#1E293B` → `#141B29` Dark) across `frostedGradientDrawable`, player bars, circular icon pills, and `Options` pill, with `36f` `RenderEffect` backdrop blur behind open popups.
- **Circular `HW` Pill & Prominent Toolbar Padding:** Made `btnDecoder` a `36dp × 36dp` circle matching all other top-bar icons, increased `playerTopBar` edge padding (`18dp`) and inter-button spacing (`8–10dp`) so buttons never clip near rounded corners.

## v1.20.10
- **Enhanced Light Mode Frosted Blur & Bold Popup Text:** Tuned `frostedGradientDrawable` translucency (`190/168`) for visible backdrop blur in Light & Dark modes, and applied bold typography across player popups.
- **Identical Circular Glass Pills & Active-Only Accent:** Standardized all 4 center transport buttons to `48dp` circles and top bar buttons to `36dp` circles with `8dp` spacing, using accent color only when Filters or Subtitles are active.
- **Ongoing Downloads & >5h Videos + Progress Bar Thickness:** Included `MediaStore.setIncludePending` and direct `Downloads`/`Movies` directory scan in `MediaScanner.scanLibrary`, and applied `setLayerHeight` inside `ThemeEngine.createProgressDrawable` so Themes thickness changes immediately reflect in the player seekbar.

## v1.20.9
- **Unified Frosted Glass Blur Across Player, List, Folders, About & Dialogs:** Added `ThemeEngine.frostedGradientDrawable` with balanced 2-stop Light/Dark frosted gradients, `surfaceGlass` contrast tuning (`218` Light / `206` Dark), and Android 12+ GPU `RenderEffect` backdrop blur behind open player popups so text is crisp over any video frame.
- **Concept-Matched Circular Glass Icon Pills:** Added `36dp` circular frosted glass pills behind `btnBack`, `btnFilters`, `btnAudio`, `btnSubtitles`, and `btnPip`, alongside `btnPrevVideo`/`btnRew10`/`btnFwd10`/`btnNextVideo` and a frosted `Options` pill matching the concept UI.

## v1.20.8
- **True Translucent Frosted Glass & Larger Player Popups:** Reduced `surfaceGlass` opacity (`165` Light / `178` Dark) for genuine frosted glass translucency instead of opaque white, enlarged `filterStudioSheet` / `playerToolsSheet` (`460dp`) and `playerSelectorSheet` (`420dp`) by ~35% so all titles and preset chips fit without clipping, and themed `tvToolsTitle`, `tvFilterTitle`, `filterPageIndicator`, and preset chips with `palette.textPrimary`.

## v1.20.7
- **Player Light/Dark Glass UI & Concept Buttons:** Applied `palette.surfaceGlass` and `palette.strokeColor` to `playerTopBar`, `playerBottomBar`, `osdVerticalCard`, `osdCenterCard`, `btnUnlockCorner`, and all player sheets (`playerToolsSheet`, `filterStudioSheet`, `playerSelectorSheet`), plus circular frosted glass pills behind `btnPrevVideo`, `btnRew10`, `btnFwd10`, `btnNextVideo` and white icon on `btnPlayPause` matching the concept UI.

## v1.20.6
- **Fixed Player Dialog & Sheet Light/Dark Text Contrast:** Replaced all hardcoded `Color.WHITE` labels, titles, close buttons, RadioButtons, EQ chips, and Options grid buttons with `palette.textPrimary` / `palette.strokeColor` so Light Mode dialogs and sheets are crisp and readable.
- **Fixed B-Frame FPS Miscalculation:** Sorted `MediaExtractor` presentation timestamps (`sampleTime`) in `MediaScanner.loadVideoFps` so B-frame reordering no longer produces wrong FPS values on the video list.
- **60 FPS Frame Rate Strategy:** Updated `apply60FpsMode` to set `VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF` on `ExoPlayer` alongside 60Hz display refresh rate and `Surface.setFrameRate(60f)`.

## v1.20.5
- **Refined Material 3 Dark & Light Theme:** Updated Material 3 neutral charcoal Dark (`#121214` / `#1C1C1F` / `#26262A`) and crisp Light (`#F5F5F7` / `#FFFFFF` / `#EEEEF2`) surfaces and subtle borders across all cards, dialogs, and player UI to match the design system.

## v1.19.0
- **8–10 Hour Long Video Detection:** Added `File.length()` fallback and `MediaStore.Files` video-extension scan in `MediaScanner.scanLibrary` so very long/large MKV/MP4/TS videos are always detected.
- **Portrait Video Auto-Orientation:** `PlayerActivity.onVideoSizeChanged` now automatically switches to `SCREEN_ORIENTATION_SENSOR_PORTRAIT` for portrait videos (`height > width`) and landscape for landscape videos.
- **High-Size Video FPS Detection:** Fixed `MediaScanner.loadVideoFps` to read both `Int` and `Float` `KEY_FRAME_RATE`, plus `MediaExtractor` sample-timestamp delta and `MediaMetadataRetriever` fallbacks.
- **ColorOS 17 Dark & Light Glass UI Refinement:** Refined Dark (`#0D1017` / `#181D26` / `#2CFFFFFF`) and Light (`#F4F6FA` / `#FFFFFF` / `#220F172A`) glass palettes in `ThemeEngine` and applied them across `PlayerActivity` top/bottom bars, sheets, dialogs, and menu icons.
- **60 FPS Playback Toggle:** Added **60 FPS: ON/OFF** inside Player Options (`apply60FpsMode`) to request 60Hz display refresh rate, `Surface.setFrameRate(60f)`, and continuous GL render pacing.

## v1.18.0
- **Bluetooth Earbuds & OnePlus Buds Support (MediaSession + In-Ear Detection + Gestures):** Added an active Media3 `MediaSession` in `PlayerHolder`, `ACTION_AUDIO_BECOMING_NOISY` receiver, and `onKeyDown` media key handling in `PlayerActivity` so taking off earbuds pauses video playback and bud gestures (Play/Pause, Next Video, Previous Video, Fast-Forward/Rewind) control video playback directly.

## v1.17.4
- **Fixed GL Surface Resume Freeze (`preserveEGLContextOnPause = false`):** Disabled `preserveEGLContextOnPause` in `VideoGlSurfaceView` and added an `onSurfaceChanged` fallback so `onSurfaceReady` always fires after `surfaceDestroyed` -> `onResume()` when GPU color/saturation filters are active (`useGl=true`).

## v1.17.3
- **Full ExoPlayer Rebuild on Resume + Playback Log Recorder:** `rebindPlayerAfterBackground` now calls `PlayerHolder.rebuildPlayer` to tear down and recreate `ExoPlayer` + decoders cleanly after `onStop()` -> `onResume()`, and added `PlaybackLogger` (accessible under **Player Options → Playback Logs** with Copy & Clear) to record lifecycle, surface, decoder, and frame-render events.

## v1.17.2
- **Root Fix for Minimize / App-Switch Video Freeze:** When returning from background (`onStop` -> `onResume`), `PlayerActivity` now cleanly stops `ExoPlayer`, clears and re-attaches the live `TextureView` / GL `Surface`, and re-prepares the media item at the exact saved position (`rebindPlayerAfterBackground`) so hardware `MediaCodec` decoders never stay stuck on an abandoned background buffer.

## v1.17.1
- **Fixed Minimize / App-Switch Video Frame Freeze:** Replaced `SurfaceView` with `TextureView` (`PlayerHolder.attachTextureView`), enabled `preserveEGLContextOnPause` on `VideoGlSurfaceView`, and added a resume frame-sync (`seekTo(currentPosition)`) in `PlayerActivity.onResume` so video continues smoothly instead of freezing while audio plays.

## v1.17.0
- **Retain Video Zoom & Aspect Selection:** Selected zoom scale and aspect ratio (`Fit`, `Fill`, `Stretch`, `16:9`, `4:3`, `Original`) are now saved and restored across videos.
- **Player Top Bar Back Arrow & Color Toggle:** Restored the back arrow button (`btnBack`) in the player top bar, hid the side floating Color toggle (`btnFloatColor`), and moved the Color/Saturation icon next to `HW+/HW/SW`.
- **Fixed Minimize/Resume Video Freeze:** Re-binds `SurfaceHolder` and re-syncs the render surface in `onResume` so video no longer freezes with audio-only playback after minimizing and reopening.
- **Subtitle Up/Down Position & Move Screen Lock:** Added a **Subtitle Position (Up / Down)** slider in the Subtitle popup and a **Move Screen: ON/OFF** toggle in Player Options.
- **MX Player Pro Swipe-Seek Progress & Brightness Gesture Fix:** Added a live horizontal progress bar to the center seek OSD and bottom bar during horizontal swipe-seek, tightened touch slop/margins, and fixed brightness gesture start fallback.
- **UI & OTA Polish:** White text on OTA Download button, live progress bar dialog for Copy/Move, 30% taller homepage header & bottom bar across all tabs, custom profile photo in the About bottom bar icon, and a 3-version Changelog card inside the About tab.

## v1.16.0
- **Move & Copy Videos Between Folders:** Added **Copy to Folder** and **Move to Folder** actions to the video context menu, allowing you to transfer videos into any existing folder or create a new folder in `Movies/` with full Android 10+ Scoped Storage (`MediaStore` + `createDeleteRequest`) and legacy Android 8–9 support.

## v1.15.0
- **True Display Size / Element DPI Scaling (OS-Level):** Added **Display Size / Element DPI (`50%–130%`)** alongside **Font Size Scale (`30%–130%`)**, scaling `Configuration.densityDpi` across `MainActivity`, `SettingsActivity`, and `PlayerActivity` so icons, cards, buttons, padding, and bars shrink or grow just like Android's Display Size setting.

## v1.14.0
- **Homepage Folder Columns (1 / 2 / 3) with Live Preview:** Promoted **Homepage Folder Columns (`1 Column`, `2 Columns`, `3 Columns`)** in the **Themes** tab with a live 1/2/3-column folder preview and `RecyclerView` pool clearing so switching between list and 2/3-column folder grids applies cleanly.

## v1.13.0
- **UltraMx Header Pill:** Styled the `UltraMx` title badge in the homepage header as a matching rounded pill alongside the Search pill.
- **Fixed Folder Back Navigation:** Pressing or swiping Back from inside a folder (or any non-home tab) now returns cleanly to the app homepage (`Tab.FOLDERS`) instead of closing the app.
- **100% Volume Cap & Compact Popups:** Capped player volume swipe & dialog slider to `0–100%` (instead of `200%`) and made all centered player popups (`playerSelectorSheet`, `playerToolsSheet`, `filterStudioSheet`) more compact.
- **Minimum DPI Scale Lowered to 30%:** Updated the Application DPI Scale slider and `attachBaseContext` bounds to `30%–130%` (`0.30f–1.35f`).

## v1.12.0
- **Subtitles Off Until Manually Enabled:** Subtitles are now disabled by default (`subtitlesEnabledByUser = false`) and stay disabled when switching between `HW+`, `HW`, and `SW` decoders until you manually enable a track or load an external `.srt`/`.vtt`.
- **Android Swipe-Back Navigation Everywhere:** Removed top-left back arrow buttons (`btnBackToFolders`, `btnSettingsBack`, `btnBack`) across Home, Settings, and Player in favor of standard Android swipe-back gestures.
- **Radio-Button Frosted Popups (Matching Color Saturation):** `HW+/HW/SW` Decoder, Audio & Equalizer, and Subtitles now open in a compact centered dark-frosted floating popup (`playerSelectorSheet`) with `RadioButton` selection matching the Color Saturation popup style.

## v1.11.0
- **Player Bar Height & Width Sliders:** Added **Player Title Bar Height (`56–120dp`)** and **Player Bottom Bar Height (`56–120dp`)** SeekBar sliders alongside Width sliders in both the Themes tab and Settings.
- **Crisp Themed SeekBar Sliders + DPI Progress Slider:** Fixed SeekBar track/thumb alignment with `ThemeEngine.styleThemedSeekBar` (centered track + circular white-bordered thumb) and replaced fixed DPI chips with a smooth `80%–130%` SeekBar slider.
- **Fixed Saturation Icon Cropping:** Added `fitCenter` scaling and container padding on `btnFloatColor` & `btnFilters` so the floating Display Color/Saturation icon never crops.
- **Auto-Show Update Notification on Launch:** `MainActivity` now automatically displays `OtaBottomSheet` on app launch when a newer GitHub Release is available without requiring manual check.
- **Rotate Screen Under Options:** Confirmed and polished `Rotate Screen` inside the player Options tools sheet.

## v1.10.0
- **Removed Floating Auto-Rotate Icon from Player UI:** Hid `btnFloatRotate` from the player overlay so only the Display Color floating button remains (screen rotation remains available inside the Options tools sheet).
- **Fixed Play/Pause Icon Cropping:** Added `scaleType="fitCenter"`, `18dp` padding, and `clipChildren="false"` on `centerControls` / `btnPlayPause` (plus `fitCenter` on `fabResumePlay`), and prevented icon-pack scaling from clipping the play/pause button.
- **Full SettingsActivity Sync:** Added Pitch Black on System Dark, App Icon Pack selector, Bottom Bar Surface selector, Dual-Tone/Bottom Bar Blur & Liquid sliders, and Progress/Title/SeekBar SeekBar sliders to `SettingsActivity` as well.

## v1.9.0
- **Icon Badge Shapes & Global Icon Packs:** Folder icon badges now support `Square` (`4dp`), `Squircle` (`14dp`), and `Round` (`circle`) shapes, plus global **Icon Packs** (`Material`, `Plumpy`, `PUI`, `Outlined`) applied across the app.
- **Card-Based Themes Tab with Per-Section Previews:** Reorganized the Themes tab into 5 clean cards (**Theme & Colors**, **Folder & Icon Style**, **Dual-Tone Header & Bottom Bar**, **Video Card & Player Bars**, **Typography & DPI**), each with its own live preview.
- **Pitch Black on System Dark + Dual-Tone & Bottom Bar Intensities:** Added **Pitch Black when System Dark** toggle, theme-reactive **Dual-Tone Header**, SeekBar sliders for **Blur Intensity** & **Liquid Intensity** on both Dual-Tone Header and Bottom Bar, and **Solid / Glass / Neuromorph** surface selection for the Bottom Bar.
- **Interactive Sliders & Title Bar Width:** Added SeekBar sliders for **Progress Bar Thickness**, **Player Title Bar Width**, and **Player Seek Bar Width**.
- **Folder Hide / Unhide & Delete:** Long-press any homepage folder to **Hide / Unhide** or **Delete** its videos, with a **Show Hidden Folders** toggle in the top menu.
- **Cleaner Video Rows & Retained Player State:** Removed the heart icon from video rows so full titles and metadata are readable, and retained last-played **Brightness** and **Audio Volume/Boost** across videos.

## v1.8.0
- **In-App Themes Tab (Bottom Tabs Always Visible):** Clicking the **Themes** bottom tab now opens the full live Theme & Layout studio right inside `MainActivity` with the bottom navigation bar remaining visible.
- **Compact Dual Preview (Homepage Folder + Video Card):** Added a smaller, compact live preview showing both a Homepage Folder Card and an Inside-Folder Video Card + Progress Bar in both the Themes tab and Settings.
- **Glass-Like Profile Outline:** Changed the circular profile avatar's `2dp` border from the accent color to a subtle frosted translucent white glass ring.
- **Fixed Folder Shapes & Immediate Rebinding:** Fixed `FolderAdapter` and `VideoAdapter` style-signature tracking so `Square` (`2dp`), `Squircle` (`18dp`), and `Round` (`36dp`) shapes, surfaces, borders, and column changes rebind immediately.
- **Fixed Homepage Folder Sorting:** `MediaScanner.scanLibrary` now sorts homepage folders by `SortOrder` (`Newest`, `Oldest`, `Name A–Z`, `Name Z–A`, `Size`, `Duration`) instead of always sorting by date.

## v1.7.0
- **Homepage-Only Folder Shape & Surface:** Folder shape (`Squircle` / `Round` / `Square`), surface (`Solid` / `Glass` / `Neumorph`), border toggle, and `Colorful` palette now apply exclusively to homepage folder cards, keeping inside-folder video lists clean.
- **Crisp 2dp Circular Profile Border:** Fixed red accent corner bleed on custom gallery profile photos by rendering a clean `2dp` circular border in the foreground overlay with zero background fill.
- **Themes Bottom Tab & Independent Column Controls:** Replaced the 3rd bottom tab (`Streams`) with a direct **Themes** tab (with Network Streams moved into the top header menu) and separated **Homepage Folder Columns** from **Video List/Grid Columns**.

## v1.6.0
- **Dedicated Theming Tab & Live Preview:** Separated all theming controls into a dedicated **Theming** tab in Settings (`Theming` | `Playback & OTA`) with a live Folder & Progress Bar Preview card.
- **Seamless Status Bar Header:** Dual-Tone Header Card now bleeds edge-to-edge into the status bar with aligned 16dp content padding.
- **Pure Black AMOLED, Custom Colors & Colorful Mode:** Added **Pure Black (AMOLED)** brightness mode, full **Custom Accent Color** picker, and **Colorful** theme mode giving every homepage folder a unique color and Material icon.
- **Folder Shape, Surface & Columns:** Customize folder/video cards with **Squircle / Round / Square** shapes, **Solid / Glass / Neuromorph** surfaces, border toggle, and **1 / 2 / 3 column** layouts for both folders and videos.
- **Bottom Bar, Progress Bar, Font & DPI:** Toggle between **Floating Pill** and **Bottom Edge** navigation bars (with frosted blur toggle), customize global progress thickness & player seek width, and set **App Font** and **Display DPI Scale**.
- **Circular Profile Avatar & Cropper:** Added interactive zoom/pan cropper when picking gallery profile photos and circular outline clipping with border on the homepage.
- **Player Bars:** Increased player top & bottom bar heights by 40% (`94dp`) and widened player seekbar (`88%` default, configurable up to `100%`).

## v1.5.0
- Aligned `UltraMx` header padding flush with the filter chips and list cards, and moved the User Profile avatar to the top-right corner of the home header.
- Added a **4th Bottom Tab (`About`)** with a User Profile section (customizable display name, 5 Material avatar icons, or Gallery photo picker) synced directly to the home top-right avatar, plus quick Settings & OTA access.
- Applied the Dual-Tone Header color seamlessly to the Android status bar (`statusBarColor` + adaptive status bar icons).
- Increased player top and bottom bar heights by 30% (`68dp`) and widened the player seekbar by 50% (`375dp`).

## v1.4.0
- Compact flush player bars, compact centered color popup, keyframe thumbnails, KMPlayer filter chips, and profile/search header.

## v1.3.0
- Unified all popups/dialogs under `ThemeEngine.showStyledDialog`, restored bottom tabs, added MX View/Sort/Fields sheet, and enabled decoder fallback & constant-bitrate seeking.
