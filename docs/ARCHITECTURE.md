# RAY AI architecture

## Principles

1. Local-first: private conversation data remains in app-private storage by default.
2. Explicit permissions: microphone, accessibility, notifications, and screen capture are requested only when a feature needs them.
3. Skills are isolated: each skill declares its purpose, required permissions, online/offline behavior, and failure mode.
4. Honest operation: unavailable capabilities report that they are unavailable rather than simulating success.
5. Resource-aware: large models and language packs remain optional until memory, storage, battery, and thermal behavior are measured on target devices.

## Current source modules

- `ui`: Compose screens and navigation.
- `core/AssistantEngine`: deterministic local fallback when the model is not ready.
- `core/LocalAiBrain`: optional Qwen3-0.6B model lifecycle, Wi-Fi-only model download, local inference, bounded context and local memory prompt.
- `core/RayModelResponseParser`: converts a strict, allowlisted model action format into one supported device command.
- `data`: app-private chat and memory persistence.
- `voice`: user-started continuous speech recognition and Android text-to-speech.
- `control`: user-enabled Accessibility service, visible floating panel, text reading, and guarded device actions.

## Local AI model

The current on-device model is Qwen3-0.6B through LiteRT-LM. The approximately 586 MB model file is downloaded separately from the APK and stored in app-specific external files. Inference uses the CPU backend by default for compatibility. The model can be removed from Settings without deleting chat history or saved memories.

The model is a small offline assistant, not a cloud-scale system. The model-assisted action planner currently emits a single supported action from a fixed allowlist; it cannot autonomously complete arbitrary multi-step workflows.

## Target architecture

- **RAY Core:** conversation orchestration, intent routing, planning, policy checks, and context assembly.
- **Memory:** searchable conversation index, project memories, user-controlled retention, export, and deletion.
- **Voice:** speech-to-text, text-to-speech, optional wake phrase with visible user controls if the device can support it.
- **Vision:** user-initiated screen understanding with explicit screen-capture consent and per-app restrictions.
- **Skills:** tools with typed inputs/outputs, permission declarations, timeouts, confirmation requirements, and audit logs.
- **Providers:** optional local model and online model adapters. API keys must never be committed to source control.
- **Updates:** signed app releases and reviewed knowledge packs; no silent self-modification of executable code.

## Request lifecycle

1. Receive text or user-started speech.
2. Build bounded context from recent conversation, selected memories, and optional visible screen text.
3. Route deterministic commands to a local skill, or use the local language model for general chat and supported one-step action planning.
4. Validate any proposed device action against the strict allowlist.
5. Ask before actions that modify app content or otherwise have external effects.
6. Execute with timeouts and explicit permission checks.
7. Verify the result and report success or failure.
8. Save conversation locally under the user's retention settings.

## Current scope

The current milestone includes optional on-device text LLM inference, continuous user-started voice, basic one-step Android actions and local accessibility text monitoring. It does not include a wake-word detector, arbitrary visual game understanding, unrestricted multi-step automation, online search, or cross-app audio capture.
