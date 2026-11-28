# Changelog

All notable changes to Dsyphr are recorded here. The project follows semantic
versioning for release tags; Android `versionCode` is derived as
`major × 10000 + minor × 100 + patch`.

## [0.9.99] — 2026-11-29

First feature-complete beta of the redesigned app. `v1.0.0` remains on hold for
public-launch work.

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

- Supabase Auth (email/password and Google PKCE), Postgres, RLS and Realtime.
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
- App tests cover Auth, Home, Chat, Root and Settings ViewModels (29 tests).

### Design

- Quiet Signal dark theme: near-black canvas, violet/fuchsia brand, coral signal
  accent, shared typography, spacing and shapes.
- Redesigned auth, Home, Chat, Settings, language sheet, dialogs and Add contact.
- Shared-axis screen transitions, entrance motion, animated list placement and
  centred loading states.
- Accessibility: 56dp button-role rows, content descriptions, long-press labels
  and non-colour status cues.
- Seven seeded demo profiles and a cropped screenshot set in
  `docs/design/demo/`, also used on the website.

### Build and release

- Signed APK/AAB release workflow with signature verification, checksums and
  draft/tag releases.
- Version defaults moved to `0.9.99` (`versionCode` 999).
- CI builds both apps, runs app and translation tests, and uploads reports.
- Website gallery and social preview updated.

### Known limitations

- Email auto-confirm is still enabled for the beta; custom SMTP, confirmation
  and CAPTCHA are required before public signup.
- Play Console listing and data-safety submission are pending.
- Santali is not exposed yet; 32-bit ABIs are unsupported.
- Translation is automated and may make mistakes.

## Earlier

`v0.1.0` and `v0.1.1` were internal prototypes. They are not representative of
the current architecture or design.
