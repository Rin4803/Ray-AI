# RAY AI — local language model

## Model

- Model: `litert-community/Qwen3-0.6B`
- Artifact: `Qwen3-0.6B.litertlm`
- Format/runtime: LiteRT-LM
- Approximate file size: 586 MB
- License shown by the model repository: Apache-2.0
- Runtime dependency: `com.google.ai.edge.litertlm:litertlm-android:0.18.0`
- Backend: CPU by default, avoiding assumptions about OpenCL/GPU support.

The model file is downloaded separately through Android DownloadManager into the app-specific Downloads directory. Downloading is restricted to non-metered networks to avoid unexpectedly consuming mobile data. The model is not stored in the APK.

## Setup on the phone

1. Open RAY AI → Settings.
2. Under **สมอง AI ในเครื่อง**, tap **ดาวน์โหลดโมเดล AI ผ่าน Wi-Fi**.
3. Wait until the download completes.
4. Tap **โหลดสมอง AI**.
5. Return to Chat. The status line should show that the local brain is ready.

The first model initialization loads model weights into memory and can take several seconds. The app performs initialization on a dedicated background executor. The model remains in local storage until the user explicitly deletes it.

## Resource notes

The model itself is approximately 586 MB. Runtime RAM use is larger than the model file and depends on context length, backend, other running apps, and the device. Public benchmark figures from other phones are not a benchmark of the target vivo device. Measure response latency, peak memory, heat, battery use and stability on the actual phone before deciding whether a larger model is appropriate.

## Privacy

After the model is downloaded, chat prompts and memories supplied to the local model are processed on-device. This integration does not use a cloud AI endpoint and does not require an API key. The one-time download contacts Hugging Face to retrieve the model file. Android speech recognition is separate and may use the installed online speech service depending on the device.

## Action planning boundary

The model may return a single action in a strict `RAY_ACTION` JSON wrapper. RAY parses it into the existing Android command allowlist. Supported actions include opening an installed app, Home, Back, scrolling, reading exposed screen text, tapping a visible label, and typing into the currently focused normal text field. The existing control service still blocks sensitive actions and asks for confirmation before tapping or typing.

Multi-step workflows, arbitrary game interaction, image-based selection and posting/sharing content are not part of this version.
