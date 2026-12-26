# RAY AI — Voice and Android app control

## Local language model

RAY can optionally download Qwen3-0.6B in LiteRT-LM format. The model file is kept outside the APK and downloaded through Wi-Fi-only DownloadManager. After the download, the user must explicitly load it from Settings. Chat text and local memories passed to this model are processed on-device; this integration does not call a cloud AI API.

The model may return one action from a strict allowlist. RAY parses that response and passes it to the existing Accessibility service. Unsupported, malformed, sensitive or multi-step action requests are not executed. The model is a small language model and may misunderstand requests; it is not an unrestricted agent.

## Continuous voice mode

- The user turns continuous listening on from the visible RAY app.
- RAY starts a microphone foreground service with an ongoing notification and a **Stop listening** action.
- Android's SpeechRecognizer handles one utterance at a time; RAY starts another recognition session after each result or timeout.
- On-device recognition is preferred when Android reports it available. Otherwise the installed recognition service is used and may require network access.
- This is a visible, user-started continuous speech session, not a hidden wake-word detector. Android or the phone vendor may still stop the service. It may use battery and data.
- The microphone permission must be granted and the service should be started while the RAY activity is visible.

## Automatic screen text monitoring

- The user explicitly enables **ติดตามข้อความบนหน้าจออัตโนมัติ**.
- Accessibility events schedule throttled reads of the foreground app's accessibility node tree.
- Only text and content descriptions exposed by the app are captured; password nodes are skipped.
- The text stays in app-private storage. No screenshots or screen text are uploaded by this feature.
- Games that draw UI in a canvas, protected windows, and apps that hide accessibility nodes may expose little or no text. This feature is not OCR or visual object recognition.

## Commands supported in this milestone

Examples:
- Open/switch to an installed app: `เปิด YouTube`, `เข้า YouTube`, `เปลี่ยนไป YouTube`, `สลับเข้า YouTube`.
- Leave a screen / navigate: `ออกจากเกม`, `กลับหน้าหลัก`, `ย้อนกลับ`.
- Read and monitor screen text: `อ่านหน้าจอ`, `อ่านหน้าจอตลอด`, `หยุดอ่านหน้าจอ`.
- Scroll: `เลื่อนขึ้น`, `เลื่อนลง`.
- Tap a visible label or type into the focused field: `แตะ ค้นหา`, `พิมพ์ สวัสดี`.

The model-assisted planner currently supports one action at a time from this allowlist. Multi-step game navigation, visual object recognition, posting media and file sharing need additional vision, planning and app-specific integrations.

## Safety and privacy

- The floating RAY control remains visible while Accessibility is enabled.
- Screen monitoring and continuous listening are off by default and can be stopped.
- Password and OTP fields are not read or typed. Payment, purchase, transfer, delete and account-security actions are blocked.
- Taps that may send, post, share or publish show a confirmation before execution.
- The service does not force-stop other apps.
