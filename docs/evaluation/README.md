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
[`results.tsv`](results.tsv). The pre-preprocessing 60-segment run is retained
in [`results_baseline60.tsv`](results_baseline60.tsv).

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

### Preprocessing improvements

The first run (60 segments, before emoji placeholders and URL/email cases)
scored **24.47 BLEU / 42.99 chrF++**. Re-running the same 60 segments with emoji
placeholders scored **25.60 / 43.65**; messy chat rose from **12.21 / 29.31** to
**17.38 / 33.85**. The current 64-segment set additionally covers URL/email
preservation, so its overall numbers are not directly comparable to the 60-set.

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

## Interpretation

- Formal English↔Hindi is usable for a beta; English→Hindi is currently the
  strongest direction.
- Formal Hindi→Bengali and Tamil→Hindi through the English pivot are promising,
  but the sample is tiny.
- Romanized and code-mixed chat text is **not reliably translated** today.
  Dsyphr should not imply otherwise in the UI or marketing.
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
