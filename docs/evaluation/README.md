# Translation quality evaluation

This is a small, deliberately messy chat evaluation for the on-device
IndicTrans2 INT8 models used by Dsyphr. It is a **smoke benchmark**, not a
public MT benchmark: the references were authored for this set, there is one
reference per segment, and no native-speaker adjudication has been done.

## What was tested

- Models: the bundled IndicTrans2 200M INT8 ONNX exports.
- Code path: the app's `IndicPreprocessor`, tokenizers and `IndicTransEngine`.
- Indic→Indic uses the app's English pivot, making two model calls.
- Test set: 64 short chat segments across six directions:
  - Hindi → English
  - English → Hindi
  - Bengali → English
  - Tamil → English
  - Hindi → Bengali (Indic→Indic via English pivot)
  - Tamil → Hindi (Indic→Indic via English pivot)

Styles:

- `formal` — grammatical native-script sentences
- `code_mixed` — Latin/English mixed with an Indic language
- `romanized` — Indic language written in Latin script
- `messy` — abbreviations, typos, emoji, numbers, URLs, emails and chat punctuation

The dataset is in [`chat_eval.tsv`](chat_eval.tsv). Current raw output is in
[`results.tsv`](results.tsv); the IndicXlit pre-pass run is in
[`results_xlit.tsv`](results_xlit.tsv). The pre-preprocessing 60-segment run is
retained in [`results_baseline60.tsv`](results_baseline60.tsv).

## Metrics

Corpus-level scores from `sacrebleu 2.6.0`:

- **BLEU** with the `flores200` tokenizer and `effective_order=True` (short
  segments would otherwise be unfairly zeroed).
- **chrF++** with `word_order=2`.

### Current set (64 segments)

| Direction | N | BLEU | chrF++ |
|---|---:|---:|---:|
| Hindi → English | 13 | 27.01 | 44.93 |
| English → Hindi | 13 | 47.74 | 61.30 |
| Bengali → English | 10 | 14.28 | 38.78 |
| Tamil → English | 10 | 14.16 | 38.26 |
| Hindi → Bengali | 9 | 43.01 | 53.12 |
| Tamil → Hindi | 9 | 30.22 | 44.12 |
| **All** | **64** | **32.06** | **47.32** |

| Style | N | BLEU | chrF++ |
|---|---:|---:|---:|
| Formal | 28 | 46.80 | 65.77 |
| Code-mixed | 15 | 25.15 | 38.35 |
| Romanized | 9 | 3.61 | 18.76 |
| Messy | 12 | 25.86 | 39.09 |

### Real Hinglish data (PHINC)

The synthetic set is useful for tracking, but it is not real social-media text.
[PHINC](https://aclanthology.org/2020.wnut-1.7/) (Srivastava & Singh, WNUT 2020,
CC-BY-4.0) is a public 13,738-pair Hinglish/English corpus. A deterministic
100-row sample is in [`phinc_sample.tsv`](phinc_sample.tsv); rows with empty
or deleted text are filtered out. Raw output is in
[`phinc_results.tsv`](phinc_results.tsv) and the pre-pass output in
[`phinc_xlit_results.tsv`](phinc_xlit_results.tsv).

| Pipeline | BLEU | chrF++ | Exact copies |
|---|---:|---:|---:|
| Raw romanized input | 31.98 | 38.62 | 12/100 |
| With IndicXlit pre-pass | 31.99 | **45.51** | **0/100** |

This is the most realistic number in this document. Social-media Hinglish is
still hard (informal spelling, hashtags, named entities), and on this sample
BLEU is flat while chrF++ gains **+6.89**. The pre-pass removes every
copy-through failure, which is the failure mode users notice first.

## Romanized input (IndicXlit)

Romanized chat is the weakest subset. A word-level IndicXlit pre-pass
([`xlit_prepass.py`](xlit_prepass.py), ONNX INT8 export) converts romanized
Indic words to native script before MT. It keeps URLs, emails, handles,
hashtags and common English words in Latin.

| Subset | Baseline BLEU / chrF++ | With IndicXlit | Delta |
|---|---:|---:|---:|
| Romanized | 3.61 / 18.76 | **22.05 / 45.56** | **+18.44 / +26.80** |
| Code-mixed | 25.15 / 38.35 | **32.60 / 51.15** | +7.45 / +12.80 |
| Messy | 25.86 / 39.09 | **34.02 / 53.55** | +8.16 / +14.46 |
| Formal (native script) | 46.80 / 65.77 | 46.80 / 65.77 | no change |
| **All** | **32.06 / 47.32** | **37.86 / 56.90** | **+5.80 / +9.58** |

The gate is a no-op on native-script input, so formal quality is unchanged.
Because the pre-pass is not shipped yet, [docs/xlit.md](../xlit.md) records the
integration plan and the model size/latency constraints.

### Preprocessing improvements

The first run (60 segments, before emoji placeholders and URL/email cases)
scored **24.47 BLEU / 42.99 chrF++**. Re-running the same 60 segments with emoji
placeholders scored **25.60 / 43.65**; messy chat rose from **12.21 / 29.31** to
**17.38 / 33.85**. The current 64-segment set additionally covers URL/email
preservation, so its overall numbers are not directly comparable to the 60-set.

## FLORES-200 (standard benchmark)

FLORES-200 devtest is used as the stable, public benchmark (CC-BY-SA 4.0). One
hundred segments per direction are scored with the same app path, which makes
the numbers comparable across model exports and lets us measure quantization
loss against the FP32 ONNX export. The input and raw output are committed as
[`flores_eval.tsv`](flores_eval.tsv) and [`flores_int8.tsv`](flores_int8.tsv).

| Direction | N | BLEU | chrF++ |
|---|---:|---:|---:|
| Hindi → English | 100 | 48.36 | 68.45 |
| English → Hindi | 100 | 47.45 | 63.20 |
| Bengali → English | 100 | 38.95 | 60.94 |
| Tamil → English | 100 | 37.65 | 59.24 |
| Hindi → Bengali | 100 | 32.61 | 44.92 |
| Tamil → Hindi | 100 | 30.49 | 48.86 |
| **All** | **600** | **38.95** | **57.70** |

FLORES is formal, edited web text, so these numbers are much higher than the
chat set. They are not a claim about chat quality; they are the reference point
for precision changes.

### INT8 vs FP32

The first 50 segments per direction (300 total) are run through the FP32 ONNX
export (`hari31416/indictrans2-*-dist-200M-ONNX`) and the bundled INT8 export,
with the app's tokenizer and preprocessing on both sides. The raw FP32 output is
in [`flores_fp32.tsv`](flores_fp32.tsv). `flores_compare.py` reports the delta
and the identical-output rate.

<!-- INT8_FP32_TABLE -->

| Pair | N | INT8 BLEU | FP32 BLEU | Δ BLEU | INT8 chrF++ | FP32 chrF++ | Δ chrF++ | Identical |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Hindi → English | 50 | 49.57 | 49.86 | −0.29 | 68.48 | 69.17 | −0.70 | 24/50 |
| English → Hindi | 50 | 46.91 | 47.17 | −0.26 | 63.14 | 63.28 | −0.14 | 36/50 |
| Bengali → English | 50 | 40.41 | 42.07 | −1.66 | 62.40 | 63.11 | −0.71 | 21/50 |
| Tamil → English | 50 | 42.29 | 42.84 | −0.54 | 62.64 | 63.03 | −0.38 | 26/50 |
| Hindi → Bengali | 50 | 31.67 | 32.18 | −0.51 | 44.53 | 45.00 | −0.47 | 17/50 |
| Tamil → Hindi | 50 | 30.86 | 30.75 | +0.11 | 49.39 | 49.42 | −0.03 | 18/50 |
| **All** | **300** | **39.86** | **40.30** | **−0.44** | **58.47** | **58.86** | **−0.39** | **142/300** |

The INT8 export costs less than half a BLEU point on FLORES and produces the
same string for 47% of segments. Per-direction variance is larger (Bengali →
English is −1.66 BLEU) but the mean output length ratio is 0.999, so there is no
systematic truncation. This is the expected size of INT8 quantisation loss, not
a reason to change the bundled model.

## Dakshina (transliteration benchmark)

IndicXlit is benchmarked on the [Dakshina](https://github.com/google-research-datasets/dakshina)
lexicon test sets (CC-BY-SA 4.0). The task is romanized → native script top-1 on
3,000 unique Hindi and 3,000 unique Tamil words; a prediction counts as correct
if it matches any native spelling attested for that romanization.

| Language | Ours (beam 1) | Published IndicXlit |
|---|---:|---:|
| Hindi | 60.07% | 60.56% |
| Tamil | 65.53% | 68.10% |

The published numbers are from the IndicXlit README (Dakshina, top-1). Our
Python run is within ~1–2.5 points, which validates the model and preprocessing.
The Android integration will ship the greedy INT8 ONNX export; re-run this
benchmark against the ONNX engine before release (`dakshina_eval.py`).

### Preservation checks

- **Emoji: 4/4 preserved** through placeholders, including ZWJ/skin-tone
  sequences.
- **URLs and emails: 4/4 preserved exactly** in Hindi→English, English→Hindi,
  Hindi→Bengali and Tamil→Hindi.
- Exact source copies remain 2/64, but many romanized/code-mixed outputs are
  partial copies or transliterations.

## What the errors look like

| Error type | Example |
|---|---|
| Romanized source copied or transliterated instead of translated | `main abhi busy hoon, baad me call karta hoon.` → same text; `naalai office poganum...` → Devanagari transliteration |
| Code-mixed sentence partly untranslated | `Bro kal ki meeting 10 baje hai...` → `Bro kal ki meeting 10 is it?` |
| Number/entity drift or hallucination | `budget 50k` → `50k taka`; Tamil→Hindi `अनुपू` garbage |
| Register and word-choice shifts | `meeting` → `बैठक`, `traffic` → `यातायात`, duplicated `चुका चुका` |
| Tokenisation/punctuation artefacts | `I 'm`, `I 'll`, `9: 30` |
| Pivot failure in Indic→Indic | Hindi→Bengali code-mixed keeps romanized Hindi; Tamil→Hindi romanized input is transliterated, not translated |

Emoji and URL/email placeholders now survive the pipeline; they no longer
contribute garbage to the model input. The remaining failures are mostly
lexical/script normalization, not placeholder handling.

## Low-confidence marking

The chat UI marks a translated incoming message with **“Check translation”**
when a lightweight post-translation check fires:

- the output is an exact copy of the English pivot
- the target is Indic but more than 25% of output letters are Latin
  (excluding URLs/emails)
- the output length is below 35% or above 300% of the source

This is a heuristic warning, not a model probability. It deliberately catches
romanized/code-mixed and untranslated outputs; it can false-positive on a
legitimate brand name or short reply. A decoder-probability confidence score is
a later improvement.

### Measured effectiveness

[`confidence.py`](confidence.py) labels a segment as bad when it is an exact
copy or its sentence chrF++ is below 20, then scores the shipped heuristic
against that label on the 64 chat segments and the 100 PHINC rows.

| Set | N | Bad | Flagged | Precision | Recall | F1 | Accuracy |
|---|---:|---:|---:|---:|---:|---:|---:|
| Chat, all | 164 | 53 | 23 | 1.00 | 0.43 | 0.61 | 0.82 |
| Chat, Indic targets | 31 | 5 | 0 | 0.00 | 0.00 | 0.00 | 0.84 |
| Chat, English target | 133 | 48 | 23 | 1.00 | 0.48 | 0.65 | 0.81 |
| PHINC (Hi→En) | 100 | 37 | 18 | 1.00 | 0.49 | 0.65 | 0.81 |

Rank AUC on the same labels: 0.93 chat overall, 1.00 Indic targets, 0.92
English target, 0.89 PHINC (the candidate v2 adds recall but loses
precision, so it was not shipped).

The honest reading: the marker is **precise but low-recall**. Everything it
flags is genuinely bad, but it only catches about half of the bad translations,
and the Indic-target rule never fired on this sample. The five bad Indic-target
rows are native-script *transliterations* (for example Tamil input rendered in
Devanagari rather than translated), which the script-ratio and length checks
cannot see. Improving this needs a decoder-probability score or a
transliteration-similarity check; the current badge should not be described as
full confidence coverage.

## Interpretation

- Formal English↔Hindi is usable for a beta; English→Hindi is currently the
  strongest direction.
- Formal Hindi→Bengali and Tamil→Hindi through the English pivot are promising,
  but the sample is tiny.
- Native-script chatter is usable; **romanized input is not** without the
  IndicXlit pre-pass. With it, the romanized subset jumps from 3.61 to 22.05
  BLEU, but that still trails formal text.
- Indic→Indic quality is limited by both the pivot and the source style. A
  code-mixed Hindi message can become a transliterated Hindi string in Bengali
  output.

These numbers are useful for relative tracking and regression detection, not as
a claim of general translation quality. Do not compare them directly with
published IndicTrans2 benchmarks: the domain, references, sample size and
preprocessing are different.

## Reproduce

Run the manual evaluation test with the model bundles and this dataset:

```bash
IT2_MODEL_DIR=/path/to/it2-models \
IT2_EVAL_INPUT="$PWD/docs/evaluation/chat_eval.tsv" \
IT2_EVAL_OUTPUT=/tmp/chat_eval_results.tsv \
./gradlew :translation-core:test \
  --tests io.github.dsyphr.translation.ChatEvaluationTest
```

`IT2_MODEL_DIR` must contain `indic-en/` and `en-indic/` with the five ONNX
files each. The test is skipped unless both paths are supplied.

Recompute the tables from the committed results:

```bash
uv run --with sacrebleu --with sentencepiece python docs/evaluation/score.py
```

Other evaluation tools:

| Script | Purpose |
|---|---|
| `score.py` | chat-set BLEU/chrF++, copies, emoji preservation |
| `confidence.py` | precision/recall of the low-confidence marker |
| `xlit_prepass.py` | romanized → native pre-pass for the chat/PHINC sets |
| `dakshina_eval.py` | IndicXlit top-1 on the Dakshina lexicon |
| `flores_compare.py` | INT8 vs FP32 deltas on FLORES |

Re-run the quantization comparison:

```bash
uv run --with sacrebleu --with sentencepiece python docs/evaluation/flores_compare.py \
  docs/evaluation/flores_int8.tsv docs/evaluation/flores_fp32.tsv
```

(The committed INT8 file has 600 rows; the script compares the shared IDs.)

The romanized pre-pass uses `ai4bharat-transliteration` at evaluation time
only; the app ships the ONNX export. See [docs/xlit.md](../xlit.md).

`ai4bharat/IN22-Conv` is a gated conversational benchmark. It is not included
because it requires an accepted licence and a Hugging Face token; add it when a
token is available (`hf auth login`).

## Attribution

- PHINC: Srivastava & Singh, *PHINC: A Parallel Hinglish Social Media
  Code-Mixed Corpus for Machine Translation*, WNUT 2020, CC-BY-4.0.
- Dakshina: Google Research, CC-BY-SA 4.0.
- FLORES-200: NLLB team, CC-BY-SA 4.0.
- IndicXlit and Aksharantar: AI4Bharat, MIT; cite Madhani et al., 2022.

The sample files are small, deterministic subsets for evaluation only.

