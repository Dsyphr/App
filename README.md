# Dsyphr

<img src="app/src/main/ic_launcher-playstore.png" width="88" alt="Dsyphr app icon" align="right">

**Chat across languages. Translate on your phone.**

Dsyphr is an Android chat app for people who don't share a first language. Each
person writes in the language they know and reads every incoming message in the
language they chose. Translation runs **on-device with IndicTrans2** — message
text is not sent to a translation API.

[Website](https://dsyphr.github.io) · [Request access](mailto:dsyphr7@gmail.com?subject=Dsyphr%20closed%20beta%20access) · [Design gallery](docs/design/README.md) · [Report an issue](https://github.com/Dsyphr/App/issues)

[![Translation CI](https://github.com/Dsyphr/App/actions/workflows/translation-ci.yml/badge.svg)](https://github.com/Dsyphr/App/actions/workflows/translation-ci.yml)
[![Quality](https://github.com/Dsyphr/App/actions/workflows/quality.yml/badge.svg)](https://github.com/Dsyphr/App/actions/workflows/quality.yml)
[![Release](https://github.com/Dsyphr/App/actions/workflows/release.yml/badge.svg)](https://github.com/Dsyphr/App/actions/workflows/release.yml)
[![Version](https://img.shields.io/badge/version-1.0.11--closed%20beta-c026d3)](CHANGELOG.md)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

> **Status:** `v1.0.11` closed beta, published as a signed APK. Google OAuth stays
> in **Testing**, so only the Google accounts on the test-user list can sign in.
> This is not a public launch. Play Store is out of scope.

## Screens

| Home | Translated chat | Romanized chat | Language picker |
|:--:|:--:|:--:|:--:|
| <img src="docs/design/demo/home.png" width="220" alt="Home with six conversations"> | <img src="docs/design/demo/chat.png" width="220" alt="Malayalam chat translated into Hindi, with View original links"> | <img src="docs/design/demo/chat-romanized.png" width="220" alt="Romanized Tamil chat with a may-be-less-accurate note and View original links"> | <img src="docs/design/demo/languages.png" width="220" alt="Searchable language picker"> |

More screens — settings, add contact, sign in and the onboarding flow — are in
[`docs/design/demo/`](docs/design/demo/).

## Install (invited testers)

1. Download `Dsyphr.apk` or the versioned `Dsyphr-1.0.11.apk` from the
   [latest release](https://github.com/Dsyphr/App/releases/latest).
2. Compare it with `SHA256SUMS` from the same release.
3. Allow installation from the browser/file manager, and uninstall any debug
   build first because it uses a different signing key.
4. Requires Android 8.0+ on `arm64-v8a` or `x86_64`, and about 1.1 GB free for
   installation plus model setup.

The APK is about 560 MB because both translation directions and the IndicXlit
model are bundled. The first translation copies about 516 MB of IndicTrans2
models plus 13 MB of IndicXlit into app storage; after that everything is
offline. The APK is signed with the Dsyphr upload key. No Play Store account is needed.
FCM push and the native Credential Manager account picker use Google Play
services; without them, the browser OAuth fallback is used.

`v1.0.3` introduced the in-app updater. Install it once; later
releases arrive from **Settings → Updates** or the automatic prompt. Existing
installs receive a slim update APK and keep the models already on the phone.

## What it does

### Conversations

- One-to-one chats, contacts added by username.
- Realtime delivery through Supabase Realtime, with a paginated history
  (40 messages per page).
- Sent/read receipts, unread handling, in-conversation search, block/report and a Settings blocklist.
- Conversation search on Home across the latest message.
- FCM notifications; tapping one opens the matching chat, including from a cold
  start.

### Updates

- In-app update check against the latest signed release manifest (`latest.json`).
- New installs use the full APK with both models; existing installs receive a
  slim update APK and keep the models already on the phone.
- Checks and prompts run on Wi-Fi only by default. The **Settings → Updates →
  Wi-Fi only** switch allows mobile data.
- Downloads are SHA-256 and signer verified before Android’s installer opens.
- After an update, the first app launch shows a “What’s new” prompt.

### On-device translation

- **21 Indic languages + English**, exposed through a searchable picker in
  Settings and stored per profile.
- IndicTrans2 200M distilled, INT8 ONNX, running through ONNX Runtime Android.
- Any Indic↔Indic pair pivots through English; English↔Indic uses one direction
  model at a time.
- Both IndicTrans2 INT8 directions and the IndicXlit INT8 bundle ship inside the
  release APK. First use copies them into app-private storage; translation is
  offline from then on. Debug builds can fall back to resumable,
  SHA-256-verified downloads from Hugging Face.
- Batch translation with progress, an LRU cache, and background English-pivot
  writes so sending never waits for the model.
- Romanized Indic input is transliterated on-device with bundled IndicXlit
  before translation. Received translations from romanized text show a
  **“may be less accurate”** caveat, because the output is not a guarantee.
- Long-press a bubble, or use **View original** / **View translation**, to
  compare the translation with the text that was typed.
- **Settings → Diagnostics (beta)** shows translation latency, decoder
  log-probability/margin, JVM and native heap, and available RAM. No message
  text is logged.

### Accounts and privacy

- Google sign-in only. The native Credential Manager account picker is used when `GOOGLE_WEB_CLIENT_ID` is configured; otherwise the app falls back to Supabase's browser OAuth flow. Google verifies the email address, so there are no passwords, SMTP or confirmation links.
- Invite-only access. People can request a place at `dsyphr7@gmail.com`; the Google OAuth test-user list is the gate.
- First-run welcome with an explicit **18+** and Terms/Privacy gate before Google sign-in. The gate is shown once per install and recorded locally.
- Supabase Auth + Postgres + row-level security + Realtime.
- Account and data deletion from the app or the public website.
- No ads, analytics, crash-reporting SDK or data sale.
- RLS plus immutability triggers protect profiles and message content; only the
  publishable Supabase key ships in the app.

## Language support

Assamese, Bengali, Bodo, Dogri, Gujarati, Hindi, Kannada, Kashmiri, Konkani,
Maithili, Malayalam, Manipuri, Marathi, Nepali, Odia, Punjabi, Sanskrit, Sindhi,
Tamil, Telugu and Urdu — plus English.

Hindi, the other Devanagari-script languages and Urdu are processed natively.
Bengali, Assamese, Manipuri (Bengali script), Gujarati, Gurmukhi, Odia, Tamil,
Telugu, Kannada and Malayalam use the Deva↔script transliteration path that
IndicTrans2 expects. Santali (Ol Chiki) is supported by the model but not
exposed yet; it needs a dedicated transliteration table.

## Architecture

```mermaid
flowchart LR
  subgraph Android
    UI[Jetpack Compose screens] --> VM[Per-screen ViewModels]
    VM --> REPO[Repositories]
    VM --> TM[TranslationManager]
    TM --> IT2[IndicTrans2 INT8<br/>ONNX Runtime]
    REPO --> LOCAL[(Session + caches)]
  end
  REPO <--> SB[(Supabase<br/>Auth · Postgres · RLS · Realtime)]
  SB --> EF[Edge Functions<br/>delete-account · send-push]
  EF --> FCM[Firebase Cloud Messaging]
  FCM --> UI
```

- **MVVM with manual dependency injection.** `AppContainer` wires repositories,
  auth, push and translation; there is no Hilt or Koin.
- **Unidirectional state.** Each screen exposes a `StateFlow<UiState>` and
  consumes events from the repository layer.
- **Repository interfaces** keep ViewModels testable with fakes.
- **Compose Navigation** with shared-axis transitions and deep-link handling in
  `RootViewModel`.
- **Quiet Signal design system** — near-black canvas, violet/fuchsia brand,
  shared components, with System/Light/Dark appearance.

### Modules

| Module | Type | Purpose |
|---|---|---|
| `:app` | Android app | Chat, auth, settings, notifications, Supabase client |
| `:translation-core` | Kotlin/JVM | Tokenizer, Indic pre/post-processing, IndicXlit engine, ONNX engine, downloader, cache |
| `:translation-android` | Android library | Model manifest/state, bundled installer, Xlit assets, `IndicTranslationManager` |

### Project layout

```text
app/src/main/java/io/github/dsyphr/
  data/            Supabase provider, DTOs, repositories
  di/              AppContainer
  screens/         Compose screens (home, chat, auth, settings)
  ui/              ViewModels, theme, shared components
  MainActivity.kt  NavHost, session gate, notification routing
  DsyphrMessagingService.kt
docs/              translation, FCM, Play data safety, design system, screenshots
supabase/          migrations, Edge Functions, backend setup
translation-*/     translation engine modules
```

## Tech stack

| Layer | Technology |
|---|---|
| Build | AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21, JDK 17 |
| SDK | compileSdk 37.2 (preview), targetSdk 36, minSdk 26 |
| UI | Jetpack Compose, Material 3, Navigation Compose |
| Translation | IndicTrans2 200M INT8 + IndicXlit INT8, ONNX Runtime 1.32.0 |
| Tokenisation | Pure-Kotlin SentencePiece BPE + Indic normalisation/transliteration |
| Backend | Supabase Auth, Postgres, RLS, Realtime, Edge Functions |
| Push | Firebase Cloud Messaging (the only Firebase component) |
| Serialisation / HTTP | Kotlinx Serialization, Ktor |

The apps ship `arm64-v8a` and `x86_64` only; the 200M model path does not
support 32-bit processes.

## Getting started

### Requirements

- JDK 17+
- Android SDK **platform 37.2** and **build-tools 37.0.0** (preview channel)
- An arm64 device or emulator for real translation; the UI and tests build
  without models

```bash
yes | sdkmanager --licenses
sdkmanager --channel=3 "platforms;android-37.2" "build-tools;37.0.0"
```

### Build and test

```bash
git clone https://github.com/Dsyphr/App.git
cd App

# App unit/integration tests (51 tests)
./gradlew :app:testDebugUnitTest

# Tokenizer, preprocessor and Xlit gate tests (model tests skip without bundles)
./gradlew :translation-core:test
./gradlew :translation-android:testDebugUnitTest

# Chat app
./gradlew :app:assembleDebug
```

Real ONNX parity tests run when `IT2_MODEL_DIR` points at `indic_en/` and
`en_indic/` bundles:

```bash
IT2_MODEL_DIR=/path/to/models ./gradlew :translation-core:test
```

To build a release APK with both model directions bundled:

```bash
IT2_MODEL_DIR=/path/to/models ./gradlew :app:assembleRelease \
  -PbundleModels=true -Pit2ModelsDir=/path/to/models
```

`IT2_MODEL_DIR` may contain `indic-en/` and `en-indic/` or the underscore
variants. The build refuses to start if `-PbundleModels=true` is set without a
model directory.

### Configuration

The app compiles with the project's public Supabase URL and publishable key.
Override anything in the git-ignored `local.properties` (or CI environment):

```properties
SUPABASE_URL=https://<project>.supabase.co
SUPABASE_PUBLISHABLE_KEY=sb_publishable_...
GOOGLE_WEB_CLIENT_ID=<web-client-id>.apps.googleusercontent.com
VERSION_CODE=10011
VERSION_NAME=1.0.11
```

FCM is optional at build time. Put `app/google-services.json` in place (or set
the `GOOGLE_SERVICES_JSON` CI secret) to enable push. The app builds and runs
without it.

> Never commit the Supabase **secret** key, the Firebase service-account JSON,
> the keystore or its passwords. The publishable key is public by design; RLS
> still protects every row.

### Backend setup

See [supabase/README.md](supabase/README.md) for the full walkthrough:

1. Apply `supabase/migrations/` from `main` with the **Apply Supabase
   migrations** workflow (or the CLI).
2. Enable Google auth and add `io.github.dsyphr://login-callback` to the
   redirect allow list. Keep the OAuth consent screen in **Testing** and add
   invited accounts as test users. Add an Android OAuth client for
   `io.github.dsyphr`, then put the web client ID in `GOOGLE_WEB_CLIENT_ID`.
3. Disable the Email provider and apply **Enable Google-only auth** from
   `main`.
4. Deploy the `delete-account` and `send-push` Edge Functions.
5. Create the `messages` INSERT webhook and configure FCM following
   [docs/fcm-setup.md](docs/fcm-setup.md).

Migrations are immutable once applied: add a new timestamped file instead of
editing an old one, and only run the workflow from `main`.

## Translation

The release APK bundles both directions: ~234 MB (Indic→English) and ~282 MB
(English→Indic). On first use the app copies and SHA-256-verifies them into
app-private storage; later runs are offline. Development builds without bundled
assets fall back to the same resumable downloader.

| Case | Measured |
|---|---|
| Hindi→English, short sentence (JVM, warm) | ~105 ms |
| English→Hindi, short sentence (JVM, warm) | ~105 ms |
| Bengali→English, short sentence (JVM, warm) | ~80 ms |
| Hindi→English, 3-line message (Redmi Note 11) | ~498 ms |
| English→Hindi, single sentence (Redmi Note 11) | ~236 ms |
| Romanized Hindi→English, first message (Redmi Note 11) | ~3.07 s (includes model/Xlit load) |
| Romanized Hindi→English, next message (Redmi Note 11) | ~292 ms |
| Both directions loaded (Redmi Note 11) | ~866 MB PSS |

The pipeline, export workflow, parity checks and limitations are documented in
[docs/translation.md](docs/translation.md). Model credits and the full MIT
notices are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The checked-in manifest points at
the published INT8 bundle; the export workflow can rebuild and verify it from
the gated AI4Bharat weights.

## Design system

The **Quiet Signal** theme now supports **System, Light and Dark** from
Settings → Appearance. Dark remains the primary canvas; the light palette uses
warm near-white surfaces, dark text and the same violet/fuchsia brand. Dynamic
colour is disabled and system bars follow the selected theme. Shared primitives
live in `ui/theme/` and `ui/components/`; motion and accessibility rules are in
[docs/design/README.md](docs/design/README.md).

## CI and release

| Workflow | Trigger | What it does |
|---|---|---|
| `translation-ci.yml` | push / PR | Core + translation-android + app tests, debug APK; docs-only changes skip the build |
| `quality.yml` | push / PR | Spotless/ktlint, Android Lint, migration replay lint, Python compile |
| `onnx-parity.yml` | manual | Real INT8 ONNX parity tests with cached bundles |
| `export-models.yml` | manual | Exports, quantises, benchmarks and publishes ONNX bundles |
| `release.yml` | manual, `main` only | Signed full + slim APKs, AAB, model checks, `latest.json`, checksums, GitHub Release |
| `supabase-migrate.yml` | manual, `main` only | Applies migrations via the Management API |
| `supabase-functions.yml` | manual | Deploys `delete-account` or `send-push` |
| `supabase-google-only.yml` | manual, `main` only | Disables the Email provider after Google is verified |
| `supabase-rate-limits.yml` | manual, `main` only | Applies the hosted Auth rate limits |

### Versioning

`versionCode = major × 10000 + minor × 100 + patch`.

| Tag | versionName | versionCode |
|---|---|---|
| `v0.9.99` | `0.9.99` | `999` |
| `v1.0.0` | `1.0.0` | `10000` |
| `v1.0.1` | `1.0.1` | `10001` |
| `v1.0.2` | `1.0.2` | `10002` |
| `v1.0.3` | `1.0.3` | `10003` |
| `v1.0.4` | `1.0.4` | `10004` |
| `v1.0.5` | `1.0.5` | `10005` |
| `v1.0.6` | `1.0.6` | `10006` |
| `v1.0.7` | `1.0.7` | `10007` |
| `v1.0.8` | `1.0.8` | `10008` |
| `v1.0.9` | `1.0.9` | `10009` |
| `v1.0.10` | `1.0.10` | `10010` |
| `v1.0.11` | `1.0.11` | `10011` |
| `v1.0.99` | `1.0.99` | `10099` |
| `v1.1.0` | `1.1.0` | `10100` |

`v0.1.x` was the early prototype line. `v0.9.99` was the previous beta;
**`v1.0.11` is the current closed beta** and is not a public launch.

Local signed build:

```bash
VERSION_CODE=10011 VERSION_NAME=1.0.11 \
GOOGLE_WEB_CLIENT_ID=<web-client-id>.apps.googleusercontent.com \
RELEASE_KEYSTORE_PATH=/path/to/upload.jks \
RELEASE_KEYSTORE_PASSWORD="$(cat /path/to/password)" \
RELEASE_KEY_ALIAS=dsyphr \
RELEASE_KEY_PASSWORD="$(cat /path/to/password)" \
./gradlew :app:assembleRelease :app:bundleRelease
```

Keystore custody, GitHub secrets and the release verification steps are in
[RELEASE_SIGNING.md](RELEASE_SIGNING.md). The full signed APK is the
closed-beta distribution artifact. Play Store submission is intentionally deferred, so the
AAB is built and retained but not uploaded to Play as part of 1.0.

Supabase limits, FCM fan-out and the launch checklist are covered in
[docs/rate-limits.md](docs/rate-limits.md).

## Roadmap

`v1.0.11` is the current closed beta. Next work is focused on voice and privacy:

- **End-to-end encryption** — target `1.0.99`; launch target `1.1.0`. See
  [docs/e2ee.md](docs/e2ee.md) for the accepted design: libsignal, one device,
  history reset, metadata unchanged and report-selected excerpts.
- **Voice translation** — on-device ASR and TTS so people can speak instead of
  type, keeping the same local-only pipeline.
- Play Store listing and AAB submission
- Play Integrity-gated signup if abuse appears
- Santali (Ol Chiki) transliteration
- Date dividers and a full TalkBack/font-scale pass
- Screenshot/UI regression tests
- Richer message search across the full server history

Play Store, public signup and CAPTCHA stay in the later backlog. Google handles
email verification, so no sending domain, SMTP or Resend is needed.

## Documentation

| Document | Contents |
|---|---|
| [supabase/README.md](supabase/README.md) | Schema, RLS, auth, Edge Functions, webhooks |
| [docs/translation.md](docs/translation.md) | Model pipeline, export, parity, performance |
| [docs/fcm-setup.md](docs/fcm-setup.md) | Firebase project, service account, testing |
| [docs/rate-limits.md](docs/rate-limits.md) | Auth, message, Edge Function and FCM limits |
| [docs/play-data-safety.md](docs/play-data-safety.md) | Future Play data-safety answers |
| [docs/design/README.md](docs/design/README.md) | Tokens, components, motion, screenshots |
| [docs/design/onboarding.md](docs/design/onboarding.md) | First-run flow, copy, age/terms gate |
| [RELEASE_SIGNING.md](RELEASE_SIGNING.md) | Keystore custody, secrets, release verification |
| [CHANGELOG.md](CHANGELOG.md) | Release history |
| [tools/build_update_manifest.py](tools/build_update_manifest.py) | Generates `latest.json` for in-app updates |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | AI4Bharat IndicTrans2, IndicXlit, wordfreq, ONNX Runtime and library notices |
| [AGENTS.md](AGENTS.md) | Operating policy for coding agents |
| [docs/e2ee.md](docs/e2ee.md) | End-to-end encryption design and migration plan |
| [docs/evaluation/README.md](docs/evaluation/README.md) | Messy chat, PHINC, FLORES and Dakshina evaluation, BLEU/chrF++ and error analysis |
| [docs/xlit.md](docs/xlit.md) | Romanized input, IndicXlit evaluation and integration |

## Limitations

- The full APK is about 560 MB because the models are bundled; the first load
  adds 1–3 s. On-device latency is roughly 0.5–2 s per short message.
- INT8 quantisation is lossy; parity reports are produced by the export
  workflow.
- Santali is not exposed yet; 32-bit ABIs are unsupported.
- Google is the only sign-in provider in 1.0. People without a Google account
  cannot create an account yet; additional OAuth providers are a later change.
- The native account picker needs Google Play services and an Android OAuth
  client. Without those, the browser OAuth flow remains the fallback.
- The 1.0.x APK ships with the auth limits and traffic guards from
  `docs/rate-limits.md` applied; keep them in place for new clients.
- Translation is automated and can make mistakes; it is not suitable for legal,
  medical or safety-critical communication.

## Contributing

Issues and pull requests are welcome. Keep changes on a branch, run
`:app:testDebugUnitTest` and `:translation-core:test`, and avoid committing
credentials or generated model files. Database changes go in a new migration
file; never edit an applied one.

## License and copyright

GPL-3.0 — see [LICENSE](LICENSE). IndicTrans2 and the ONNX export are MIT; see
[docs/translation.md](docs/translation.md) and
`translation-core/src/main/resources/it2/ATTRIBUTION.txt`.

Copyright (C) 2026 Animesh Pathak and Aarav Singh. Dsyphr is a project name used
by Animesh Pathak and Aarav Singh; it is not a separate legal entity. See
[COPYRIGHT](COPYRIGHT).
