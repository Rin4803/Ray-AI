# Android and device limitations

RAY AI must work within Android's permission model. It does not hide microphone or screen-reading activity.

## Local language model

Qwen3-0.6B is downloaded separately (approximately 586 MB) and runs through LiteRT-LM. Runtime RAM use is larger than the file. The target vivo V20 Pro has not been benchmarked. The model is small and may misunderstand Thai requests or produce invalid plans. The app validates all actions and the service asks before tap/type.

## Multi-step automation

Plans are limited to six allowlisted actions. Steps run in sequence with a delay after each action. Tap/type pauses for explicit confirmation. A failure stops the remaining steps. Static plans cannot dynamically adapt to every unexpected screen. App-specific navigation, maps, game logic and media posting still need visual state recognition and dedicated skills.

## Screen capture and OCR

Android 11+ AccessibilityService can capture the active display when the service declares screenshot capability. This feature is user-triggered from the floating panel or a supported voice command. On first use, the app downloads Thai and English Tesseract fast-trained data over Wi-Fi to app-specific storage. The screenshot is OCR-processed locally; no screenshot is uploaded or retained after OCR. Recognized text is kept as local screen context.

Protected windows can block screenshots. OCR can miss stylized text, low contrast, small labels, animated content, and complex game layouts. OCR reads text and does not recognize objects or understand the visual meaning of an icon.

## Continuous microphone listening

The microphone foreground service starts only after RECORD_AUDIO is granted and the user enables the switch while RAY is visible. An ongoing notification includes a stop action. Android 12+ restricts background starts; newer versions also validate microphone foreground-service type and while-in-use permission. Device battery management may still stop the service.

RAY uses repeated SpeechRecognizer sessions, not a dedicated always-on wake phrase detector. Thai language support and offline recognition depend on the installed provider. The app prefers on-device speech recognition when available but does not guarantee that Thai offline language data exists.

## Accessibility

Some apps expose few or no accessibility nodes; others block actions. Accessibility is not a universal permission bypass. The user can disable it at any time.

## External and destructive actions

Payments, purchases, transfers, deletion, password/OTP entry, and account-security changes are blocked. Taps that send or publish content pause for user confirmation. The service does not force-stop other apps.
