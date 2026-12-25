# RAY AI roadmap

This roadmap tracks implemented work and does not mark future capabilities as complete.

## Milestone 0 — Android foundation

- [x] Android application module and Compose UI
- [x] Local chat persistence
- [x] User-managed local memory
- [x] Offline fallback response engine
- [x] Push-to-talk speech recognition entry point
- [x] Android text-to-speech output
- [x] Skills status screen and settings
- [x] CI workflow for unit tests and debug APK

## Milestone 1 — Stability and usability

- [ ] Confirm CI build is green
- [ ] Install on Android 13 device and test Thai input/output
- [ ] Handle process recreation and corrupted local storage
- [ ] Add chat search, edit/delete memory, export and erase-all controls
- [ ] Add UI and persistence tests

## Milestone 2 — Real assistant brain

- [ ] Define typed Skill API and planner/executor boundary
- [ ] Add optional local model adapter behind a provider interface
- [ ] Benchmark small quantized models before selecting one
- [ ] Add bounded context retrieval and prompt-injection defenses
- [ ] Add task status, cancellation, timeout and verification

## Milestone 3 — Language features

- [ ] On-device text translation with explicitly managed language packs
- [ ] Language detection and per-language preferences
- [ ] Caption UI for user-provided audio
- [ ] Test offline speech recognition support by device and locale

## Milestone 4 — Android integrations

- [ ] Notification reminders with user-controlled schedule
- [ ] Accessibility integration only for declared, user-enabled use cases
- [ ] Screen text assistance using explicit Android-supported permission
- [ ] Screen/audio capture fallback when source apps allow it
- [ ] Confirmation before external or irreversible actions

## Milestone 5 — Online skills and expansion

- [ ] Web search and current-news skill with citations and timestamps
- [ ] Optional online AI provider with explicit privacy controls
- [ ] User-configured news topics and alert frequency
- [ ] Backup and restore with encryption
- [ ] Windows client and shared skill contracts
