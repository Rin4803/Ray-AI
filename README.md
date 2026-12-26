# RAY AI

RAY AI is a local-first Android personal assistant being developed toward a permission-aware device assistant.

## Current milestone: 0.5.0

- Jetpack Compose Chat, Memory, Skills, and Settings.
- App-private conversation history and saved memories.
- Optional Qwen3-0.6B language model through LiteRT-LM for local chat and planning.
- Wi-Fi-only model download, separate from the APK.
- Allowlisted multi-step plans of up to six Android actions.
- Sequential execution that stops on reported failure and waits for user confirmation before tap/type.
- Continuous, user-started voice listening with a visible microphone foreground notification.
- Text-to-Speech.
- User-enabled Accessibility floating controller.
- Optional automatic reading of text exposed by Accessibility.
- User-triggered screenshot capture through Android AccessibilityService.
- Full-screen drag-to-select region overlay.
- Local Thai/English OCR with Tesseract4Android.
- Local image labeling with ML Kit's bundled default model (400+ broad labels).
- ARM-only APK packaging for arm64-v8a and armeabi-v7a to avoid shipping unused x86 libraries.

## Local AI setup

1. Install RAY AI and open **Settings**.
2. Under **สมอง AI ในเครื่อง**, choose **ดาวน์โหลดโมเดล AI ผ่าน Wi-Fi**.
3. After the download completes, choose **โหลดสมอง AI**.
4. Return to Chat and speak or type naturally. Multi-step requests can be turned into allowlisted plans.

Qwen3-0.6B is a small language model. Its Thai fluency and planning quality are limited; plans are bounded and validated. It is not an unrestricted agent.

## Selecting part of the screen

1. Enable RAY AI's Accessibility service.
2. Open the floating RAY panel and choose **เลือกกรอบบนหน้าจอเพื่อถาม RAY** (or say **เลือกบริเวณหน้าจอ** while voice listening is active).
3. Drag a rectangle around the part of the screenshot you want RAY to inspect.
4. RAY runs local image labeling and Thai/English OCR on the selected crop.
5. Ask a follow-up question in Chat; the text and predicted labels are attached as local screen context.

The image-labeling model is bundled with the app. It predicts broad categories (400+ labels); it cannot reliably identify every icon, game item, screen control, character, or exact in-game state. OCR is better for text and menus. These are assistive signals, not proof of what an image contains.

## Multi-step plan behavior

The local model can return a strict `RAY_PLAN` with 2–6 ordered steps. Every step must map to the app's allowlist before anything runs. The service executes one step at a time and stops on reported failure. Tap/type steps pause for confirmation in the visible RAY panel. Payments, purchases, transfers, deletion, password/OTP entry, and account-security actions are blocked. Send, post, share, and publish taps require user confirmation.

The current planner is still a static short plan, not a fully adaptive agent that can re-plan dynamically after every screen change. It may stop and ask you for guidance when the interface is different from what it expected.

## Privacy and permissions

- Qwen chat inference runs on-device after the optional model download.
- OCR language data is downloaded over Wi-Fi on first use and processed in app-private storage.
- Selected screenshots/crops are processed locally and not uploaded by this feature.
- Image labeling uses the bundled ML Kit model and local image input.
- Android SpeechRecognizer is separate and may use the installed network speech provider depending on device settings.
- Microphone listening is visible in an ongoing foreground notification and can be stopped.
- Screen capture requires the user to enable Accessibility and explicitly trigger the feature.

## Build

Requirements: Android Studio, JDK 17, Android SDK 36, Gradle 8.13.

```bash
gradle :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

This project filters native ABIs to ARM64 and ARMv7 to reduce APK size. x86 emulators are not included in this debug build.

## Important limitations

RAY is not yet a universal visual agent. It cannot understand every game screen, reliably locate arbitrary interactive targets from images, or complete unrestricted workflows. The current visual pipeline combines selected-region OCR and general image classification; it does not perform detailed visual question-answering over arbitrary screenshots. The local model and image classifier still require runtime testing on the target phone.
