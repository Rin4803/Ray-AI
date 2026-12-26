# RAY AI architecture

## Principles

1. Local-first: private conversation data remains in app-private storage by default.
2. Explicit permissions: microphone, accessibility, notifications, screenshots and downloads are user controlled.
3. Skills are isolated and report the actual result.
4. The model proposes actions; deterministic validation and the Android service decide whether an action can run.
5. Large models and language files remain optional and are measured on the target phone.

## Current modules

- `ui`: Compose Chat, Memory, Skills and Settings.
- `core/AssistantEngine`: deterministic offline fallback.
- `core/LocalAiBrain`: Qwen3-0.6B model lifecycle, local inference, bounded context, memory and screen text.
- `core/RayModelResponseParser`: strict single-action and multi-step plan parsing.
- `data`: local conversations and memories.
- `voice`: visible continuous speech foreground service and Android Text-to-Speech.
- `control/RayCommandParser`: Thai/English deterministic command shortcuts.
- `control/RayAccessibilityService`: floating control, Accessibility text extraction, multi-step plan runner, confirmations, screenshot capture, region selection and OCR.
- `control/RayRegionSelectorView`: full-screen screenshot crop selection UI.

## Request lifecycle

1. Receive typed text or user-started speech.
2. Assemble bounded context from recent history, selected memories and screen OCR/accessibility text.
3. Route clear one-step commands directly or use Qwen to answer or propose a short plan.
4. Validate every proposed action against an allowlist.
5. Run one action at a time, verify the result reported by the service, and stop when a step fails.
6. Pause before tap/type; require explicit confirmation in the visible RAY panel.
7. Save conversations locally and report what actually happened.

## Planning contract

The model may return:
- `<RAY_ACTION>{...}</RAY_ACTION>` for one action.
- `<RAY_PLAN>{"goal":"...","steps":[...]}</RAY_PLAN>` for 2–6 ordered actions.

Allowed actions include app launch, Home, Back, scrolling, reading accessible text, screenshot OCR, selecting a screenshot region, tapping visible text and typing into the currently focused non-password field. The planner cannot issue arbitrary shell commands or code. Financial, destructive and account-security actions are blocked; taps that can send or publish data require confirmation.

This is a bounded sequential plan runner. It does not yet send each new screen back to the model for automatic dynamic re-planning. If a screen differs from the plan, the plan should stop instead of guessing.

## Local vision

- Android AccessibilityService screenshot API captures the display after the user requests it.
- The region selector lets the user drag a rectangle over the screenshot.
- Tesseract4Android runs Thai/English OCR on the selected crop.
- ML Kit's bundled image-labeling model predicts broad image categories; results and confidence are included in local screen context for Qwen.
- No screenshot or crop is uploaded by these features.

Image classification is not detailed vision-language reasoning. It can miss game icons, UI buttons, stylized art, small objects and scene-specific meaning.

## Target architecture

- **RAY Core:** language understanding, adaptive planning, policy checks, verification and recovery.
- **Memory:** searchable history, per-project memory, user-controlled retention and export.
- **Voice:** speech-to-text, text-to-speech, optional wake phrase if device constraints permit.
- **Vision:** crop selection, OCR, image labels, and a future vision-language model for detailed image questions.
- **Skills:** typed tools, permission declarations, confirmations, timeouts and audit results.
