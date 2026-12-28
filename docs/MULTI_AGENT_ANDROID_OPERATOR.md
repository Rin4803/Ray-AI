# Multi-provider AI and Android operator design

**Status: first implementation is present on branch `feat/multi-agent-android-operator` (Draft PR #1).**  
The provider adapters, encrypted API-key vault, Settings controls, bounded ChatGPT/Claude collaboration, and routing into the existing RAY parser are implemented in this branch. The remaining architecture below is a target design, not a claim that every listed capability is already implemented or device-tested.

## Implemented in this branch

- Local-only, OpenAI, Claude, and collaborative modes; Local-only remains the default.
- OpenAI Responses API and Anthropic Messages API adapters.
- API credentials encrypted using AES-GCM with an Android Keystore key.
- Optional screen-context and memory sharing, both disabled by default. Conversation history is not sent by the new provider path.
- Collaborative mode starts two independent specialist requests in parallel, then performs one bounded synthesis request (three API calls per user request).
- Remote model output is fed into the existing RAY response parser, action allowlist, Accessibility service, and confirmation flow.
- Unit tests cover mode restoration and privacy defaults.

## Not implemented or not verified yet

- Automatic model selection based on per-task benchmarks or capability scores; provider mode is currently selected manually.
- A general-purpose provider plugin registry, per-category routing, rich multimodal/screen understanding, and dynamically adaptive UI re-planning.
- Physical-device verification on Android 13, real API-key validation, and live OpenAI/Anthropic requests.
- End-to-end cancellation/retry controls for remote requests and provider-specific usage/cost metering.

## Goal

Turn RAY into a permission-aware Android operator that can use a local model and optional remote AI providers (initially OpenAI and Anthropic), delegate bounded subtasks to different models, operate Android through one controlled tool gateway, and verify each action before continuing.

"Any AI" means any provider for which RAY has a maintained adapter and an authorized API or local runtime. It does not mean that RAY can automatically control arbitrary AI chat apps or bypass Android/app protections.

## Current baseline to preserve

The current repository already contains Android app-control and assistant foundations, including:

- Compose chat/settings/memory UI and app-private conversation data.
- A local Qwen/LiteRT-LM adapter and deterministic offline fallbacks.
- Thai/English command parsing and launcher-based app discovery.
- An Accessibility service used for permitted UI actions and screen text extraction.
- User-started continuous speech with a visible foreground notification.
- User-triggered screen capture/OCR and local image labels.
- An allowlist/confirmation boundary for device actions.

Before implementation, inspect the current source and tests rather than relying only on older README/roadmap descriptions. Keep existing working behavior and migrate incrementally.

## Target architecture

### 1. Provider adapters

Create a provider-neutral contract, for example:

- `AiProvider`: provider identity, availability, supported modalities, context limit, and request/response methods.
- `ProviderRequest`: user goal, bounded conversation context, selected memories, optional screen context, tool schemas, and task budget.
- `ProviderResponse`: text, structured tool requests, finish reason, token/latency metadata, and provider errors.
- `ProviderConfig`: enabled state, model selection, privacy mode, and optional key reference.

Initial adapters:

- Local provider: existing Qwen/LiteRT-LM implementation; available without network where the model is installed.
- OpenAI provider: use OpenAI's API and function/tool calling; do not scrape or automate the consumer ChatGPT app.
- Anthropic provider: use Claude's API and tool-use protocol; do not scrape or automate the consumer Claude app.

Keep provider dependencies behind interfaces so more compatible models can be added without rewriting Android control.

### 2. RAY Coordinator (supervisor)

RAY Core remains the owner of the task and the user-facing response. It must:

1. Classify the request and determine whether device access is needed.
2. Split complex work into small, explicit subtasks with completion criteria.
3. Choose one primary model and optionally delegate bounded review/specialist subtasks.
4. Pass only the context needed for each subtask.
5. Compare results, resolve disagreements, and produce one actionable plan.
6. Ask for required permission before execution.
7. Execute one step, observe the result, and re-plan from the new state.
8. Stop on failure, uncertainty, timeout, cancellation, or a policy restriction.
9. Report completed, skipped, and failed steps honestly.

Do not create an unrestricted agent-to-agent loop. Set a maximum delegation depth, round count, tool-call count, wall-clock budget, and cancellation path. A specialist must return a result to the coordinator; it must not independently bypass the coordinator or call Android services.

### 3. Capability-based model routing

Do not assume one provider is always best. Use a configurable capability registry and optional measured evaluations:

- Thai conversation and instruction following.
- Code analysis and code generation.
- Long-context reading and summarization.
- Image/screen understanding.
- Structured planning and tool selection.
- Latency, reliability, and context capacity.

The user can set provider preferences per task category. RAY may recommend a provider using test results, but must not silently switch to a remote provider when privacy settings prohibit it. If no remote provider is enabled, use the local provider or explain the limitation.

A useful initial collaboration pattern is:

- Primary: create the proposed plan.
- Specialist: handle a narrowly defined subtask when its measured capabilities fit.
- Reviewer: check the result for omissions, contradictions, and unsafe actions.
- Coordinator: merge the output and remain responsible for execution and the final answer.

Not every request needs multiple models. For simple commands, a local deterministic route should be faster and avoid unnecessary network calls.

### 4. Unified Android tool gateway

Models must never invoke Android APIs directly. They may only request typed tools from a registry owned by RAY, for example:

- `launch_app(packageOrLabel)`
- `go_home()`, `go_back()`, `open_recents()`
- `read_accessible_screen()`
- `capture_screen()` (only while the user-approved capture session is active)
- `tap_visible_target(target)`
- `scroll(direction, amount)`
- `type_into_focused_field(text)`
- `wait_for_ui(timeout)`
- `get_current_app()`
- `cancel_task()`

Every tool has a strict input schema, permission declaration, timeout, risk class, and typed result. Reject unknown tools, invalid arguments, stale screen targets, password/OTP fields, and actions that are not available in the current Android state.

Use the existing Accessibility service for supported actions. Android's Accessibility APIs can dispatch gestures and perform global navigation actions, but this does not provide unrestricted control of every app or protected surface. Use Android's user-mediated screen-capture permission flow where screen capture is needed. Respect secure windows and app-level restrictions.

### 5. Observe -> plan -> act -> verify loop

Replace fixed coordinate/action sequences with a bounded closed loop:

1. Observe the current accessible UI tree and, only when permitted, a current screenshot.
2. Normalize it into a small `DeviceObservation` with app identity, visible text, candidate targets, and capture timestamp.
3. Ask the selected provider for the next single action or a short plan tied to that observation.
4. Validate the action against the policy engine and current observation.
5. Execute one action through the tool gateway.
6. Wait for the UI to settle and collect a fresh observation.
7. Verify the expected state transition. Continue only when the result matches.

If the app changes layout, a target disappears, the action result is ambiguous, or an app blocks access, stop and ask for clarification rather than guessing. Avoid reusing stale screen coordinates.

### 6. Permission and risk policy

Expose granular controls in RAY Settings:

- App launching and navigation.
- Accessibility text reading.
- Screen capture / OCR.
- Continuous microphone session.
- Typing into non-sensitive fields.
- Tap/scroll automation.
- Optional remote AI processing.
- Which apps are allowed for automation.
- Whether an action requires per-action approval.

Default policy:

- Read-only actions may run only while their relevant permission is enabled.
- UI-changing actions must be visible and cancelable; the user can require approval for every action.
- Sending, posting, sharing, deleting, purchasing, payment, account/security changes, and other irreversible or sensitive operations must not be silently executed. Keep strong confirmation or block them according to the action and app context.
- Never read or submit passwords, one-time codes, or other authentication secrets.
- Never hide microphone/screen capture use. Keep visible indicators and a clear stop control.

### 7. Privacy and provider configuration

Local-first remains the default:

- Conversation history and memory stay in app-private storage.
- Cloud providers are optional and disabled until configured by the user.
- Before a request leaves the device, show which provider will receive it and what categories of context will be sent.
- Do not upload screenshots, OCR, memories, or conversation history unless the user enabled that data-sharing mode for the task.
- Redact sensitive screen fields before any permitted remote request.
- Store API credentials only in a protected, encrypted credential store backed by Android Keystore where feasible. Never put keys in source code, logs, Git, exported backups, or crash reports.
- Provide remove-key, disable-provider, clear-remote-context, and local-only controls.

Using OpenAI or Anthropic APIs requires separate API access/credentials; a ChatGPT or Claude consumer subscription must not be represented as automatically including API usage. API usage may incur charges. Keep API providers optional so RAY continues to work in local-only mode.

## Proposed implementation phases

### Phase A — Provider foundation

- Add provider-neutral request/response interfaces.
- Wrap the existing local model without changing its current behavior.
- Add provider settings and protected credential storage.
- Add optional OpenAI and Anthropic adapters behind feature flags.
- Add mocked-provider unit tests for error, timeout, cancellation, and malformed tool-call cases.

### Phase B — Coordinator and collaboration

- Add task/subtask data models and task budgets.
- Add configurable routing rules based on capabilities, privacy, provider availability, and latency.
- Add specialist delegation and one reviewer pass.
- Add bounded result merging and a single user-facing response.
- Keep multi-provider mode off by default until the user enables it.

### Phase C — Dynamic Android operation

- Formalize typed tools and action risk metadata.
- Build a fresh-observation loop around the existing Accessibility service.
- Verify every action and re-plan only from fresh UI state.
- Add cancellation, per-step progress, retries only for safe idempotent actions, and clear failure reports.
- Retain existing visible foreground indicators and permission controls.

### Phase D — Testing and device validation

- Unit-test routing, policy decisions, parsers, and tool schemas.
- Test with mocked providers before any live API call.
- Test app launch, Back/Home, text reading, and harmless field entry on Android 13.
- Test screen capture permission revocation, protected screens, app process death, network loss, provider timeout, malformed outputs, and user cancellation.
- Verify local-only mode does not make network requests.
- Do not call the feature complete until it is built and tested on a real target device.

## Acceptance criteria

- The user can select local-only, OpenAI, Anthropic, or multi-provider modes.
- A disabled or unavailable provider never blocks local commands.
- A complex task can be split, assigned, reviewed, merged, and shown as one task with progress.
- AI-generated actions pass through the same deterministic Android policy gateway.
- RAY observes and verifies the result after each action; stale targets are not reused.
- The user can stop a task and revoke screen/microphone/provider permissions.
- Private screen and memory data are not sent remotely without an explicit enabled setting.
- All provider/API use is optional, documented, and reported transparently.

## Reference documentation

- OpenAI function calling: https://developers.openai.com/api/docs/guides/function-calling
- OpenAI agent orchestration: https://developers.openai.com/api/docs/guides/agents/orchestration
- Anthropic tool use: https://platform.claude.com/docs/en/agents-and-tools/tool-use/overview
- Android AccessibilityService: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- Android MediaProjection: https://developer.android.com/reference/android/media/projection/MediaProjection
