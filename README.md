<p align="center">
  <img src=".github/readme/readme-plume-icon.png" alt="Plume logo" width="112">
</p>

<h1 align="center">Plume Launcher (Fork)</h1>

<p align="center">
  <strong>A calm, ad-free home screen for Android TV and Google TV — customized fork by <a href="https://github.com/abhaykrishnan44">@abhaykrishnan44</a>.</strong>
</p>

<p align="center">
  <strong>Forked from <a href="https://github.com/aradhyas8/Plume_Launcher">aradhyas8/Plume_Launcher</a></strong> ·
  <a href="https://github.com/abhaykrishnan44/Plume_Launcher/releases"><strong>Fork Releases</strong></a> ·
  <a href="https://plumelauncher.xyz/">Upstream Website</a> ·
  <a href="https://plumelauncher.xyz/setup/">Setup guide</a> ·
  <a href="https://plumelauncher.xyz/using-plume/">User guide</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84">
  <img alt="No dependencies" src="https://img.shields.io/badge/Dependencies-None%20(Framework%20Views)-blue">
  <a href="LICENSE"><img alt="GPL-3.0 License" src="https://img.shields.io/github/license/abhaykrishnan44/Plume_Launcher"></a>
</p>

<p align="center">
  <a href="https://github.com/aradhyas8/Plume_Launcher"><img src=".github/readme/home-dunes-dark-frosted.webp" alt="Plume home screen with Sossusvlei Dunes wallpaper, dark theme and frosted glass tiles" width="100%"></a>
</p>

<p align="center"><em>Sossusvlei Dunes · Dark theme · Frosted glass</em></p>

> [!NOTE]
> This is a customized personal fork of **[aradhyas8/Plume_Launcher](https://github.com/aradhyas8/Plume_Launcher)** tailored for rooted Android TV / JioSTB setups (with local remote-button / switcher / Aerial Views enhancements and in-app updates pointed at `abhaykrishnan44/Plume_Launcher`). For official upstream builds, documentation, and general support, see the upstream repository.

Plume keeps the useful parts of TV — your apps and Continue Watching — without sponsored rows, accounts, or tracking.

## Features

- **Glass design.** Tiles, cards, and settings in Clear, Frosted, or solid finishes. The selected tile rises, and text and icons adapt to any wallpaper.
- **Wallpapers and screensavers.** 250+ Apple, Amazon, and NASA scenes for wallpaper or screensaver, Bing's daily photo, your own photos or video, and a Gallery screensaver. Scenes download only when chosen.
- **Continue Watching.** Watch Next plus app channels such as Stremio and Nuvio, shown mixed, by title, or per channel.
- **Cue and Recent apps.** Music, timers, alerts, rain, live scores, and optional alerts over other apps, plus up to 12 recent apps with optional previews on Android 11+.
- **Apps, your way.** Three tile sizes, monochrome, colour, or banner styles, icon packs, custom pictures, reorder/hide/sort, and PIN lock.
- **Home and remote.** Home button support where available, remappable keys, HDMI inputs from the top bar, and hold Home for Recent apps / App switcher.
- **Small and self-updating.** Under 1 MB, zero third-party libraries, and in-app updates pointed at [`abhaykrishnan44/Plume_Launcher` Releases](https://github.com/abhaykrishnan44/Plume_Launcher/releases).

## Fork changes (vs. upstream)

- **Floating App Row Overlay (`AppRowOverlay`):** Broadcasts `dev.plume.RECENT_OVERLAY` / `dev.plume.CLOSE_OVERLAY` to show your themed Plume Home app row (dark dock, matching style/labels/focus zoom) over other apps; Up opens Plume Home, Down/Home/Back hides.
- **Home navigation & Home row:** Single-press Home while on Plume Home toggles **All apps**, pressing Home inside All apps / Settings / Switcher returns to Plume Home (`dev.plume.HOME_PRESS` and `onNewIntent`), Home app row wraps both directions, and the dock uses a rounded dark container with white labels.
- **Switcher & root force-stop (`RecentApps`):** Removes closed apps from memory using `su -c "am force-stop <pkg>"` on rooted devices (falling back to `killBackgroundProcesses`), filters out `FLAG_STOPPED` packages, syncs `dev.plume.FORCE_CLOSED` broadcasts from external key remappers, centers *Clear all*, and clears tasks when re-launching closed apps (fixes upstream `#330`).
- **Aerial Views previews & Automatic cycling:** Generates mid-video thumbnail previews for undownloaded Aerial Views via HTTP Range requests, caches them permanently as compressed `240×135` `RGB_565` WebP files, permanently hides scenes after more than 5 fetch failures, marks downloaded tiles with a top-right badge, includes all catalog sources (Apple, Amazon Fire TV, NASA) in Screensaver → Aerial Views, and adds **Automatic → Aerial Views** cycling (selectable downloaded videos, full-video or timed rotation).
- **Network panel & hardware integration:** Top-bar Wi-Fi button opens `Settings.Panel.ACTION_WIFI` (Android TV **Network and internet** panel) to bypass OEM settings interceptors; `HomeOverride` adds a hold-Back guard for the JIO BLE Remote; in-app updates check and install APK releases from `abhaykrishnan44/Plume_Launcher`.

## Install

Plume requires Android TV or Google TV on **Android 8.0 or newer**. Build from source or install an APK built from this fork with ADB:

- **USB or adb:** copy the release APK to a USB drive, or run `adb install -r app/build/outputs/apk/release/app-release.apk`.
- **Official upstream APKs & website docs:** available on [aradhyas8/Plume_Launcher Releases](https://github.com/aradhyas8/Plume_Launcher/releases) and [plumelauncher.xyz](https://plumelauncher.xyz/setup/).

Open Plume from your apps, allow **TV listings** for Continue Watching, then follow the [setup guide](https://plumelauncher.xyz/setup/) to configure Home. It covers Android 13+ restrictions, Xiaomi TV, Fire TV limits, and returning to the stock launcher.

Plume is not yet public on Google Play; testing is in progress and GitHub is the official download source.

> [!WARNING]
> **Keep the stock launcher enabled.** Disabling it can break setup screens, input switching, or startup. Use the Home app choice or Plume's Home button service instead. The Accessibility service covers the stock Home screen; it does not replace or remove it.

## Documentation

Detailed instructions live on the [Plume website](https://plumelauncher.xyz/).

| Topic | Guide |
|---|---|
| Install and Home button | [Setup guide](https://plumelauncher.xyz/setup/) |
| Apps, Continue Watching, remote keys, Recent apps | [Using Plume](https://plumelauncher.xyz/using-plume/) |
| Wallpapers and screensavers | [Wallpapers and screensavers](https://plumelauncher.xyz/wallpapers-and-screensavers/) |
| App icon packs | [Icon packs](https://plumelauncher.xyz/icon-packs/) |
| Move settings to another TV | [Backup and restore](https://plumelauncher.xyz/backup-and-restore/) |

## Privacy

Plume has no account, ads, or analytics and no server of its own. Settings, recent apps, and previews stay on the TV. Online requests support features in use, including GitHub release update checks against `abhaykrishnan44/Plume_Launcher`, Bing's daily wallpaper, optional Continue Watching posters, weather, Cue scores, and wallpaper/Aerial Views preview or video downloads; the upstream [privacy policy](https://plumelauncher.xyz/privacy.html) documents services, permissions, and on-device data.

## Contributing

Upstream Plume is maintained by [@aradhyas8](https://github.com/aradhyas8), with help from [contributors](https://github.com/aradhyas8/Plume_Launcher/graphs/contributors). For general Plume bug fixes, translations, or upstream feature proposals, please open issues or PRs on [aradhyas8/Plume_Launcher](https://github.com/aradhyas8/Plume_Launcher) after reading [CONTRIBUTING.md](CONTRIBUTING.md).

## Building from source

```sh
git clone https://github.com/abhaykrishnan44/Plume_Launcher.git
cd Plume_Launcher
./gradlew testDebugUnitTest assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. Without a `keystore.properties` file, release builds use your local debug key, which is fine for installing your own build.

## Credits

Original project by [@aradhyas8](https://github.com/aradhyas8); fork modifications by [@abhaykrishnan44](https://github.com/abhaykrishnan44). Full attribution for screensaver paintings, the wallpaper pack, Aerial Views/NASA scenes, app logos, icons, and the clock font is in [CREDITS.md](CREDITS.md).

## License

Copyright (C) 2026 aradhyas8  
Modified 2026 by abhaykrishnan44

Plume Launcher is free software, released under the [GNU General Public License v3.0](LICENSE). Any distributed version, modified or not, must also be released under GPL-3.0 with its full source code.
