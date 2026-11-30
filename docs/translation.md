# On-device IndicTrans2 translation

This document covers the translation subsystem that replaced ML Kit. It is
split into two Gradle modules:

| Module | Type | Responsibility |
|---|---|---|
| `:translation-core` | Kotlin/JVM | Tokenizer, Indic pre/post-processing, ONNX engine, downloader, cache |
| `:translation-android` | Android library | Bundled-model install, download fallback, model state and `IndicTranslationManager` |

The chat app (`:app`) consumes `:translation-android` through the existing
`TranslationManager` facade.

## Models

| Direction | Base model | INT8 bundle (5 files) |
|---|---|---|
| Indic→English | `ai4bharat/indictrans2-indic-en-dist-200M` | ~234 MB |
| English→Indic | `ai4bharat/indictrans2-en-indic-dist-200M` | ~282 MB |

## Packaging

Release APKs bundle both directions under `assets/it2/indic-en/` and
`assets/it2/en-indic/`; the manifest stays at `assets/it2/manifest.json`.
The release workflow downloads the bundles, verifies them with
`tools/verify_model_bundles.py`, and builds with `-PbundleModels=true`.

At runtime `BundledModelInstaller` copies each file to
`filesDir/it2-models/<direction>/`, checks it against the manifest size and
SHA-256, and only then loads the ONNX graphs. Development builds without
bundled assets use `ModelDownloader`, which follows the same verification and
supports HTTP range resumes.

The checked-in manifest points at the official exported bundle
[`animeshpthk/dsyphr-indictrans2-mobile`](https://huggingface.co/animeshpthk/dsyphr-indictrans2-mobile)
(MIT), produced by `export-models.yml` from the gated AI4Bharat weights. The
manifest contains both directions and SHA-256 verification.

### Per-direction files

```
encoder_model.onnx
encoder_model.onnx.data
decoder_model.onnx              # first decoding step, no KV cache
decoder_with_past_model.onnx    # steps 2..N with KV cache
decoder_shared.onnx.data        # shared by both decoder graphs
```

The compact tokenizer assets (vocab/merges/added tokens/properties) live in
`translation-core/src/main/resources/it2/{indic_en,en_indic}/` and are bundled
in the APK (~16 MB total).

## Pipeline

1. `IndicPreprocessor` normalises punctuation/digits, masks URLs/emails/numbers,
   applies the script normaliser, tokenises, and transliterates Brahmic scripts
   to Devanagari (and back after decoding).
2. `BpeTokenizer` runs SentencePiece BPE with `Metaspace`/NFKC semantics and
   prepends the source/target FLORES tags plus EOS.
3. `IndicTransEngine` runs the ONNX encoder, then greedy decoding with the KV
   cache. Any Indic↔Indic pair pivots through English; one direction model is
   loaded for Indic↔English.
4. `TranslationCache` avoids re-running the model for repeated message text.

## Romanized input (IndicXlit)

Chat text is often romanized (`kal shaam ghar aa jaana`). Before the MT model
runs, `RomanizedText` detects a mostly-Latin message whose source language is
Indic and converts the romanized words to native script with the bundled
IndicXlit INT8 model (`assets/xlit/`, ~13 MB). URLs, emails, `@handles`,
`#hashtags` and common English words are left in Latin.

The hook is in `IndicTranslationManager.translateInternal`: it runs only when
`from` is an Indic language, so English input and the English→Indic reader path
are untouched. The stored message and `eng_body` never change; only the model
input is transliterated. A failure returns the original text.

The Kotlin engine measures ~4.3 ms/word on a desktop JVM with models loaded
(~43 ms for a 10-word message). On the synthetic chat set the 9 romanized
segments improve from 3.61 to 31.76 BLEU (18.76 to 47.23 chrF++), with
native-script text unchanged. On a 200-row PHINC test the pre-pass gains
**+7.13 chrF++** and cuts copy-through from 49 to 1, but only **97/200 outputs
were judged acceptable** on the earlier debug test in a single-author review
(about half remain bad). The **Check translation** marker is nearly silent on
the shipped pipeline (recall 0.03), so do not describe romanized chat as solved
or the marker as full coverage. Decoder log-probability and top-2 margin were
also evaluated; they do not separate good from bad output on held-out data
(AUC 0.49 / 0.44), so they are diagnostics only. The chat UI instead shows a
category-level **“Translated from romanized text, may be less accurate”** note
with **View original** for received translations whose source was romanized.
See [docs/evaluation/README.md](evaluation/README.md) and
[docs/xlit.md](xlit.md).

## Supported languages

The bundled 200M model covers 21 Indic languages plus English. The app exposes:

Assamese, Bengali, Bodo, Dogri, Gujarati, Hindi, Kannada, Kashmiri, Konkani,
Maithili, Malayalam, Manipuri, Marathi, Nepali, Odia, Punjabi, Sanskrit,
Sindhi, Tamil, Telugu and Urdu.

Hindi, the other Devanagari-script languages and Urdu are processed in their
native script. Bengali, Assamese, Manipuri (Bengali script), Gujarati,
Gurmukhi, Odia, Tamil, Telugu, Kannada and Malayalam use the Unicode block
offset mapping to/from Devanagari that IndicTrans2 expects. Santali (Ol Chiki)
is supported by the model but not exposed yet because it needs a dedicated
transliteration table. Each user's choice is stored in `profiles.language` and
edited in Settings; there is no per-chat language switcher.

## Threading, batches and UI

- `IndicTranslationManager.translate()` uses `Dispatchers.Default`; model
  loading/downloading uses `Dispatchers.IO`. Callers never block the main
  thread.
- `translateBatch(texts, from, to)` processes the list **sequentially** under a
  mutex, preserving order. One item failing does not abort the rest.
- `batchProgress: StateFlow<BatchProgress>` reports `completed / total` and
  `active`; the demo and chat show a progress bar.
- The chat list is rendered immediately with original text and updated when the
  batch finishes. Sending a message no longer waits for the English pivot: the
  message is delivered first and the pivot is written in the background.
- Model downloads are resumable (HTTP Range), SHA-256 verified, and expose
  `Downloading/Ready/Failed` state.

## Build and run

Prerequisites: JDK 17+, Android SDK platform 37.2 (preview channel) and
build-tools 37.0.0. Latest AndroidX/Compose requires compileSdk 37.2; the app
targets stable API 36.

```bash
sdkmanager --channel=3 "platforms;android-37.2" "build-tools;37.0.0"
```

```bash
./gradlew :translation-core:test
./gradlew :app:assembleDebug
```

The app downloads the INT8 bundle on first use (Wi-Fi recommended). After that
it is fully offline.

### Running the real ONNX tests

The engine tests are skipped unless `IT2_MODEL_DIR` points at a directory with
`indic_en/` and `en_indic/` bundles:

```bash
IT2_MODEL_DIR=/path/to/models ./gradlew :translation-core:test
```

## Exporting from the official weights

`.github/workflows/export-models.yml` is a manual workflow. It needs an
`HF_TOKEN` repository secret with read access to the two gated
`ai4bharat/indictrans2-*-dist-200M` repos (accept the licence on the model
pages first). It:

1. clones the pinned `Hari31416/indictrans2-onnx-export` pipeline,
2. exports fp32 ONNX,
3. builds and validates the fast tokenizers,
4. validates PyTorch ↔ ONNX parity,
5. quantises to INT8 and benchmarks against FP32,
6. builds a manifest and uploads the bundle (optionally to Hugging Face).

The current checked-in manifest already points at that published official
bundle.

## Performance

Measured on the JVM (Linux, 2 ORT threads, model already loaded):

| Pair | Latency |
|---|---|
| Hindi→English | ~105 ms |
| English→Hindi | ~105 ms |
| Bengali→English | ~80 ms |
| Sequential batch of 5 | ~388 ms total |

Measured on a Redmi Note 11 (arm64, Android 13, release build, INT8):

| Case | Result |
|---|---|
| Hindi→English, 3-line message | **498 ms** |
| Hindi→English, sequential batch of 3 | **477 ms total** |
| English→Hindi, single sentence | **236 ms** |

Memory on the same device:

| Loaded state | PSS | Native heap |
|---|---|---|
| One direction | ~443 MB | ~273 MB |
| Both directions | ~866 MB | ~632 MB |

The first session load takes 1–3 s and hashes the bundled files once. The app
loads directions lazily, so an English-only reader loads no model and any
Indic-language user loads both directions for reading + sending.

## Limitations

- INT8 quantisation is lossy; the export workflow records parity/benchmark
  reports. Validate on real chat text before switching the default manifest.
- Two decoder graphs share a weight file on disk but ONNX Runtime keeps a
  separate copy per session; expect higher RSS than the bundle size.
- Non-Devanagari scripts need the Deva↔script transliteration path. Santali
  (Ol Chiki) is not exposed yet because it needs a dedicated table.
- Romanized Indic input is converted with IndicXlit before MT; the output is a
  category-level best effort, not a guarantee.
- 32-bit ABIs are not supported by the model path; the apps ship
  `arm64-v8a`/`x86_64`.
- The chat backend runs on Supabase (Auth, Postgres, RLS, Realtime); Firebase
  is used only for FCM push.

## Licensing

IndicTrans2 is MIT (AI4Bharat, TMLR 2023). IndicXlit is MIT (AI4Bharat,
Aksharantar 2022), and its ONNX export is by `wasi-master/indicxlit-onnx`. The
English keep-lists are derived from wordfreq (CC BY-SA 4.0). Attribution is
bundled in `translation-core/src/main/resources/it2/ATTRIBUTION.txt` and the
packaged `THIRD_PARTY_NOTICES.txt`.
