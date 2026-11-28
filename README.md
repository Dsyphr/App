# Dsyphr — multilingual chat

<img src="app/src/main/ic_launcher-playstore.png" width="96" alt="Dsyphr app icon" align="right">

Dsyphr is an Android chat app where each person reads messages in their own
language. Translation now runs **on-device with IndicTrans2 (INT8 ONNX)** over
ONNX Runtime, so the conversation itself never goes to a translation service.

## What works now

- On-device translation for **21 Indic languages plus English** through an
  English pivot. Each user chooses their chat language in Settings.
- `:translation-demo` APK for standalone translation/benchmarking, with single
  and sequential batch translation and progress reporting.
- Resumable, SHA-256-verified model downloads from Hugging Face.
- The chat UI is wired to the new translation manager: messages render
  immediately and are translated in the background; sending does not wait for
  the English pivot.
- **Supabase** provides email/Google auth, Postgres data, RLS, and Realtime
  message subscriptions. Firebase is retained only for **FCM push**.
- The database schema/RLS/Realtime setup lives in `supabase/` (see
  [supabase/README.md](supabase/README.md)).

## How it works

```mermaid
flowchart LR
  UI[Jetpack Compose UI] --> TM[TranslationManager]
  TM --> ITM[IndicTranslationManager]
  ITM --> DL[ModelRepository / downloader]
  ITM --> ENG[IndicTransEngine]
  ENG --> ORT[ONNX Runtime<br/>IndicTrans2 INT8]
  ITM --> CACHE[LRU translation cache]
  UI --> DB[(Supabase Postgres<br/>Auth + RLS + Realtime)]
  UI --> FCM[Firebase Cloud Messaging]
```

Each message stores its original text and an English pivot. Readers translate
the pivot into the language saved in their profile on the device. Hindi,
Devanagari-script languages and Urdu are processed natively; Bengali, Assamese,
Manipuri (Bengali script), Gujarati, Gurmukhi, Odia, Tamil, Telugu, Kannada and
Malayalam are transliterated to/from the Devanagari-unified space used by
IndicTrans2.

## Modules

| Module | Purpose |
|---|---|
| `:translation-core` | Kotlin/JVM tokenizer, Indic pre/post-processing, ONNX engine, downloader, cache |
| `:translation-android` | Android model repository/manifest, `IndicTranslationManager`, batch API |
| `:translation-demo` | Standalone translation app (no Firebase/Supabase) |
| `:app` | Chat app; uses `:translation-android` |

## Models

| Direction | Size | Source |
|---|---|---|
| Indic→English 200M INT8 | ~234 MB | official export: `animeshpthk/dsyphr-indictrans2-mobile` |
| English→Indic 200M INT8 | ~282 MB | official export: `animeshpthk/dsyphr-indictrans2-mobile` |

See [docs/translation.md](docs/translation.md) for the pipeline, export workflow,
performance numbers, and limitations.

## Releases

See [RELEASE_SIGNING.md](RELEASE_SIGNING.md) for the keystore and secrets
checklist. The **Release** workflow builds a signed APK + AAB, verifies both
signatures, writes checksums, uploads artifacts and creates a GitHub Release.
It runs on `v*` tags or manually (manual runs default to a draft).

## Tech stack

| Layer | Technology |
|---|---|
| Build | AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21, compileSdk 37.2 / targetSdk 36 |
| UI | Kotlin, Jetpack Compose 1.13, Material3 1.5 |
| Translation | IndicTrans2 200M (distilled), INT8 ONNX, ONNX Runtime Android |
| Tokenisation | Pure-Kotlin SentencePiece BPE + Indic normalisation/transliteration |
| Chat backend | Supabase Auth + Postgres + RLS + Realtime |
| Push | Firebase Cloud Messaging (only Firebase component) |

## Getting started

Prerequisites: JDK 17+ and Android SDK **platform 37.2** + build-tools 37.0.0
(API 37.2 is the current requirement for latest AndroidX/Compose; install it
from the preview channel):

```bash
yes | sdkmanager --licenses
sdkmanager --channel=3 "platforms;android-37.2" "build-tools;37.0.0"
```

```bash
# Translation unit tests (tokenizer/preprocessor; engine tests skip without models)
./gradlew :translation-core:test

# App ViewModel/unit tests + feature integration tests
./gradlew :app:testDebugUnitTest

# Standalone translation demo
./gradlew :translation-demo:assembleDebug

# Chat app (compiles with the built-in publishable key; FCM needs a Firebase project)
./gradlew :app:assembleDebug
```

### Supabase setup

The project URL and client-safe publishable key are built in as defaults; they
can be overridden with `SUPABASE_URL` / `SUPABASE_PUBLISHABLE_KEY` in the
git-ignored `local.properties` or CI secrets.

1. Apply all files in `supabase/migrations/` (SQL editor, or the **Apply
   Supabase migrations** workflow from `main`).
2. Enable Email + Google auth. Set the Site URL to `https://dsyphr.github.io`
   and add `io.github.dsyphr://login-callback` to the redirect URLs.
3. The beta uses email auto-confirm (`mailer_autoconfirm: true`); re-enable
   confirmation with custom SMTP before public launch.
4. Deploy `supabase/functions/send-push` and configure FCM using
   [docs/fcm-setup.md](docs/fcm-setup.md).

The publishable key is public by design. Never put the Supabase **secret** key
in the app, `local.properties`, git, or chat.

Install the demo and watch its timings:

```bash
adb install -r translation-demo/build/outputs/apk/debug/translation-demo-debug.apk
adb logcat -s IT2Demo
```

The first translation downloads the INT8 model for the selected direction from
Hugging Face; later runs are offline.

### Enabling the official export

Add an `HF_TOKEN` repository secret with access to the gated
`ai4bharat/indictrans2-*-dist-200M` models, then run the **Export IndicTrans2
ONNX models** workflow manually. It validates PyTorch↔ONNX parity, quantises to
INT8, benchmarks, and can publish the bundle + manifest to Hugging Face.

## Limitations

- Model download is large (~234–282 MB per direction) and the first load adds
  1–3 s; on-device latency is roughly 0.5–2 s per short message.
- INT8 quantisation is lossy; the export workflow records parity reports.
- Non-Devanagari scripts use the Deva↔script transliteration path (21 Indic
  languages are exposed; Santali is not yet).
- 32-bit ABIs are excluded from the model path.
- The beta uses email auto-confirm. Re-enable confirmation with custom SMTP
  before public launch.
- Google sign-in is enabled and uses the PKCE deep link.
- FCM requires a Firebase project and `app/google-services.json`; see
  [docs/fcm-setup.md](docs/fcm-setup.md).

## License

GPL-3.0 — see [LICENSE](LICENSE). IndicTrans2 and the ONNX conversion are MIT;
see [docs/translation.md](docs/translation.md).

## Copyright

Copyright (C) 2026 Animesh Pathak and Aarav Singh. Dsyphr is a project name used
by Animesh Pathak and Aarav Singh; it is not a separate legal entity. See
[COPYRIGHT](COPYRIGHT) for the project notice. The GPL-3.0 license text itself
is kept verbatim in [LICENSE](LICENSE).
