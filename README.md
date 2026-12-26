# RAY AI

RAY AI is a local-first Android personal assistant that is being developed toward a permission-aware, multi-step device assistant.

## Current milestone: 0.4.0

- Jetpack Compose interface with Chat, Memory, Skills, and Settings.
- App-private conversation history and saved memories.
- Optional Qwen3-0.6B language model using LiteRT-LM for local chat and planning.
- Wi-Fi-only model download, separate from the APK.
- Allowlisted multi-step plans of up to six device actions.
- Sequential plan execution that stops on failure and waits for user confirmation before tap/type actions.
- Continuous, user-started voice listening through a visible microphone foreground service.
- Android Text-to-Speech.
- User-enabled Accessibility control panel.
- Optional automatic accessibility-text monitoring.
- User-triggered screenshot capture and local Thai/English OCR via Tesseract4Android.
- GitHub Actions debug APK build and unit tests.

## Local AI setup

1. Install RAY AI and open **Settings**.
2. Under **สมอง AI ในเครื่อง**, choose **ดาวน์โหลดโมเดล AI ผ่าน Wi-Fi**.
3. When the download is complete, choose **โหลดสมอง AI**.
4. Return to Chat and ask in natural language. A multi-step request can be converted into an allowlisted plan.

Qwen3-0.6B is a small model. Its reasoning, Thai fluency, and speed are limited. The planner does not execute arbitrary code and can only use the actions included in the app.

## Screen OCR

The visible RAY floating panel has a **จับภาพ + อ่านข้อความไทย/อังกฤษ** action. On first use, RAY downloads Thai and English Tesseract language files over Wi-Fi. The screenshot is captured only after the user requests it, OCR runs locally, and the screenshot bitmap is discarded after processing. The recognized text becomes local screen context for the next chat question.

This feature reads text; it does not identify arbitrary objects, icons, game characters, or visual state. The app uses Android's Accessibility screenshot API (Android 11+) and requires the RAY Accessibility service to be enabled. Protected windows may refuse screenshots or appear blank.

## Multi-step plan behavior

The local model can propose 2–6 steps using the RAY plan schema. The app validates every step against an allowlist before execution. Steps run sequentially. Tap and type actions pause for confirmation in the visible RAY panel. Send, post, share, and publish controls also require confirmation. Payment, purchases, transfers, deletion, password, OTP, and account-security actions are blocked. A failed step cancels the remaining plan.

A plan is not a guarantee of task success. App UI changes, hidden accessibility nodes, network state, and model mistakes can all interrupt a workflow.

## Privacy and permissions

- Chat prompts and memories sent to the Qwen model are processed on-device.
- OCR language files are downloaded from the public Tesseract fast-data repository. The screen image is processed locally and not sent to a server.
- The separate Android speech-recognition provider may use network access depending on device configuration.
- Microphone use is visible through the foreground-service notification and can be stopped.
- Screen reading and screenshots require the user to enable Accessibility. OCR is user-triggered.

## Build

Requirements: Android Studio, JDK 17, Android SDK 36, and Gradle 8.13.

```bash
gradle :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

## Important limitations

RAY is not yet a universal visual agent. It cannot reliably understand arbitrary game graphics or icons, detect every screen element, or complete unrestricted workflows. Pixel-level object recognition and image-region selection require a separate vision model and coordinate-control module. The current local model is not benchmarked on every target phone, and installation/build success does not prove runtime performance on a specific device.
