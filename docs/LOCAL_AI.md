# RAY AI — local language and vision

## Language model

- Model: `litert-community/Qwen3-0.6B`
- Runtime: LiteRT-LM 0.18.0
- Backend: CPU
- Approximate model file: 586 MB
- Inference: on-device after download

The model receives bounded chat history, memories and local screen context. It can answer text questions and propose short allowlisted plans. It is not a cloud-scale model.

## Image analysis

RAY combines:
- Tesseract4Android local Thai/English OCR for text.
- ML Kit bundled image labeling for broad object/category hints (400+ labels).
- A user-controlled drag selection that crops only the chosen screenshot region.

Image-label output contains category labels and confidence scores. It does not reliably name every icon, game item or screen control and is not a vision-language model. Qwen receives the text/labels as context, not the original bitmap.

## Privacy and resources

The image classifier runs locally and is bundled with the APK. Tesseract Thai/English data is downloaded separately over Wi-Fi. Cropped images are processed locally and discarded after processing. The current APK contains ARM64 and ARMv7 native libraries only.

Model inference and image labeling still require memory, battery and thermal tests on the actual phone.
