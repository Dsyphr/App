# Romanized Indic input — IndicXlit evaluation and integration plan

Status: **implemented, device-tested and shipped in 1.0.11**. This note records
why the app needs a transliteration step, what it buys, and how it is wired in.

## Problem

Chat messages are frequently written in Latin script even when the sender's
language is Indic:

```text
kal shaam ghar aa jaana, mummy pooch rahi thi.
naalai office poganum, appo pesalam.
```

IndicTrans2 expects native script. On the 64-segment chat evaluation the
romanized subset scored **3.61 BLEU / 18.76 chrF++** against **45.55 / 65.18**
for native-script formal chat, and several outputs were copies or
transliterations of the input.

## Model

- AI4Bharat **IndicXlit v1.0** (MIT), en→Indic model.
- ONNX INT8 export by `wasi-master/indicxlit-onnx` (MIT), built from the
  official `indicxlit-en-indic-v1.0.zip`.
- Size: encoder 6.07 MB + decoder 7.07 MB + vocab ≈ **13.2 MB**.
- Already ONNX Runtime; no new runtime dependency.
- 21-language checkpoint, but the export exposes **13 languages**: `as`, `bn`,
  `gu`, `hi`, `kn`, `ml`, `mr`, `ne`, `or`, `pa`, `ta`, `te`, `ur`.
  Not covered: `brx`, `doi`, `gom`, `ks`, `mai`, `mni`, `sa`, `sd`, `si`
  (Santali is not exposed by the app anyway).
- Graph: encoder takes `src` (`__<lang>__` + space-separated characters +
  `</s>`); the decoder is a single-step graph with its own KV cache
  (`token`, `pos`, `self_k`, `self_v`, `cross_k`, `cross_v` → `logp`,
  `new_k`, `new_v`). Greedy decoding is enough; no beam search needed.
- CPU-only and small enough to run inline with translation on a phone.

## Evaluation method

`docs/evaluation/xlit_prepass.py` mirrors the planned app gate:

1. Apply only when the source language is Indic and the text is more than 60%
   Latin letters.
2. Keep URLs, emails, `@handles`, `#hashtags` and anything URL-shaped intact.
3. Keep unambiguous English function words in Latin.
4. Keep words whose English Zipf frequency is ≥ 4.0 (short words use 5.0).
5. Transliterate the rest word by word.

The transliterated set is then scored with the normal app MT path.

### Chat evaluation (64 segments)

| Subset | Baseline BLEU / chrF++ | With IndicXlit | Delta |
|---|---:|---:|---:|
| Romanized | 3.61 / 18.76 | **31.76 / 47.23** | **+28.15 / +28.46** |
| Code-mixed | 25.15 / 38.35 | **32.29 / 50.32** | +7.15 / +11.98 |
| Messy | 26.53 / 39.36 | **31.27 / 52.35** | +4.74 / +12.99 |
| Formal (native script) | 47.39 / 65.54 | 47.39 / 65.54 | no change |
| **All** | 32.43 / 47.26 | **38.89 / 56.61** | **+6.46 / +9.35** |

The gate is a no-op on native-script input, so formal quality is unchanged.

### PHINC (real Hinglish → English)

[PHINC](https://aclanthology.org/2020.wnut-1.7/) (Srivastava & Singh, WNUT 2020,
CC-BY-4.0) is a real social-media Hinglish/English parallel corpus. Three
disjoint samples are used: dev (tuning), validation and a locked test.

| Sample | Raw BLEU / chrF++ | With Xlit | Copy-through |
|---|---:|---:|---:|
| Dev (100) | 33.03 / 39.04 | **38.34 / 48.05** | 18 → 0 |
| Validation (100) | 29.89 / 40.51 | **33.33 / 46.97** | 13 → 0 |
| **Final test (200, frozen at tag)** | **32.16 / 39.25** | **35.42 / 46.36** | **49 → 1** |

On the final test the paired delta is **+3.24 BLEU [+1.80, +4.71]** and
**+7.13 chrF++ [+5.44, +8.86]** (2,000 resamples). With protected tokens
stripped from both sides it is **+2.45 BLEU / +8.76 chrF++**, so the gain is not
a URL-counting artefact. The sample was committed and tagged before its first
run; quote it, not the earlier debug test.

Protected tokens (URLs, emails, handles, hashtags) are restored and re-appended
if the decoder drops them; the final test keeps **180/183**, and the earlier
debug test went from 177/204 to 204/204 after the fix. `TranslationConfidence`
also flags a dropped protected token.

**Quality caveat.** The pre-pass is not a quality guarantee. On the 200-row
test, a single-author review marked **97/200 acceptable** (about half are still
bad), and the shipped **Check translation** marker flags only 3 of the 103 bad
rows (precision 1.00, recall 0.03). The marker is nearly silent after Xlit.
Decoder mean log-probability and top-2 margin were evaluated as replacements and
rejected: held-out PHINC test AUC **0.49 / 0.44** (dev 0.69 / 0.26), and a
combined rule only reached high recall by flagging almost every row. The app
therefore labels the deterministic category instead: received translations from
romanized text show a **“may be less accurate”** caveat with **View original**,
and the decoder score is diagnostics-only. The labels were made with the
reference visible and are not native-speaker adjudicated. A blinded sheet is
kept in `docs/evaluation/phinc_test_label_sheet_blinded.tsv` if a second rater
becomes available; none is claimed now.

### Caveats

- Word-level transliteration is noisy: `achha` → `अछा` (should be `अच्छा`),
  `mummy` → `ममी`; the MT model tolerates most of this, but it is not a
  spelling corrector.
- English loanwords are deliberately kept in Latin. That is usually the right
  call for `meeting`, `link` and `email`, but it means a fully English message
  is never converted.
- Only 13 languages are covered; the rest keep today's behaviour.
- The evaluation uses greedy (beam 1) decoding. The official Python package
  uses beam 4 plus rescoring, which is slightly better but too slow to ship.

## Implementation

### Data and assets

- `translation-android/src/main/assets/xlit/` contains the INT8 encoder,
  decoder and vocabulary plus `manifest.json` (size + SHA-256).
- `translation-core/src/main/resources/xlit/en_words.txt` (8,000 words) and
  `en_short.txt` (2,000) are the English-word gate, derived from wordfreq
  (CC-BY-SA 4.0; attribution in `THIRD_PARTY_NOTICES.md`).
- The bundle ships in the full and slim APKs (~13 MB). There is no first-run
  download and no new network path.
- IndicXlit (MIT, AI4Bharat), the ONNX export (MIT, wasi-master) and the
  wordfreq lists are listed in `THIRD_PARTY_NOTICES.md` and the packaged
  `THIRD_PARTY_NOTICES.txt`.

### Code

1. `translation-core/.../xlit/RomanizedText.kt`
   - Latin-ratio detection (`> 60%` Latin letters)
   - URL/email/handle/hashtag protection
   - English-word exemption (word list, short-word list)
   - pure Kotlin, unit-tested without a model
2. `translation-core/.../xlit/IndicXlitEngine.kt`
   - ONNX encoder + single-step decoder with KV cache
   - greedy argmax; the encoder input carries a trailing `</s>` (without it the
     model emits duplicated syllables)
   - `synchronized`, one message at a time
3. `translation-android/.../XlitRepository.kt`
   - copies the assets to `filesDir/xlit/` on first use and verifies SHA-256
   - lazily creates the engine; any failure disables the step and returns the
     input unchanged
4. `IndicTranslationManager.translateInternal`
   - transliterates before the MT call when `from` is Indic and the text is
     romanized
   - cache key and stored message stay the original text
   - the English→Indic reader path is untouched
   - no settings toggle; this is preprocessing

### Tests

- `RomanizedTextTest` (6 tests): detection, conversion, English words, URL/
  email/handle/hashtag protection, native no-op, language coverage.
- `IndicXlitEngineTest` (skipped unless `IT2_XLIT_DIR` is set): real INT8 assets
  produce `kal → कल`, `ghar → घर`, `shaam → शाम`.
- Full suite: 51 app tests, 31 translation-core tests (7 model-dependent tests
  skipped without `IT2_MODEL_DIR`/`IT2_XLIT_DIR`), 2 translation-android tests;
  Spotless and Android Lint pass.

### Performance

Desktop JVM (Linux, 2 ORT threads, models already loaded): **~4.3 ms/word**,
so a 10-word message adds roughly 43 ms before the MT call. On a Redmi Note 11
(arm64, Android 13, release build) the first romanized message took **3.07 s**
including first-use model/Xlit load, and the next message **292 ms**. Native
heap settled around **355–363 MB**, JVM heap at **55–63 MB**, with about
**1.9 GB** available. The in-app **Settings → Diagnostics (beta)** panel and the
content-free `DsyphrPerf` log line expose the same numbers.

## Release status

1. Device test: completed 30 November 2026 on the Redmi Note 11. Romanized
   Hindi → English, romanized Tamil → English (partial, second clause dropped),
   native-script input, English input, URLs/`#test`/`@team`, repetition and
   emoji were exercised. The 1.0.8 → 1.0.11 in-place update preserved the
   session and models. The Back/IME blank window was reproduced and fixed.
2. Released as `1.0.11` (`10011`) on 30 November 2026:
   <https://github.com/Dsyphr/App/releases/tag/v1.0.11>. The CHANGELOG, release
   notes and website `/licences/` are updated.

Dakshina has been re-run against the shipping Kotlin ONNX engine:
**60.23% Hindi / 65.47% Tamil** (reference model: 60.07 / 65.53; published:
60.56 / 68.10). The export is not the gap.
