# Dsyphr — multilingual chat

<img src="app/src/main/ic_launcher-playstore.png" width="96" alt="Dsyphr app icon" align="right">

Dsyphr is an Android chat app where each person reads messages in their own
language. Translation now runs **on-device with IndicTrans2 (INT8 ONNX)** over
ONNX Runtime, so the conversation itself never goes to a translation service.

## What works now

- On-device translation for Hindi, Bengali and English through an English pivot.
- `:translation-demo` APK for standalone translation/benchmarking, with single
  and sequential batch translation and progress reporting.
- Resumable, SHA-256-verified model downloads from Hugging Face.
- The chat UI is wired to the new translation manager: messages render
  immediately and are translated in the background; sending does not wait for
  the English pivot.
- The existing Firebase-based auth/chat screens still compile, but the Firebase
  project/config was removed. The Supabase + FCM backend migration is the next
  milestone; `google-services.json` is now optional for compilation.

## How it works

```mermaid
flowchart LR
  UI[Jetpack Compose UI] --> TM[TranslationManager]
  TM --> ITM[IndicTranslationManager]
  ITM --> DL[ModelRepository / downloader]
  ITM --> ENG[IndicTransEngine]
  ENG --> ORT[ONNX Runtime<br/>IndicTrans2 INT8]
  ITM --> CACHE[LRU translation cache]
  UI --> DB[(Chat database<br/>Firebase today, Supabase next)]
  UI --> FCM[Firebase Cloud Messaging]
```

Each message stores its original text and an English pivot. Readers translate
the pivot into their language on the device. Hindi/English need no script
transliteration; Bengali is transliterated through the shared Devanagari
representation used by IndicTrans2.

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

## Tech stack

| Layer | Technology |
|---|---|
| Build | AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21, compileSdk 37.2 / targetSdk 36 |
| UI | Kotlin, Jetpack Compose 1.13, Material3 1.5 |
| Translation | IndicTrans2 200M (distilled), INT8 ONNX, ONNX Runtime Android |
| Tokenisation | Pure-Kotlin SentencePiece BPE + Indic normalisation/transliteration |
| Chat backend | Firebase today; Supabase migration planned |
| Push | Firebase Cloud Messaging |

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

# Standalone translation demo
./gradlew :translation-demo:assembleDebug

# Chat app (compiles without google-services.json; FCM needs a real Firebase project)
./gradlew :app:assembleDebug
```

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
- Bengali requires Deva↔Beng transliteration; Hindi/English do not.
- 32-bit ABIs are excluded from the model path.
- The chat backend is not functional until the Supabase/FCM migration lands.

## License

GPL-3.0 — see [LICENSE](LICENSE). IndicTrans2 and the ONNX conversion are MIT;
see [docs/translation.md](docs/translation.md).
