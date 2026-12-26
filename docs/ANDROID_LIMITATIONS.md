# Android and device limitations

## Model download

The Qwen3-0.6B INT8 artifact is approximately 614 MB on the Hugging Face download endpoint (586 MiB). Wi-Fi-only is the default. Android DownloadManager reports `PAUSED_QUEUED_FOR_WIFI` when a request is prohibited over metered networks. RAY now displays this reason and offers an explicit user choice to restart the download over mobile data after a warning. Switching network mode removes the previous queued task and starts a new download; already downloaded partial bytes may be discarded.

## Opening apps

RAY can only launch an application that Android exposes as an enabled launcher activity and permits the app to query. Some work-profile apps, disabled apps, apps without a launcher entry, and vendor-restricted packages may not be listed. App names can vary by language and version; aliases help common labels but cannot cover every app variant.

## Local language model

Qwen3-0.6B is downloaded separately and runs through LiteRT-LM. Runtime RAM use is larger than the file size. The target vivo V20 Pro has not been benchmarked. The model is small and may misunderstand Thai requests.

## Multi-step automation

Plans run sequentially. Tap/type steps require explicit confirmation. A failed reported step stops the remaining plan. The planner is not yet dynamically re-planning based on every newly observed screen, so it cannot reliably complete arbitrary games or workflows whose next step depends on unknown UI state.

## Screenshots, region selection and OCR

Android 11+ AccessibilityService can capture the active display when the service declares screenshot capability. Protected windows can block screenshots. The user can drag a rectangle over the screenshot. Tesseract4Android performs local Thai/English OCR on the selected area; OCR language data is downloaded over Wi-Fi on first use.

## Continuous microphone listening

The microphone foreground service starts only after RECORD_AUDIO is granted and the user enables the switch while RAY is visible. It shows an ongoing notification with a stop action. Android and device battery management can still stop the service. RAY uses repeated SpeechRecognizer sessions, not a dedicated always-on wake-word detector.
