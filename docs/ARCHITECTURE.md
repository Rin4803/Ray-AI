# RAY AI architecture

## Principles

1. Local-first: private conversation data remains in app-private storage by default.
2. Explicit permissions: microphone, accessibility, notifications, and screen capture are requested only when a feature needs them.
3. Skills are isolated: each skill declares its purpose, required permissions, online/offline behavior, and failure mode.
4. Honest operation: unavailable capabilities report that they are unavailable rather than simulating success.
5. Resource-aware: large models and language packs remain optional until memory, storage, battery, and thermal behavior are measured on target devices.

## Current source modules

- `ui`: Compose screens and navigation.
- `core`: lightweight offline response fallback.
- `data`: app-private chat and memory persistence.
- `voice`: user-triggered speech recognition and Android text-to-speech.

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
2. Build bounded context from recent conversation and selected memories.
3. Route to a local skill or an AI provider.
4. Ask before high-impact actions.
5. Execute with timeouts and explicit permission checks.
6. Verify the result and report success or failure.
7. Save conversation locally under the user's retention settings.

## Current scope

The first milestone does not include arbitrary app control, continuous wake-word listening, online search, cross-app audio capture, local LLM inference, or screen overlays. These need separate designs and device testing.
