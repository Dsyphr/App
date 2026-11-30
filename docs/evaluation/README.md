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

The dataset is in [`chat_eval.tsv`](chat_eval.tsv). **None of the 64 references
have been reviewed by a native speaker yet.** When that happens, add an
`adjudicated` column (yes/no) and keep the reviewed file; until then, treat the
chat numbers as directional. Current raw output is in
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

| Pipeline | BLEU | chrF++ | Copy-through (case-insensitive) |
|---|---:|---:|---:|
| Raw romanized input | 31.98 | 38.62 | 18/100 |
| With IndicXlit pre-pass | 31.99 | **45.51** | **0/100** |

Strict byte-identical copies are 12/100; the case-insensitive count is 18/100.
The pre-pass removes both.

This is the most realistic number in this document. Social-media Hinglish is
still hard (informal spelling, hashtags, named entities), and on the tuning
sample corpus BLEU is flat while chrF++ gains **+6.89**; the disjoint holdout
below is the unbiased estimate.

**Segment-level view.** 67 of 100 rows improve, 23 decline and 10 are flat.
Mean sentence BLEU rises from **26.19 to 29.16**, and mean sentence chrF++ from
**36.01 to 44.15**. Corpus BLEU stays flat because the declines include the
highest-BLEU copy rows: the reference itself often keeps the romanized phrase
or hashtag, so copying scores well, while Xlit translates it and loses those
n-grams. The largest regression is `phinc_031` (66.2 → 2.0 BLEU), where the
reference keeps a hashtag and URL and the fluent translation drops them. The
pre-pass is not uniformly better; it trades copy-through for translation.

**Tuning disclosure.** The short-word frequency cutoff and the English keep-list
were iterated against this same 100-row sample, so these numbers are not fully
held out. A disjoint 100-row sample is in
[`phinc_holdout.tsv`](phinc_holdout.tsv):

| Pipeline | BLEU | chrF++ | Copy-through |
|---|---:|---:|---:|
| Raw romanized input | 26.19 | 38.94 | 12/100 |
| With IndicXlit pre-pass | **28.29** | **44.28** | **0/100** |

On this disjoint sample the pre-pass gains **+2.10 BLEU / +5.34 chrF++** and
removes all copy-through. The tuning sample's +6.89 chrF++ was therefore about
1.5 points optimistic. Use the holdout numbers for any external claim; the
tuning sample is kept only to show the size of the optimism.

## IN22-Conv (conversational)

[IN22-Conv](https://huggingface.co/datasets/ai4bharat/IN22-Conv) (AI4Bharat,
CC-BY-4.0, gated) is the closest public conversational benchmark: 1,502 aligned
chat-style sentences across 22 languages plus English. A seeded random 100 per
direction is scored with the app path; the sample and output are committed as
[`in22_eval.tsv`](in22_eval.tsv) and [`in22_int8.tsv`](in22_int8.tsv).

| Direction | N | BLEU | chrF++ |
|---|---:|---:|---:|
| Hindi → English | 100 | 39.92 | 58.60 |
| English → Hindi | 100 | 26.73 | 45.73 |
| Bengali → English | 100 | 36.02 | 56.08 |
| Tamil → English | 100 | 25.30 | 45.43 |
| Hindi → Bengali | 100 | 26.51 | 41.14 |
| Tamil → Hindi | 100 | 16.22 | 34.83 |
| **All** | **600** | **28.19** | **47.11** |

Conversational text is harder than FLORES: overall BLEU is 28.19 versus 38.95
on the same 100-per-direction sample size. Tamil → Hindi is the weakest pair
(16.22), which matches the pivot and register findings in the chat set. This is
the public benchmark to cite for chat quality, with the caveat that there is
still one reference per sentence.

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
The pre-pass is implemented in the app; [docs/xlit.md](../xlit.md) records the
model, the gate and the remaining device-test steps.

### Preprocessing improvements

The first run (60 segments, before emoji placeholders and URL/email cases)
scored **24.47 BLEU / 42.99 chrF++**. Re-running the same 60 segments with emoji
placeholders scored **25.60 / 43.65**; messy chat rose from **12.21 / 29.31** to
**17.38 / 33.85**. The current 64-segment set additionally covers URL/email
preservation, so its overall numbers are not directly comparable to the 60-set.

## FLORES-200 (standard benchmark)

FLORES-200 devtest (CC-BY-SA 4.0) is the stable, public benchmark. One hundred
segments per direction are sampled with a fixed seed (`random.Random(42)`) from
the 1,012 devtest sentences, using the same indices for every pair. FLORES
devtest is grouped by document, so the earlier first-N selection over-sampled a
few documents; the seeded sample replaces it. Input and output are committed as
[`flores_eval.tsv`](flores_eval.tsv) and [`flores_int8.tsv`](flores_int8.tsv).

| Direction | N | BLEU | chrF++ |
|---|---:|---:|---:|
| Hindi → English | 100 | 44.69 | 65.66 |
| English → Hindi | 100 | 37.69 | 55.11 |
| Bengali → English | 100 | 41.92 | 62.59 |
| Tamil → English | 100 | 36.37 | 58.29 |
| Hindi → Bengali | 100 | 32.87 | 45.91 |
| Tamil → Hindi | 100 | 25.39 | 44.15 |
| **All** | **600** | **36.05** | **55.41** |

The earlier first-100-per-direction run scored 38.95 / 57.70; the difference is
document sampling, not a model change. FLORES is formal, edited web text, so
these numbers are much higher than chat and IN22-Conv. They are not a claim
about chat quality; they are the reference point for precision changes.

The published IndicTrans2 FLORES numbers are not directly comparable: those use
the full devtest, the original PyTorch checkpoint and their own decoding and
preprocessing. Once the full 1,012 per direction is run with the shipped
tokenizer, compare the deltas rather than the absolute scores.

### INT8 vs FP32

The first 50 of the seeded 100 segments per direction (300 total) are run
through a community FP32 ONNX export
([`hari31416/indictrans2-*-dist-200M-ONNX`](https://huggingface.co/hari31416/indictrans2-en-indic-dist-200M-ONNX))
and the bundled INT8 export, with the app's tokenizer and preprocessing on both
sides. The FP32 control is not the original PyTorch checkpoint; it is the same
export pipeline before quantization, which is the right control for INT8 loss.
The raw FP32 output is in [`flores_fp32.tsv`](flores_fp32.tsv).
`flores_compare.py` reports the delta, the identical-output rate and a paired
bootstrap interval.

<!-- INT8_FP32_TABLE -->

| Pair | N | INT8 BLEU | FP32 BLEU | Δ BLEU | INT8 chrF++ | FP32 chrF++ | Δ chrF++ | Identical |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Hindi → English | 50 | 45.57 | 46.85 | −1.28 | 67.05 | 67.87 | −0.82 | 26/50 |
| English → Hindi | 50 | 39.04 | 39.68 | −0.63 | 56.49 | 57.17 | −0.68 | 29/50 |
| Bengali → English | 50 | 43.33 | 44.33 | −1.00 | 63.37 | 63.87 | −0.49 | 19/50 |
| Tamil → English | 50 | 36.82 | 37.45 | −0.63 | 58.82 | 59.05 | −0.23 | 21/50 |
| Hindi → Bengali | 50 | 34.01 | 33.46 | +0.55 | 46.94 | 46.61 | +0.33 | 24/50 |
| Tamil → Hindi | 50 | 26.51 | 25.81 | +0.70 | 46.05 | 45.17 | +0.88 | 16/50 |
| **All** | **300** | **37.10** | **37.39** | **−0.30** | **56.55** | **56.72** | **−0.17** | **135/300** |

The overall point estimate is **−0.30 BLEU / −0.17 chrF++**. A paired
bootstrap over segments gives a 95% interval of **−0.94 to +0.46 BLEU**, so the
INT8 loss is **not distinguishable from zero** on this sample. Per-direction
intervals at n=50 are wide (Hindi → English −1.28 [−2.86, +0.29]; the earlier
Bengali → English −1.66 was within noise), and the mean output-length ratio is
1.000, so there is no systematic truncation. Run
`flores_compare.py ... --bootstrap` to reproduce.

## Dakshina (transliteration benchmark)

IndicXlit is benchmarked on the [Dakshina](https://github.com/google-research-datasets/dakshina)
lexicon test sets (CC-BY-SA 4.0). The task is romanized → native script top-1 on
3,000 unique Hindi and 3,000 unique Tamil words; a prediction counts as correct
if it matches any native spelling attested for that romanization.

| Language | Python (beam 1) | Shipping ONNX (greedy) | Published IndicXlit |
|---|---:|---:|---:|
| Hindi | 60.07% | **60.23%** | 60.56% |
| Tamil | 65.53% | **65.47%** | 68.10% |

The published numbers are from the IndicXlit README (Dakshina, top-1). The
shipping greedy INT8 ONNX engine matches the reference model (60.23 vs 60.07
Hindi; 65.47 vs 65.53 Tamil), so the 13 MB export is not what causes the gap.
Against the published numbers the difference is **0.33 points (Hindi)** and
**2.63 points (Tamil)**. `XlitDakshinaTest` re-runs the shipping path; it is
skipped unless `IT2_XLIT_DIR` and `IT2_DAKSHINA_DIR` are set.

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

[`confidence.py`](confidence.py) labels a segment as bad when its sentence
chrF++ is below 20. Exact copies are reported separately, so precision is not
inflated by the heuristic's own copy rule. The runs cover the raw pipeline and
the IndicXlit pre-pass.

| Set | N | Bad | Flagged | Precision | Recall | F1 | Accuracy |
|---|---:|---:|---:|---:|---:|---:|---:|
| Chat · raw | 64 | 15 | 5 | 0.80 | 0.27 | 0.40 | 0.81 |
| Chat · Xlit | 64 | 1 | 0 | 0.00 | 0.00 | 0.00 | 0.98 |
| PHINC · raw | 100 | 24 | 18 | 0.28 | 0.21 | 0.24 | 0.68 |
| PHINC · Xlit | 100 | 12 | 2 | 1.00 | 0.17 | 0.29 | 0.90 |
| Combined · raw | 164 | 39 | 23 | 0.39 | 0.23 | 0.29 | 0.73 |
| Combined · Xlit | 164 | 13 | 2 | 1.00 | 0.15 | 0.27 | 0.93 |

With exact copies included in the label (the earlier definition), precision is
1.00 by construction on the rows the copy rule catches: combined raw 164 rows,
53 bad, 23 flagged, recall 0.43. That number says more about the label overlap
than about translation quality, which is why the chrF-only table is the
primary one.

Copy-through (case-insensitive exact copies): **5/64** chat raw and **18/100**
PHINC raw; zero after the pre-pass. Strict byte-identical copies are 2/64 and
12/100.

Rank AUC on the chrF-only label, excluding the 31-row Indic subset (too few bad
rows to estimate): 0.99 chat raw, 1.00 chat Xlit, 0.86 PHINC raw, 1.00 PHINC
Xlit. The candidate v2 has higher recall but lower precision and was not
shipped.

The honest reading: the marker is **precise on chat and weak on PHINC**. Its
Indic-target rules never fired on the 31 chat rows, and the five bad Indic
targets are native-script *transliterations* (Tamil input rendered in
Devanagari rather than translated), which script-ratio and length checks cannot
see. A "romanized input" flag catches all five but also 18 good rows (23/31
flagged, precision 0.22), so it is a useful pre-filter, not a badge. A
decoder-probability score or transliteration-similarity check is still the
right next step.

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
a claim of general translation quality. Do not compare the chat or IN22 scores
directly with published IndicTrans2 benchmarks: the domain, references, sample
size and preprocessing are different. FLORES is the exception: the INT8-vs-FP32
delta is a like-for-like comparison, and a full-devtest absolute score would be
comparable once the tokenizer and decoding settings are matched.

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

`ai4bharat/IN22-Conv` is gated: accept the licence on the dataset page and run
`hf auth login` once. The committed sample was downloaded with the maintainer
token; refreshing it needs the same access.

## Attribution and data licences

The evaluation data keeps its own licence; it is **not** covered by the
repository's GPL-3.0 licence. The samples committed here are small, deterministic
subsets for evaluation only.

| Data | Source licence | Notes |
|---|---|---|
| PHINC | CC-BY-4.0 (Hugging Face) / CC-BY-SA 4.0 (ACL anthology) | Treat as CC-BY-SA to be safe; attribute Srivastava & Singh, WNUT 2020 |
| Dakshina | CC-BY-SA 4.0 | Google Research |
| FLORES-200 | CC-BY-SA 4.0 | NLLB team |
| IN22-Conv | CC-BY-4.0 | AI4Bharat, gated |
| IndicXlit / Aksharantar | MIT (code and model) | Cite Madhani et al., 2022 |
| wordfreq word lists | CC-BY-SA 4.0 (data) | Used by the app gate; see THIRD_PARTY_NOTICES |

If a dataset is redistributed further, keep its licence and attribution with the
files; do not relicense the samples under GPL-3.0.

