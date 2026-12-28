# RAY AI 0.11.0 preview — test guide

This is a **preview build**, not a production release. It was built by GitHub Actions from the `feat/multi-agent-android-operator` branch. Android 13 physical-device testing is still required.

## Before installing

- Keep the existing RAY installation if you want to check whether Android accepts the update. If installation reports a signature conflict, do not uninstall your current working copy until you have exported anything important; an uninstall may erase app-local chat and memory data.
- Ensure there is enough free storage for the APK and the optional local model.
- The APK is a debug build. Do not treat it as a signed public release.

## First test — local-only mode

1. Install and open RAY AI.
2. Go to Settings → AI หลายค่าย and check that **Local AI เท่านั้น** is selected.
3. Confirm the three remote sharing switches are off: screen text, memories, and chat history.
4. Open the Local AI section. Download the model using Wi-Fi if needed. The current model download is approximately 345 MB.
5. Load the model and ask simple Thai questions. Test a short follow-up to check local conversational continuity.
6. Try voice output using the test-voice button.

Local-only mode does not require provider API credentials and does not call the new OpenAI/Anthropic API adapters.

## Second test — Android controls

Enable Accessibility only after reviewing the permission description and approving the use.

Test harmless actions first:

- Open an installed app by its displayed name.
- Return to Home and navigate Back.
- Read accessible screen text in an app that exposes text to Android.
- Scroll a page.
- Type harmless text into a normal search box, using the visible RAY confirmation.

Do not test with passwords, one-time codes, payments, purchases, deletion, account-security changes, or sending/posting/sharing private information. Some apps and protected windows intentionally hide their controls or text from Accessibility.

## Third test — voice and screen text

1. Turn on **ฟังคำสั่งเสียงต่อเนื่อง** from the visible RAY app.
2. Confirm Android displays the ongoing microphone notification.
3. Speak a harmless command and confirm RAY responds without requiring Send.
4. Turn listening off and confirm the notification/session stops.
5. Enable automatic screen-text monitoring only when needed. Confirm RAY sees only text exposed through Accessibility; do not assume this is full visual understanding.

## Fourth test — optional cloud providers

Cloud API use is optional. API keys are not included in the APK.

Only configure cloud providers with an authorized adult's help and approval of any possible API charges. Do not paste API keys into ChatGPT, GitHub, screenshots, or bug reports. Enter keys only into the masked fields inside RAY Settings.

1. Start with one provider (OpenAI or Claude), not collaborative mode.
2. Confirm the default mode remains Local-only until you explicitly select a cloud mode.
3. Keep screen text, memories, and conversation-history sharing off for the first test.
4. Send a short, non-private text prompt.
5. If the request fails, record only the error status. Never include or screenshot the API key.

The preview defaults to `gpt-6-luna` for OpenAI and `claude-sonnet-5-5` for Claude; model IDs are editable. Actual availability depends on the provider account.

## Fifth test — collaborative mode

Use only after a single provider has been confirmed by an authorized adult.

- Save both provider keys inside the app.
- Select **ChatGPT + Claude ร่วมมือกัน**.
- For coding-related prompts, the first-pass router asks Claude to draft and OpenAI to review; for other prompts, it asks OpenAI to draft and Claude to review.
- A third request asks the lead model to synthesize the result.
- Each collaborative user request can therefore trigger up to three API calls. Each continuation of an adaptive device task can trigger another collaborative round.

This is a simple keyword-based task router, not a measured capability benchmark. Review API usage limits before using this mode.

## Current known limitations

- The cloud providers receive text prompts. This preview does not send raw screenshots to cloud vision models.
- Screen context shared to cloud is limited to text/OCR exposed by Android and is off by default.
- RAY action output must pass its existing parser, allowlist, Accessibility service, and confirmation flow.
- Accessibility cannot control every application or protected screen.
- Per-task capability benchmarks, dynamic cloud vision, comprehensive cancellation/retry handling, and physical-device validation are not complete.

## Useful feedback to record

When reporting a problem, record:

- RAY version shown by the build: 0.11.0 preview.
- Phone model and Android version.
- Which test section you were performing.
- The harmless command used.
- What you expected and what actually happened.
- The exact error text, with all API keys and personal information removed.

Do not include screen recordings containing private messages, account details, passwords, one-time codes, or other sensitive information.
