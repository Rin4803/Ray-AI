# Android capability and privacy boundaries

RAY AI must work within Android's permission model. It must not hide microphone or screen-capture activity.

## Microphone and wake phrase

The first build starts speech recognition only after the user taps the microphone button and grants RECORD_AUDIO. It does not keep a background microphone service running. Android versions impose restrictions on microphone foreground services and background starts; vendor battery management may add further limits. A wake phrase is a separate feature requiring a visible, user-controlled design and device testing.

## Speech recognition

SpeechRecognizer uses the recognition service available on the device. Recognition language availability, offline capability, and network use depend on that service and installed language packs. The app must not promise fully offline recognition until verified on each target device.

## Text to speech

TextToSpeech uses the system engine and installed voice data. Language support and voice quality depend on the device configuration.

## Accessibility and other apps

An AccessibilityService can only be added for a clearly described user-facing accessibility or automation purpose and requires the user to enable it in Android settings. It is not a universal permission bypass and must not be used for hidden monitoring.

## Screen capture and other apps' audio

MediaProjection requires explicit user consent and can be stopped by the system or user. Other apps may disallow playback capture. RAY must fall back gracefully and never claim that blocked audio or screens were captured.

## Network and freshness

The initial app does not request INTERNET permission and does not fetch current news or web pages. Fresh online information cannot be retrieved offline. Any future network provider must disclose what data is sent and ask before transmitting private conversation or memory content.

## Destructive or external actions

Sending messages, submitting forms, deleting user data, payments, purchases, or sharing files must require a clear confirmation step. Every action must have a visible result and a way to cancel where possible.
