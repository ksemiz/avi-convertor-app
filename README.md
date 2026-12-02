# AVI to MP4 Converter (Android 7.0+ & Honor 90)

Native Kotlin + Jetpack Compose Android application that converts single or batch `.avi` videos to universal `.mp4` files with background service support.

## Key Features

- **Turkish & English Localization (`TR` / `EN`)**:
  - Automatic system language detection (`Türkçe` / `English`) plus instant one-tap in-app language switching across UI and notifications.
- **Clean Main Menu & Simplified Settings**:
  - Dedicated **Main Menu (`Ana Menü` / `Convert`)** and **Settings (`Ayarlar`)** navigation.
  - Simple everyday settings (**Language**, **Save Folder**, **Automatic Updates**) up front, with codec & CRF controls tucked inside an optional expandable **Advanced Settings (`Gelişmiş Ayarlar`)** section.
- **GitHub Auto-Update & Push Notification**:
  - Checks `ksemiz/avi-convertor-app` (`version.json`, GitHub Releases, and repo `.apk` files) on startup and periodically in the background.
  - Sends a high-priority notification whenever a new version is pushed to GitHub, automatically downloads the new APK with progress updates, and triggers `PackageInstaller` self-installation.
- **Android Compatibility**: `minSdk = 24` (Android 7.0+, well above Android 5.5) and `targetSdk = 35` with 16 KB page-size alignment and `arm64-v8a` native libraries for **Honor 90** (MagicOS / Snapdragon 7 Gen 1).
- **Smart Mode (Default)**:
  - Inspects streams via `FFprobeKit`.
  - Performs **Lossless Fast Copy** (`-c:v copy` / `-c:a copy` with `aac_adtstoasc`) in seconds when codecs are already MP4-compatible (`H.264` / `HEVC` + `AAC` / `MP3`), automatically falling back to `libx264` + `AAC` if AVI packet timestamps require re-encoding.
  - Re-encodes legacy AVI codecs (`Xvid`, `DivX`, `MPEG-4 Part 2`, `MSMPEG4v3`, `MJPEG`, `AC3`, `PCM`, etc.) to `H.264 (yuv420p)` + `AAC` with `+faststart` and automatic even-dimension alignment (`trunc(iw/2)*2`) so every video plays smoothly in Honor 90 Gallery, WhatsApp, Telegram, and browsers.
- **Batch Queue & Background Service**:
  - Pick multiple `.avi` files at once or share `.avi` files directly to the app from Honor Files, Telegram, or WhatsApp.
  - Foreground service (`mediaProcessing` / `dataSync`) with live notification progress bar, encoding speed (`x`), cancel action, and partial wake lock so MagicOS does not interrupt conversions when the screen turns off.
- **Output & Quick Actions**:
  - Saves directly to **Movies/AVI2MP4** (visible immediately in Honor 90 Gallery) or **Download/AVI2MP4** using Scoped Storage (`MediaStore`).
  - One-tap **Play MP4** and **Share** actions on every completed file.

## Build Commands

```powershell
.\gradlew.bat assembleRelease testDebugUnitTest
```

Generated installable APK:
`app/build/outputs/apk/release/app-release.apk`
