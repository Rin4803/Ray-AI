# Android platform limitations

RAY AI must work within Android's permission model. It must not hide microphone or screen-reading activity.

## Local language model

The optional Qwen3-0.6B model is downloaded once and then runs locally via LiteRT-LM. The model file is approximately 586 MB and runtime RAM use is larger than the on-disk file. The target vivo V20 Pro has not been benchmarked in this project. Close other heavy apps before loading the model if the phone reports low available memory. The app does not guarantee that the model will fit or run at an acceptable speed on every 8 GB device.

The small model can make mistakes. Its action parser accepts only one supported action at a time and the Android Accessibility service applies separate checks and confirmations. It cannot reliably plan every multi-step task.

## Continuous microphone listening

The app starts a microphone foreground service only after the user grants RECORD_AUDIO and enables the switch while the RAY activity is visible. The service shows an ongoing notification with a stop action. Android 12+ restricts background foreground-service starts; newer Android versions also validate the microphone foreground-service type and while-in-use permission. Vendor battery management may still stop the service.

RAY uses repeated SpeechRecognizer sessions, not a dedicated always-on wake phrase detector. Recognition availability, Thai support, offline support and network use depend on the installed recognition service. The app prefers on-device recognition when Android reports it available but does not promise that every phone has an offline Thai model.

## Automatic screen text monitoring

The automatic screen mode listens to Accessibility events and reads visible accessibility nodes at a throttled rate. It captures only text exposed by the active app and skips nodes marked as password fields. Captured text remains local. This is not pixel-level OCR, screenshot understanding or visual object recognition. Games and apps that draw controls in a canvas may not expose accessible labels.

A separate screenshot/vision pipeline is required to identify arbitrary icons, game objects or selected regions of an image. MediaProjection needs explicit user consent.

## Text to speech

TextToSpeech uses the system engine and installed voice data. Language support and voice quality depend on the device configuration.

## Accessibility and other apps

An AccessibilityService requires the user to enable it in Android settings. It is not a universal permission bypass. Some apps hide controls or block accessibility actions. RAY cannot guarantee control of every app.

## External and destructive actions

Payments, purchases, transfers, deletion and account-security changes are blocked. Sending or publishing content requires an explicit confirmation. The app must provide visible results and a way to stop.
