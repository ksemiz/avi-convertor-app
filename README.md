# NeLazım? / MediaKnife — Medya İsviçre Çakısı (Android 7.0+ & Honor 90)

Native Kotlin + Jetpack Compose Android application (**NeLazım?** in Turkish / **MediaKnife** in English) featuring a professional tool-list home dashboard, custom Swiss-Army logo, SaveFrom-style **Link Video & Image Downloader**, batch `.avi` → `.mp4` conversion, and `.mp4` → `.mp3` audio extraction with background service support.

## Key Features

- **WhatsApp Sound Sticker Creator (`WhatsApp Sesli Sticker`)**:
  - Dedicated creation tab where users select both a **video** and an **audio** file (with start-time trimming & audio preview).
  - Enforces official WhatsApp Sound Sticker limits: **512×512 (1:1)** square framing (`Fill & Crop`, `Blur Background`, or `Fit Black Bars`), **0.5s – 5.0s** duration hard cap, automatic short-video looping, and **H.264 + AAC** encoding saved directly to Gallery for WhatsApp's **Create Sticker** picker, plus one-tap **Open WhatsApp** & **Share**.
- **Link Video & Image Downloader (`Linkten Video & Resim İndir`)**:
  - SaveFrom-style link analyzer supporting **YouTube, Instagram, TikTok, X (Twitter), Pinterest, Reddit, Facebook, Vimeo, Dailymotion, Twitch, SoundCloud**, direct media links (`.mp4`, `.jpg`, `.png`, `.webp`, `.gif`, `.m3u8`, `.mp3`), and web pages (`og:video`, `og:image`).
  - Quality selection (HD video+audio merge via FFmpegKit, MP3/M4A audio extraction, batch multi-image download, HD cover thumbnail), clipboard detection, Share-to-App (`text/plain`), and one-tap **To MP3** shortcut.
- **MP4 to MP3 Audio Extraction (`MP4 → MP3`)**:
  - Built-in **FFmpegKit `full-gpl`** with `libmp3lame` support.
  - Lossless instant stream copy when the video already contains an MP3 audio track; otherwise encodes to MP3 at **320 kbps** (High), **192 kbps** (Balanced), or **128 kbps** (Compact).
  - Automatically detects shared `.mp4` / `.mkv` / `.mov` / `.webm` vs `.avi` files when shared into the app, and saves MP3 files directly to **Music/AVI2MP4** (or **Download/AVI2MP4**).
- **Turkish & English Localization (`TR` / `EN`)**:
  - Automatic system language detection (`Türkçe` / `English`) plus instant one-tap in-app language switching across UI and notifications.
- **Clean Main Menu & Simplified Settings**:
  - Dedicated **Main Menu (`Ana Menü` / `Convert`)** and **Settings (`Ayarlar`)** navigation.
  - Simple everyday settings (**Language**, **Save Folder**, **Automatic Updates**) up front, with codec & quality controls tucked inside an optional expandable **Advanced Settings (`Gelişmiş Ayarlar`)** section.
- **Instant Push Notifications (Firebase Cloud Messaging / FCM)**:
  - Subscribes every device automatically to the `all_users` topic (`AppFirebaseMessagingService` + `PushNotificationManager`).
  - High-priority data messages wake dormant devices within seconds—even if the app hasn't been opened for days—to display localized announcements or immediately trigger `GitHubUpdateManager` checks.
  - Send instant pushes directly from the workspace with `.\scripts\send-push.ps1` (zero external dependencies; runs on JDK via `scripts/SendFcmPush.java`).
- **Version Telemetry & User Stats (`Firebase Analytics` + `Firestore`)**:
  - Logs anonymous version properties (`app_version_name`, `app_version_code`, `app_language`) to Firebase Analytics and sends a 12-hour anonymous heartbeat to Firestore `app_installations` (`VersionTelemetryManager`).
  - Query live per-version device counts directly from the workspace with `.\scripts\user-stats.ps1` (`scripts/UserStats.java`).
- **GitHub Auto-Update & Push Notification**:
  - Checks `ksemiz/avi-convertor-app` (`version.json`, GitHub Releases, and repo `.apk` files) on startup and every 2 hours in the background via HTTPS-only trusted GitHub hosts.
  - Sends a high-priority notification with localized release notes whenever a new version is pushed to GitHub, verifies the downloaded APK's **SHA-256** checksum and package signature, and launches Android's standard user-confirmed update flow.
- **Digital Release Signing & Security Hardening**:
  - Signed with a **4096-bit RSA** release certificate using **APK Signature Scheme v3 key rotation** (`SigningCertificateLineage`) from the v1.1.0 signing key so existing users on Android 9+ update in-place seamlessly.
  - Enforces HTTPS-only traffic (`network_security_config.xml`), disables backup (`allowBackup="false"`), and avoids silent-install permissions/flags to minimize Play Protect false-positive warnings.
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
