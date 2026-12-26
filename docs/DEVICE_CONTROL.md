# RAY AI — Android app control

## First control milestone

RAY uses Android's user-enabled AccessibilityService to provide a visible floating control panel. It does not require root or Shizuku for this first milestone.

The user must enable **RAY AI - ควบคุมแอป** manually in Android Accessibility Settings. When enabled, a visible RAY bubble appears. The panel currently supports:

- Open a uniquely matched installed app by its launcher label.
- Read visible text from the foreground application only after a direct command.
- Tap a visible text label after an explicit confirmation.
- Type into the currently focused, non-password text field after an explicit confirmation.
- Scroll the active app up or down, and use Android Back or Home.
- Dictate a command from the floating panel when Android microphone permission and a speech-recognition service are available.

## Privacy and guardrails

- Accessibility events are not used to collect screen text. Screen content is read only after the user's explicit **read screen** command.
- Screen text stays in the local process; this milestone does not send it to a network model.
- The service does not inspect password fields or type into fields identified as passwords, passcodes, OTPs or verification codes.
- Taps on labels associated with sending, submitting, deleting, paying, purchasing, transferring, account confirmation or security changes are blocked. The user performs those steps manually.
- Tap and type actions show a confirmation in the floating panel before execution.
- The floating control stays visible while enabled; the user can close the panel and disable the service in Android settings at any time.
- The current command engine recognizes a small set of explicit Thai/English commands. It is not yet a general-purpose language model or an unrestricted agent.

## Platform notes

Android AccessibilityService can inspect interactive window content and perform selected node actions. App UI structures vary; some apps hide their controls or block accessibility actions, and this module cannot guarantee control of every app. Some screens may not expose readable labels.

Shizuku/virtual-display control and Freefall-style screen streaming are not included in this milestone. They need separate security, compatibility, privacy and battery testing.

## References

- OpenPhoneUse (MIT): https://github.com/joungminsung/OpenPhoneUse
- Freefall (MIT): https://github.com/colonelpanic8/freefall
- Android AccessibilityService API: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
