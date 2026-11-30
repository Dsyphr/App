# Romanized Indic input — IndicXlit evaluation and integration plan

Status: **implemented; device test and release pending**. This note records
why the app needs a transliteration step, what it buys, and how it is wired in.

## Problem

Chat messages are frequently written in Latin script even when the sender's
language is Indic:

```text
kal shaam ghar aa jaana, mummy pooch rahi thi.
naalai office poganum, appo pesalam.
```

IndicTrans2 expects native script. On the 64-segment chat evaluation the
romanized subset scored **3.61 BLEU / 18.76 chrF++** against **46.80 / 65.77**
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
| Romanized | 3.61 / 18.76 | **22.05 / 45.56** | **+18.44 / +26.80** |
| Code-mixed | 25.15 / 38.35 | **32.60 / 51.15** | +7.45 / +12.80 |
| Messy | 25.86 / 39.09 | **34.02 / 53.55** | +8.16 / +14.46 |
| Formal (native script) | 46.80 / 65.77 | 46.80 / 65.77 | no change |
| **All** | 32.06 / 47.32 | **37.86 / 56.90** | **+5.80 / +9.58** |

The gate is a no-op on native-script input, so formal quality is unchanged.

### PHINC (real Hinglish → English, 100 segments)

[PHINC](https://aclanthology.org/2020.wnut-1.7/) (Srivastava & Singh, WNUT 2020,
CC-BY-4.0) is a real social-media Hinglish/English parallel corpus.

| Pipeline | BLEU | chrF++ | Exact copies |
|---|---:|---:|---:|
| Raw romanized input | 31.98 | 38.62 | 18/100 |
| With IndicXlit | 31.99 | **45.51** | **0/100** |

The gate was tuned on this sample, so it is optimistic. A disjoint 100-row
validation sample gives **26.19 → 28.29 BLEU / 38.94 → 44.28 chrF++** (12 → 0
copies), and a locked 200-row test gives:

| Pipeline | BLEU [95% CI] | chrF++ | Copy-through |
|---|---:|---:|---:|
| Raw romanized input | 31.11 | 38.79 | 40/200 |
| With IndicXlit | **34.25** | **46.74** | **3/200** |
| **Paired delta** | **+3.14 [+0.91, +5.42]** | **+7.95 [+6.26, +9.99]** | |

The test set was not used to change the gate. Quote these numbers externally;
the dev sample's +6.9 chrF++ is about 1.5 points optimistic.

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
- Full suite: 44 app tests, 25 translation-core tests, 2 translation-android
  tests; Spotless and Android Lint pass.

### Performance

Desktop JVM (Linux, 2 ORT threads, models already loaded): **~4.3 ms/word**,
so a 10-word message adds roughly 43 ms before the MT call. First use also
copies 13 MB and creates two sessions. Device wall-clock still needs measuring;
expect a small multiple of the desktop number.

## Remaining before release

1. Device test: romanized Hindi → English, romanized Tamil → English,
   native-script input, English input, URL/emoji message. Measure first-message
   latency and steady-state per-word latency on a mid-range phone.
2. Add the release notes and CHANGELOG entry, bump to `1.0.11` (`10011`), and
   update the website `/licences/` page when the build ships.

Dakshina has been re-run against the shipping Kotlin ONNX engine:
**60.23% Hindi / 65.47% Tamil** (reference model: 60.07 / 65.53; published:
60.56 / 68.10). The export is not the gap.
