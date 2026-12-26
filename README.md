# RAY AI

RAY AI is a local-first Android personal assistant being developed toward a permission-aware device assistant.

## Current milestone: 0.6.0

- Jetpack Compose Chat, Memory, Skills, and Settings.
- App-private conversation history and saved memories.
- Optional Qwen3-0.6B language model through LiteRT-LM for local chat and planning.
- Model download can wait for Wi-Fi or be explicitly switched to metered/mobile data after a size warning.
- DownloadManager pause reasons are shown in Settings (for example, waiting for Wi-Fi).
- Launcher-based app discovery with English/Thai aliases for common app names, including TikTok.
- The expanded RAY panel stays closed for ordinary app-launch commands and collapses after an app is opened; it appears when an action needs user confirmation.
- Allowlisted multi-step plans, visible tap/type confirmation, and automatic stop on reported failure.
- Continuous user-started voice listening with a visible foreground notification.
- User-triggered screenshot capture, region selection, local Thai/English OCR, and basic on-device image labels.

## Downloading the local model

In Settings, choose **ดาวน์โหลดโมเดล AI ผ่าน Wi-Fi** to keep the download off mobile data. If DownloadManager reports that it is waiting for Wi-Fi, the status explains why. Choose **ใช้ข้อมูลมือถือแทน** only after reading the warning; the model download is about 614 MB (586 MiB). Switching to mobile data restarts the queued download from the beginning.

## Opening apps

RAY queries Android's installed launcher activities and matches app labels, package identifiers, and a small alias map for common Thai app names. It can open apps that are installed, enabled, visible to Android's package-query rules, and expose a launcher activity. This is not a guarantee that every installed application can be launched. TikTok can be requested as **TikTok** or **ติ๊กต็อก**; if multiple variants such as TikTok and TikTok Lite are installed, RAY will ask for a clearer name.

Ordinary app launches no longer expand the RAY control panel. The panel opens when the user taps the floating RAY bubble or when RAY needs explicit tap/type approval.

## Current boundaries

Qwen3-0.6B remains a small local language model. Its reasoning and Thai understanding are limited. Multi-step plans are bounded; screen capture/OCR may not work in protected apps; image labels are broad categories rather than detailed visual understanding. Android, app-specific restrictions, battery management, package visibility, and network conditions can prevent a requested action.

## Build

Requirements: Android Studio, JDK 17, Android SDK 36, Gradle 8.13.

```bash
gradle :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`
