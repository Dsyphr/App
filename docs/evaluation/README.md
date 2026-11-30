# Translation quality evaluation

This is a small, deliberately messy chat evaluation for the on-device
IndicTrans2 INT8 models used by Dsyphr. It is a **smoke benchmark**, not a
public MT benchmark: the references were authored for this set, there is one
reference per segment, and no native-speaker adjudication has been done.

## What was tested

- Models: the bundled IndicTrans2 200M INT8 ONNX exports.
- Code path: the app's `IndicPreprocessor`, tokenizers and `IndicTransEngine`.
- Indic→Indic uses the app's English pivot, making two model calls.
- Test set: 60 short chat segments across six directions:
  - Hindi → English
  - English → Hindi
  - Bengali → English
  - Tamil → English
  - Hindi → Bengali (Indic↔Indic via English pivot)
  - Tamil → Hindi (Indic↔Indic via English pivot)

Styles:

- `formal` — grammatical native-script sentences
- `code_mixed` — Latin/English mixed with an Indic language
- `romanized` — Indic language written in Latin script
- `messy` — abbreviations, typos, emoji, numbers and chat punctuation

The dataset is in [`chat_eval.tsv`](chat_eval.tsv). Raw output is in
[`results.tsv`](results.tsv).

## Metrics

Corpus-level scores from `sacrebleu 2.6.0`:

- **BLEU** with the `flores200` tokenizer and `effective_order=True` (short
  segments would otherwise be unfairly zeroed).
- **chrF++** with `word_order=2`.

| Direction | N | BLEU | chrF++ |
|---|---:|---:|---:|
| Hindi → English | 12 | 17.31 | 37.85 |
| English → Hindi | 12 | 39.52 | 57.30 |
| Bengali → English | 10 | 13.81 | 38.30 |
| Tamil → English | 10 | 13.72 | 37.75 |
| Hindi → Bengali | 8 | 34.16 | 47.61 |
| Tamil → Hindi | 8 | 21.15 | 37.76 |
| **All** | **60** | **24.47** | **42.99** |

| Style | N | BLEU | chrF++ |
|---|---:|---:|---:|
| Formal | 26 | 41.58 | 63.14 |
| Code-mixed | 14 | 17.30 | 34.30 |
| Romanized | 9 | 3.61 | 18.76 |
| Messy | 11 | 12.21 | 29.31 |

The clean/messy split is the headline result: **formal text scores 41.58 BLEU /
63.14 chrF++, while code-mixed, romanized and messy chat text averages 12.50
BLEU / 28.86 chrF++**. Indic→Indic formal pairs can be good through the English
pivot, but code-mixed and romanized input collapses in the pivot.

## What the errors look like

| Error type | Example |
|---|---|
| Romanized source copied or transliterated instead of translated | `main abhi busy hoon, baad me call karta hoon.` → same text; `naalai office poganum...` → Devanagari transliteration |
| Code-mixed sentence partly untranslated | `Bro kal ki meeting 10 baje hai...` → `Bro kal ki meeting 10 is it?` |
| Emoji and emotional content dropped | `Happy birthday 🎂🎉 tu toh bhool hi gaya mujhe 😅` → `Happy Birthday` |
| Number/entity drift or hallucination | `budget 50k` → `50k taka`; Tamil→Hindi `अनुपू` garbage |
| Register and word-choice shifts | `meeting` → `बैठक`, `traffic` → `यातायात`, duplicated `चुका चुका` |
| Tokenisation/punctuation artefacts | `I 'm`, `I 'll`, `9: 30` |
| Pivot failure in Indic→Indic | Hindi→Bengali code-mixed keeps romanized Hindi; Tamil→Hindi romanized input is transliterated, not translated |

Only **2/60** hypotheses were exact source copies, but many romanized and
code-mixed outputs were partial copies or transliterations. All **4/4** emoji
references lost their emoji. Formal sentences generally preserve meaning,
numbers and named entities.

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
