# RAY AI

RAY AI is a local-first Android personal assistant designed to grow into a cross-platform assistant. The initial milestone is a reliable Android foundation that can be built, installed, and tested before advanced automation is added.

## Current milestone

This repository starts with an Android app foundation:

- Jetpack Compose interface with Chat, Memory, Skills, and Settings areas.
- Local conversation history and notes stored on-device using SQLite.
- Offline fallback responses and a simple intent router.
- Push-to-talk speech input using Android SpeechRecognizer (not hidden or continuous microphone access).
- Text-to-speech output using Android TextToSpeech.
- A small skill registry with clear capability/permission boundaries.
- GitHub Actions workflow to build a debug APK.

## Important limitations

RAY does not silently listen in the background. Microphone use is started by the user, visibly, and can be stopped. Android may restrict background microphone, accessibility, notification, and screen-capture features. RAY cannot bypass those restrictions or guarantee control of every app.

Online search, fresh news, cloud AI, and cross-app audio captions require network access and/or explicit Android permissions. Offline mode can use local memory and built-in skills, but cannot fetch current information.

The initial assistant brain is a lightweight local rules-based fallback. It is not a trained large language model. A future local-model integration must be optional, quantized, and measured against the target phone's memory, storage, heat, and battery limits.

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
- `app/src/main/java/com/rayxe/rayai/`: app source code
- `docs/ARCHITECTURE.md`: module boundaries and roadmap
- `docs/ANDROID_LIMITATIONS.md`: Android permission and background-operation constraints
- `.github/workflows/android-build.yml`: reproducible CI build

## Privacy

Conversation records and saved notes are stored locally in the app's private database. The app does not upload chat history. Network access is not used by the initial offline assistant. Do not add API keys, passwords, private tokens, or personal secrets to this repository.

## Status

The repository currently contains the initial Android foundation. A successful CI build is required before describing an APK as build-verified, and installation/device testing is still required before calling it device-tested.
