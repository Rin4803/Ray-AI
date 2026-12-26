# Android and device limitations

## Local language model

Qwen3-0.6B is downloaded separately (approximately 586 MB) and runs through LiteRT-LM. Runtime RAM use is larger than the model file. The vivo V20 Pro has not been benchmarked in this project. It is a small model and may misunderstand Thai requests. Plans are allowlisted and limited to six steps.

## Multi-step automation

Plans run sequentially. Tap/type steps require explicit confirmation. A failed reported step stops the remaining plan. The planner is not yet dynamically re-planning based on every newly observed screen, so it cannot reliably complete arbitrary games or workflows whose next step depends on unknown UI state.

## Screenshots, region selection and OCR

Android 11+ AccessibilityService can capture the active display when the service declares screenshot capability. The user must explicitly start the feature. Protected windows can block screenshots.

The user can drag a rectangle over the screenshot. Tesseract4Android performs local Thai/English OCR on the selected area. OCR language data is downloaded over Wi-Fi the first time and stored in app-specific files.

## Image labeling

ML Kit's bundled default image-labeling model runs on-device and supports more than 400 broad labels. It provides general categories and confidence scores, not precise object identity or a description of arbitrary game/UI elements. Small icons, text-only controls, custom artwork, and game-specific states may be misclassified or not labeled at all. Treat its labels as suggestions rather than facts.

## Continuous microphone listening

The microphone foreground service starts only after RECORD_AUDIO is granted and the user enables the switch while RAY is visible. It shows an ongoing notification with a stop action. Android and device battery management can still stop the service.

RAY uses repeated SpeechRecognizer sessions, not a dedicated always-on wake phrase detector. Thai support and offline recognition depend on the installed provider.

## Accessibility

Some apps expose few or no accessibility nodes; others block actions. Accessibility is not a universal permission bypass. User-selected screenshots can still be blocked by secure surfaces.

## External and destructive actions

Payments, purchases, transfers, deletion, password/OTP entry and account-security changes are blocked. Send/post/share/publish actions require explicit confirmation.
