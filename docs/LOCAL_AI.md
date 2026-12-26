# RAY AI — local language model

- Model: `litert-community/Qwen3-0.6B`
- Runtime: LiteRT-LM 0.18.0
- Backend: CPU
- Approximate model file: 586 MB
- Model download: separate from APK, Wi-Fi-only
- Inference: on-device; no cloud AI endpoint or API key

The model accepts bounded chat history, selected memories, and optional OCR/accessibility screen text. It can generate a single action or a 2–6 step plan. Every step must map to the app's allowlist. Tap and type pause for confirmation. Sensitive account, payment, purchase, transfer and delete actions remain blocked.

## Resource notes

The model's runtime memory is larger than the file size. Benchmark latency, peak memory, heat, battery, and stability on the actual phone before considering larger models. The project has not yet measured these figures on the vivo device.

## Vision and OCR

Screenshot OCR is separate from language inference. Android Accessibility captures the screen only when the user requests it; Tesseract4Android runs locally with separately downloaded Thai/English fast-trained data. OCR text can be passed to Qwen as context. This does not provide general visual object recognition or image understanding.
