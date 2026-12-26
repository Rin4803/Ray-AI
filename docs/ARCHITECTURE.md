# RAY AI architecture

## Principles

1. Local-first: private conversation data remains in app-private storage by default.
2. Explicit permissions: microphone, accessibility, notifications, screenshots, and network downloads are visible and user-controlled.
3. Skills are isolated: each capability declares its purpose, required permissions, online/offline behavior, and failure mode.
4. Honest operation: unavailable capabilities report that they are unavailable rather than simulating success.
5. Resource-aware: large models and language packs are optional and measured on the actual phone.

## Current modules

- `ui`: Compose screens and navigation.
- `core/AssistantEngine`: deterministic fallback when the local model is unavailable.
- `core/LocalAiBrain`: Qwen3-0.6B download, runtime lifecycle, local inference, memory and screen context.
- `core/RayModelResponseParser`: validates strict single-action and multi-step JSON contracts.
- `data`: local chat and memory persistence.
- `voice`: user-started continuous speech recognition and Android Text-to-Speech.
- `control/RayCommandParser`: deterministic Thai/English command shortcuts.
- `control/RayAccessibilityService`: visible floating panel, Accessibility text extraction, ordered plan runner, confirmation gates, user-triggered screenshot capture, and local OCR.

## Request lifecycle

1. Receive typed text or user-started speech.
2. Build bounded context from recent conversation, user memories, and optional visible screen text.
3. Route an unambiguous one-step command directly, or ask the local model for a response or a strict allowlisted plan.
4. Validate every model-proposed command before dispatch.
5. Execute one plan step at a time; wait for the Android action result.
6. Pause before tap/type; require the user to confirm in the visible RAY panel.
7. Stop the plan when a step fails, the user cancels, or a new command supersedes it.
8. Report the result and keep chat data locally.

## Planning contract

The model may return:
- `<RAY_ACTION>{...}</RAY_ACTION>` for one action.
- `<RAY_PLAN>{"goal":"...","steps":[...]}</RAY_PLAN>` for 2–6 ordered steps.

Supported actions: open app, Home, Back, scroll, read accessibility text, capture screenshot and OCR, tap visible text, and type into the currently focused non-password field. Plans cannot include shell commands, arbitrary code, payments, purchases, transfers, deletion, password entry, or account-security changes. Taps that send or publish data require explicit confirmation.

The plan runner is sequential, not a general-purpose agent that can re-plan from every visual observation. If a new screen changes the next step or the step fails, the plan stops rather than guessing.

## Vision/OCR boundary

Android Accessibility screenshot capture (API 30+) is used only after the user asks RAY to read the image. Tesseract4Android performs local OCR using separately downloaded Thai and English fast-trained data. The bitmap is discarded after recognition. OCR can extract text from some games and canvas-based screens, but cannot identify non-text objects, understand arbitrary icons, or infer what a character is doing.

## Target architecture

- **RAY Core:** language understanding, planner, policy checks, state management and verification.
- **Memory:** searchable chat index, per-project memory, user-controlled retention and export.
- **Voice:** speech-to-text, text-to-speech and optional user-configured wake phrase when device constraints permit.
- **Vision:** OCR, screenshot-region selection, object detection and visual state recognition.
- **Skills:** typed tool inputs/outputs, permission declarations, confirmations, timeouts and audit results.
- **Providers:** optional local and online model adapters with explicit data-sharing settings.
