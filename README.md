# AndroMotion v1.0.0 (Full Build)

- **Stack:** Kotlin `2.5.0`, AGP `9.2.1`, Gradle `9.4.1`, JDK `17`, Jetpack Compose BOM `2026.11.01`, `minSdk 24`, `targetSdk 36`, `compileSdk 37`.
- **Included & Complete:**
  - Dual **AMOLED Pure Black (`#000000`) & Pure White (`#FFFFFF`)** theme
  - `HomeScreen` (responsive 2-column grid, Duplicate/Delete menu, Quick Actions)
  - `PromptScreen` (unlimited input, reactive `Generate Full Prompt`, 4.0s shimmer, `Copy`/`Download`/`Share`, `Next`, `SegmentedStepBar`)
  - `ImportScreen` (Zip-Slip protected `.zip` extractor + individual file import + auto folders)
  - `StudioScreen` (live **OpenGL ES 3.0** preview, transport strip, Undo/Redo, Split/Effects/Text/Overlay/Audio/JSON dock)
  - `FileExplorerDrawer` (right-to-left Android Studio drawer with `Edit`/`Duplicate`/`Delete`)
  - `CodeFileEditorScreen` (line numbers, Auto-Save, Undo/Redo, shader error strip, image replace)
  - `DefaultShaders` (GLSL ES 3.0: Dissolve, Pullback Whip Blur, Whip Up, Flame Blast, Red Duotone, God-Rays, RGB Split, Vignette, Grain)
  - `IndicTextCache` (HarfBuzz `StaticLayout` Bengali/Devanagari GPU texture overlay)
  - `AudioAnalyzer` (hardware PCM vocal/bass envelope extractor)
  - `HwMp4Encoder` (Zero-copy `MediaCodec` Surface VBR `8/12/16 Mbps` `AVCProfileHigh` + `MediaMuxer` + thermal listener)
  - `ExportScreen` (progress ring, ETA, thermal chip, `Cancel`, `Save to Gallery`, `Share`)
  - `SettingsScreen` + `GitHubUpdater` + `UpdateBottomSheet` (SHA-256 verified APK install)
  - `.github/workflows/android-release.yml` (Debug + Release + `.sha256` + GitHub Release publish on `v*` tags)
- **Before publishing updates:** Set `DEFAULT_OWNER` and `DEFAULT_REPO` in `GitHubUpdater.kt`.
