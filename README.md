# RAY AI

RAY AI is a local-first Android personal assistant designed to grow into a cross-platform assistant. The Android app now includes an optional on-device language model in addition to its deterministic fallback and permission-gated app controls.

## Current milestone

- Jetpack Compose interface with Chat, Memory, Skills, and Settings.
- Local conversation history and saved memories.
- Optional Qwen3-0.6B language model using Google's LiteRT-LM runtime.
- Model download is separate from the APK, Wi-Fi-only, and approximately 586 MB. Once installed, text conversations run locally without a cloud AI endpoint.
- A model-assisted one-step action format for the Android actions RAY currently supports.
- A small rules-based fallback when the local model has not been downloaded or loaded.
- Continuous, user-started voice listening through a visible microphone foreground service.
- Android Text-to-Speech output.
- User-enabled Accessibility control panel and optional local screen-text monitoring.
- GitHub Actions workflow to build a debug APK.

## Local AI setup

1. Install RAY AI and open **Settings**.
2. Under **สมอง AI ในเครื่อง**, choose **ดาวน์โหลดโมเดล AI ผ่าน Wi-Fi**.
3. After the download finishes, choose **โหลดสมอง AI**.
4. Return to Chat. The local model can now answer messages and convert supported one-step natural-language requests into RAY's allowlisted Android commands.

The model file is not bundled in the APK. This avoids making every app update hundreds of megabytes larger. The app uses the CPU backend for broad device compatibility; speed and memory usage must still be tested on each target phone.

## Important limitations

Qwen3-0.6B is a small on-device model, not a cloud-scale assistant. Answer quality, Thai fluency, reasoning, and speed are limited by its size and the phone's hardware. The model-assisted planner currently supports one action per request from a fixed allowlist; it is not yet a general multi-step agent.

Accessibility can only read text an app exposes. Games, canvas-based interfaces, protected windows, and apps that hide labels may not expose useful text. Pixel-level screen understanding, visual object selection, arbitrary game navigation, multi-step workflows, and app-specific publishing or file-sharing flows are not included in this milestone.

The model download requires internet access once. After download, model inference does not need an AI API key or cloud AI endpoint. Android's separate SpeechRecognizer may still use the installed speech service and may require network access depending on device configuration.

## Build

Requirements:

- Android Studio with JDK 17
- Android SDK platform 35 or newer
- Gradle 8.13 (the GitHub Actions workflow installs it automatically)

From the repository root:

```bash
gradle :app:assembleDebug
```

The APK is generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

You can also use the **Build debug APK** workflow in the Actions tab.

## Project structure

- `app/`: Android application
- `app/src/main/java/com/rayxe/rayai/core/`: assistant fallback, local AI runtime, and response/action parsing
- `app/src/main/java/com/rayxe/rayai/control/`: permission-gated Android actions
- `app/src/main/java/com/rayxe/rayai/voice/`: voice input, foreground service, and text-to-speech
- `docs/ARCHITECTURE.md`: module boundaries and roadmap
- `docs/LOCAL_AI.md`: local model setup and resource considerations
- `docs/ANDROID_LIMITATIONS.md`: Android permission and background-operation constraints
- `.github/workflows/android-build.yml`: reproducible CI build

## Privacy

Chat prompts sent to the Qwen model are processed on-device. The app downloads only the model file from the public model repository; it does not upload chat history or saved memories to an AI endpoint. Speech recognition is a separate Android service and its network behavior depends on the installed recognition provider.

## Status

A successful CI build verifies that the APK compiles and unit tests pass. Installation, Thai response quality, runtime memory, temperature, battery use, model loading, and Accessibility behavior still require testing on the actual phone before calling the release device-tested.
