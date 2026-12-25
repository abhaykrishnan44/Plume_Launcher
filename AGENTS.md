# Agent instructions

Before changing a theme, a Home component, or shared TV UI:

1. Read `design/DESIGN-SYSTEM.md` for mandatory constraints and recommended standards.
2. Read `design/COMPONENTS.md` for existing component capabilities and limitations.

Keep runtime theme JSON at `app/src/main/assets/themes/<theme-id>/theme.json`. For a new theme, also follow the blueprint workflow in `design/DESIGN-SYSTEM.md`. Do not document proposals as existing capabilities; update `design/COMPONENTS.md` when a component capability changes.

## Fork-specific rules (`abhaykrishnan44/Plume_Launcher`)

- **Zero dependencies:** Keep `app/build.gradle.kts` dependency-free (Android framework Views only) to preserve minimal RAM and APK size.
- **Updater (`REPO`):** `MainActivity.REPO` and `PACK_URL` point to `abhaykrishnan44/Plume_Launcher`; `UpdateFlow.kt` resolves `.apk` release assets (`Plume.apk` preferred, or first `.apk` asset) from `https://api.github.com/repos/$REPO/releases/latest`.
- **Home & overlay actions (`HomeOverride` / `AppRowOverlay` / `MainActivity`):**
  - `dev.plume.RECENT_OVERLAY` / `dev.plume.CLOSE_OVERLAY`: toggle/close the floating themed app row (`AppRowOverlay`).
  - `dev.plume.HOME_PRESS`: handled in-place by `HomeOverride` + `MainActivity.handleInPlaceHome()` so a single Home press on Plume Home toggles All Apps, and Home inside All Apps / Settings / Switcher returns to Plume Home.
  - `dev.plume.FORCE_CLOSED` (`extra "pkg"`): marks an externally force-closed app forgotten (`r_<pkg>`) and drops its preview.
  - `HomeOverride` gates physical `KEYCODE_BACK` from `"JIO BLE Remote"` devices so short releases dispatch `GLOBAL_ACTION_BACK` while `>= 500ms` holds let the root key remapper force-stop the foreground app cleanly.
- **Switcher force-stop (`RecentApps`):** `forget()` / `clearAll()` invoke `su -c "am force-stop ..."` off the UI thread (with `ActivityManager.killBackgroundProcesses` fallback), and `open()` filters out `ApplicationInfo.FLAG_STOPPED` packages.
- **Aerial Views & Wi-Fi panel:** `WallpaperLoad` caches remote video thumbnails in `filesDir/video-thumbs/*.webp` (`240×135`, `RGB_565`, WebP quality `45`, no re-fetch once cached) and permanently hides scenes with `> 5` failures via `vthumb_meta` prefs (`availableVideoScenes()`). Top-bar Wi-Fi uses `Settings.Panel.ACTION_WIFI` before falling back to `Settings.ACTION_WIFI_SETTINGS`.
- **Build & verify:** Run `./gradlew testDebugUnitTest assembleRelease`. Without `keystore.properties`, release builds sign with the local debug key.
