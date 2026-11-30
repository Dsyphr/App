# Changelog

All notable changes to Dsyphr are recorded here. The project follows semantic
versioning for release tags; Android `versionCode` is derived as
`major × 10000 + minor × 100 + patch`.

## [1.0.11] — 2026-11-30 — “Translations improvement”

### Translation quality

- Transliterate romanized Indic input on-device with the bundled IndicXlit INT8
  model before translation. URLs, emails, handles, hashtags and common English
  words stay intact. Native-script text is unchanged.
- On a frozen 200-row PHINC test set the pre-pass gains **+3.24 BLEU
  [+1.80, +4.71] / +7.13 chrF++ [+5.44, +8.86]**, cuts copy-through from
  49 to 1, and keeps 180/183 protected tokens. The synthetic chat set's 9
  romanized segments improve from 3.61 to 31.76 BLEU, but that row is too small
  to headline.
- Add PHINC (dev/validation/test), FLORES-200, IN22-Conv and Dakshina
  evaluation tooling, bootstrap intervals, and an INT8-vs-FP32 control
  (−0.30 BLEU, 95% CI −0.94 to +0.46, on 300 seeded FLORES segments).
- Run the full 6,072-segment FLORES devtest (36.09 BLEU / 55.56 chrF++),
  fix CSV quote handling that silently merged rows, and guard every loader
  with an expected row count.
- Repair contraction/time detokenisation (`I 'm`, `9: 30`) and add a
  degenerate-repetition guard; chat base rises 31.54 → 32.43 BLEU.
- Evaluate decoder mean log-probability and top-2 margin as quality signals.
  They do not generalise: held-out PHINC test AUC is 0.49 / 0.44, and a combined
  rule only reaches high recall by flagging almost every message. Keep both as
  diagnostics, not as a user-facing confidence score.

### Translation experience

- Show a category-level disclaimer under received translations whose source was
  romanized: “Translated from romanized text, may be less accurate.” The
  classification uses the stored original body and English pivot, so it survives
  reloads and does not depend on decoder confidence.
- Add a visible **View original** action to every received translation, and
  **View translation** to switch back. Long-press still works.
- Add **Settings → Diagnostics (beta)** with last/average translation latency,
  decoder log-prob, top-2 margin, JVM heap, native heap and available RAM. The
  `DsyphrPerf` log line contains no message text or identifiers.

### Fixed

- Fix the blank window after pressing Back with the keyboard open. Back now
  dismisses the IME first, then navigates; predictive back is enabled and the
  chat remains rendered when the keyboard closes.

## [1.0.10] — 2026-11-30

### Translation quality

- Preserve emoji and URL/email tokens with placeholders through translation,
  including the two-hop Indic→Indic pivot.
- Add a “Check translation” marker in chat for likely low-confidence output:
  copied pivots, Latin-heavy Indic output, or implausible length changes.
- Expand the messy chat evaluation to 64 segments and document BLEU/chrF++,
  preservation checks and error types; 44 app tests.

## [1.0.9] — 2026-11-30

### Fixed

- Do not start translation or model downloads before the profile language is
  known. An English profile opening a chat could briefly use the default Hindi
  language and trigger an unnecessary translation model download.
- Added a regression test for the English-profile path; 40 app tests.

## [1.0.8] — 2026-11-29

### Fixed

- Keep the downloaded update pending after opening Android’s installer, so
  cancelling the install does not discard the “Ready to install” state.
- Show the correct slim-update explanation for English profiles.
- Attach the FileProvider URI to ClipData so OEM installer resolvers receive the
  read grant.

## [1.0.7] — 2026-11-29

### Maintenance

- Remove downloaded update APKs from app-private storage after a day, keeping
  the pending/verified update.
- Make the whole **Wi-Fi only** row toggle once, without a duplicated switch
  gesture.

## [1.0.6] — 2026-11-29

### Fixed

- Choose the slim update APK for English-language profiles, which do not need
  either translation model. Indic-language profiles still use the full APK
  unless both model directions are already installed.
- Added an English-profile regression test; 39 app tests.

## [1.0.5] — 2026-11-29

### Fixed

- Bust GitHub’s cached `latest/download` redirect when checking for updates so
  a newly published release is visible immediately.

## [1.0.4] — 2026-11-29

### Fixed

- Make the updater's model-presence check size-based instead of hashing both
  bundled model sets on every check. Full SHA-256 verification still runs when
  a model is loaded.

## [1.0.3] — 2026-11-29

### Updates

- Add in-app update checks against the signed release manifest (`latest.json`).
- Publish a full APK for new installs and a slim update APK for existing installs;
  slim updates reuse the models already in app storage.
- Update checks, prompts and downloads are Wi-Fi-only by default, with a
  **Settings → Updates** switch to allow mobile data.
- Verify SHA-256 and the APK signing certificate before opening Android’s
  installer.
- Show a “What’s new” prompt on the first launch after an update.

### Quality

- Add regression tests for update artifact selection (38 app tests).

## [1.0.2] — 2026-11-29

### Credits and licences

- Add the full AI4Bharat IndicTrans2 MIT notice and ONNX Runtime notice to the
  app assets, repository and `/licenses/` page.
- Add **Settings → Licences and credits** in the app.
- Add the agent operating policy in `AGENTS.md`.

## [1.0.1] — 2026-11-29

### Translation

- Both INT8 model directions (about 516 MB) now ship inside the release APK.
  First run copies and SHA-256-verifies them into app-private storage, so no
  model download or Hugging Face request is needed.
- Development builds without bundled assets keep the resumable downloader as a
  fallback.

### Fixed

- Create the direct-message chat row when a conversation opens and retry it
  before sending, fixing “Failed to send message” for contacts added after the
  test-data cleanup.
- Added regression tests for chat creation; 32 app tests.

## [1.0.0] — 2026-11-29

Closed, invite-only beta distributed as a signed APK.

### Access and onboarding

- Google-only sign-in through the native Android account picker, with Supabase
  browser OAuth as a fallback.
- Google OAuth remains in **Testing**; the test-user list is the access gate.
- First-run onboarding with explicit 18+ and Terms/Privacy confirmation.
- System, Light and Dark appearance modes, persisted locally.

### Safety and security

- Block and report from any chat; Settings → Privacy & safety blocklist with
  unblock.
- Server-side blocks reject messages in either direction and hide the pair.
- Canonical chat IDs, server-stamped message timestamps, encrypted Supabase
  sessions, no app-data backup/transfer, fail-closed push webhook, and private
  lock-screen notifications.

### Quality

- 30 app tests; translation tests in CI.
- Keyboard-safe chat/Add contact, centred empty chat state, themed overflow menu
  and dialogs, unread dots, AA contrast, dark/light system bars.
- Updated website privacy, terms, support and deletion pages for the closed
  Google-only beta.
- Added an access-request path by email while keeping invited access very
  limited.
- Throttled abuse reports to 10 per reporter per rolling hour with server
  timestamps.
- Spotless/ktlint formatting, Android Lint and the website's HTML, CSS and link
  checks run in CI.

## [0.9.99] — 2026-11-29

First feature-complete beta of the redesigned app. `v1.0.0` follows as the
closed, invite-only beta.

### Translation

- On-device IndicTrans2 200M INT8 through ONNX Runtime for 21 Indic languages
  plus English.
- Per-profile chat language with a searchable picker; incoming messages are
  translated in batches and cached.
- Resumable, SHA-256-verified model downloads from Hugging Face; offline after
  first download.
- English-pivot writes happen in the background, so sending never waits for the
  model.
- Long-press a message to reveal the original text.

### Chat and accounts

- Supabase Auth with Google OAuth only (PKCE), Postgres, RLS and Realtime.
- One-to-one chats, contacts by username, 40-message pages, in-conversation
  search and Home conversation search.
- Sent/read receipts and unread handling.
- FCM push notifications with notification-tap and cold-start routing to the
  correct chat.
- In-app account deletion through the `delete-account` Edge Function.

### Architecture

- MVVM with per-screen ViewModels and `StateFlow` UI state.
- Manual `AppContainer` dependency injection.
- Repository interfaces for testable auth, chat, contacts, profile and push
  flows.
- App tests cover Auth, Home, Chat, Root and Settings ViewModels (30 tests).

### Design

- Two-step first-run onboarding with value props, an explicit 18+ confirmation,
  Terms/Privacy acceptance and a locally recorded completion state.
- Quiet Signal dark theme: near-black canvas, violet/fuchsia brand, coral signal
  accent, shared typography, spacing and shapes.
- Redesigned auth, Home, Chat, Settings, language sheet, dialogs and Add contact.
- Shared-axis screen transitions, entrance motion, animated list placement and
  centred loading states.
- Accessibility: 56dp button-role rows, content descriptions, long-press labels
  and non-colour status cues.
- Seven seeded demo profiles and a cropped screenshot set in
  `docs/design/demo/`, also used on the website.

### Build, distribution and traffic

- Signed APK/AAB release workflow with signature verification, checksums and
  draft/tag releases. The signed APK is the 1.0 distribution artifact via
  GitHub Releases; Play Store submission is deferred.
- Version defaults moved to `0.9.99` (`versionCode` 999).
- CI builds the chat app, runs app and translation tests, and uploads reports.
- Removed the standalone `:translation-demo` module and its CI build; the
  production app is the only Android application.
- Supabase Auth rate limits are applied by workflow; Google is the only
  sign-in provider, so no SMTP, sending domain or confirmation email is needed.
- A database migration caps messages at 60 per sender per minute and keeps the
  10 newest device tokens per user.
- Chat IDs must match their member pair; message timestamps are server-set so a
  modified client cannot backdate around the rate limit.
- Android backup and device-transfer extraction are disabled for app data,
  keeping Supabase session tokens out of backups.
- Supabase sessions now use AES-GCM encrypted SharedPreferences; the legacy
  plaintext session file is removed on upgrade.
- FCM messages are data-only and render a private lock-screen notification with
  a generic public version.
- Home shows an unread dot for the latest incoming message.
- Fixed a cold-start crash where navigation ran before the NavHost was set.
- FCM webhooks fail closed when `WEBHOOK_SECRET` is missing.
- FCM fan-out is capped at 10 tokens, 5 concurrent sends and a 10s timeout;
  transient 429/5xx responses keep the token.
- FCM token registration is debounced to once per 24h unless the token rotates.
- Email/password signup, login, confirmation resend and the signup screen were
  removed; the login screen is a single Google action.
- Added native Google sign-in through Credential Manager (ID token + nonce),
  with Supabase's browser OAuth as a fallback.
- Replaced the violet button with a white, four-colour-G Google sign-in button
  for clear contrast and recognition.
- Accessibility pass: chat composer and Add contact respect the keyboard inset;
  chat bubbles expose sender/translation/read state and a dynamic original-text
  action; error banners announce; muted text and control outlines now clear AA;
  Settings has a back arrow; timestamps are locale-aware; long names ellipsize.
- Dark platform theme prevents light system bars/splash on dark mode.
- Added System / Light / Dark appearance selection with theme-aware semantic
  colours, a branded appearance sheet, and system-bar icon switching.
- Website gallery and social preview updated.

### Known limitations

- Google is the only sign-in provider; people without a Google account cannot
  create an account in 1.0. The native picker needs Play services and an
  Android OAuth client; without them the browser flow is used.
- Play Store listing is deferred until after 1.0; signed APKs ship through
  GitHub Releases.
- CAPTCHA is deferred because Supabase's global toggle needs a native token on
  sign-in, and the current Kotlin client does not send one. Rate limits are the
  1.0 gate.
- Santali is not exposed yet; 32-bit ABIs are unsupported.
- Translation is automated and may make mistakes.

## Earlier

`v0.1.0` and `v0.1.1` were internal prototypes. They are not representative of
the current architecture or design.
