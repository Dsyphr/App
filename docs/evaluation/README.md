# Translation quality evaluation

This is a small, deliberately messy chat evaluation for the on-device
IndicTrans2 INT8 models used by Dsyphr. It is a **smoke benchmark**, not a
public MT benchmark: the references were authored for this set, there is one
reference per segment, and no native-speaker adjudication has been done.

## Results at a glance

| Result | N | Estimate | Caveat |
|---|---:|---|---|
| IndicXlit on real Hinglish | 200 | chrF++ **+7.13 [+5.44, +8.86]**, BLEU **+3.24 [+1.80, +4.71]**, copy-through 49→1, protected tokens 180/183 | Test committed/tagged before first run, re-scored after two non-gate changes (delta moved ≤0.2); one reference, no native adjudication |
| INT8 vs FP32, FLORES | 300 | BLEU **−0.30 [−0.94, +0.46]**; chrF++ −0.17 | 50 seeded segments per direction; FP32 is a community ONNX export |
| FLORES INT8 | 6,072 | 36.09 BLEU [35.31, 36.85], 55.56 chrF++ [54.97, 56.15] | Full devtest, joint sentence bootstrap; run before the hygiene guard |
| IN22-Conv INT8 | 600 | 28.19 BLEU [26.02, 30.31], 47.11 chrF++ [45.40, 48.89] | Conversational; one reference per sentence |
| Shipping-pipeline labels | 200 | **97/200 acceptable**; marker P1.00 / R0.03 | Earlier debug test, v3 output; single author, unblinded |
| Decoder confidence, held-out test | 200 | AUC **0.49** log-prob / **0.44** margin; not shipped | Dev AUC 0.69 did not generalise; confidently wrong |

### Provenance

| Table | Pipeline commit |
|---|---|
| Chat, dev, validation, final test | `7b3e442` (hygiene + detokenisation) |
| 97/200 shipping labels | `4a30709` (v3, before hygiene) |
| FLORES full | `b467664` (before hygiene) |
| IN22-Conv, INT8 vs FP32 300 | `a12906f` (before the protected-token fix) |

`phinc-test2-v1` tags the data sample, not the pipeline; it predates both later
pipeline commits.

The chat-set numbers are directional: the romanized row has 9 authored segments,
and the chat set has become a dev set for preprocessing (formal rose 45.55 →
47.39 and romanized 3.61 → 31.76 after fixes motivated by these same rows, so
part of that gain is tuned). The small test2 shift is the better generalisation
evidence. Keep the 9-row romanized number out of headlines.
No reference in this document is native-speaker adjudicated. FLORES and IN22-Conv
were run before the repetition/contraction guard; the guard only trims degenerate
output, and those sets had none on inspection. No re-run is planned unless a
published claim depends on it.

## What was tested

- Models: the bundled IndicTrans2 200M INT8 ONNX exports, plus IndicXlit INT8
  for the romanized/PHINC rows.
- Code path: the app's `IndicXlitEngine`, `RomanizedText`, `IndicPreprocessor`,
  tokenizers and `IndicTransEngine`.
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
| Hindi → English | 13 | 27.62 | 45.13 |
| English → Hindi | 13 | 45.33 | 60.06 |
| Bengali → English | 10 | 17.18 | 39.15 |
| Tamil → English | 10 | 17.75 | 38.74 |
| Hindi → Bengali | 9 | 43.01 | 53.12 |
| Tamil → Hindi | 9 | 30.22 | 44.12 |
| **All** | **64** | **32.43** | **47.26** |

| Style | N | BLEU | chrF++ |
|---|---:|---:|---:|
| Formal | 28 | 47.39 | 65.54 |
| Code-mixed | 15 | 25.15 | 38.35 |
| Romanized | 9 | 3.61 | 18.76 |
| Messy | 12 | 26.53 | 39.36 |

### Real Hinglish data (PHINC)

The synthetic set is useful for tracking, but it is not real social-media text.
[PHINC](https://aclanthology.org/2020.wnut-1.7/) (Srivastava & Singh, WNUT 2020,
CC-BY-4.0) is a public 13,738-pair Hinglish/English corpus. Three disjoint
samples are used, all from a seeded shuffle:

| File | Rows | Role |
|---|---|---|
| [`phinc_sample.tsv`](phinc_sample.tsv) | 100 | dev / tuning |
| [`phinc_holdout.tsv`](phinc_holdout.tsv) | 100 | validation, looked at once |
| [`phinc_test.tsv`](phinc_test.tsv) | 200 | debug test, used once before the protected-token fix |
| [`phinc_test2.tsv`](phinc_test2.tsv) | 200 | fresh final test, frozen at tag `phinc-test2-v1` |

**Dev/tuning (100 rows).** The short-word cutoff and English keep-list were
iterated against this sample, so it is optimistic:

| Pipeline | BLEU | chrF++ | Copy-through |
|---|---:|---:|---:|
| Raw romanized input | 33.03 | 39.04 | 18/100 |
| With IndicXlit pre-pass | **38.34** | **48.05** | **0/100** |

**Validation (100 rows, disjoint).**

| Pipeline | BLEU | chrF++ | Copy-through |
|---|---:|---:|---:|
| Raw romanized input | 29.89 | 40.51 | 13/100 |
| With IndicXlit pre-pass | **33.33** | **46.97** | **0/100** |

**Final test (200 rows, frozen at tag `phinc-test2-v1`).** The sample was
committed and tagged before its first run; it was not used to change the gate.
It has been re-scored after two non-gate changes (protected tokens, then
output hygiene), and the paired delta moved from +3.43/+7.15 to
**+3.24/+7.13** (≤0.2). Those changes were motivated by dev/chat failures
(`phinc_076`, `I 'm`, `9: 30`), not by this sample. Rows are 400–600 of the
seeded shuffle.

| Pipeline | BLEU [95% CI] | chrF++ [95% CI] | Copy-through |
|---|---:|---:|---:|
| Raw romanized input | 32.16 [27.95, 36.34] | 39.25 [35.75, 42.74] | 49/200 |
| With IndicXlit pre-pass | **35.42 [30.92, 39.71]** | **46.36 [43.39, 49.37]** | **1/200** |
| **Paired delta** | **+3.24 [+1.80, +4.71]** | **+7.13 [+5.44, +8.86]** | |

Copy-through is case-insensitive; strict byte-identical copies are 41/200 before
and 1/200 after. Raw output is in
[`phinc_test2_results.tsv`](phinc_test2_results.tsv) and
[`phinc_test2_xlit_results.tsv`](phinc_test2_xlit_results.tsv).

To separate the mechanical part, [`protected_stripped.py`](protected_stripped.py)
removes URLs, emails, handles and hashtags from **both** hypothesis and
reference before scoring:

| Final test (200) | Raw BLEU / chrF++ | Stripped BLEU / chrF++ |
|---|---:|---:|
| Base | 32.16 / 39.25 | 14.51 / 28.78 |
| Xlit | 35.42 / 46.36 | 17.04 / 37.51 |
| Paired delta | +3.24 / +7.13 | **+2.45 [+0.80, +4.09] / +8.76 [+6.69, +10.88]** |

The pre-pass gain survives stripping, so it is not a URL-counting artefact.
Use **chrF++** as the headline: BLEU is dominated by the protected tokens and
drops by ~17 points when they are removed. Token survival is reported separately
as **180/183** on this sample (the three misses are spacing/prefix variants, not
lost URLs).

**Provenance.** An earlier 200-row test (rows 200–400) was used once before the
protected-token fix and then re-run after it; it is not a clean holdout. Its
numbers are kept in the raw TSVs for audit but should not be quoted. The
shipping-pipeline labels below are on that earlier test; the fresh test is
unlabelled.

**Segment-level view (dev, final pipeline).** 68 of 100 rows improve, 22 decline
and 10 are flat. Mean sentence BLEU rises from **26.47 to 31.09**, and mean
sentence chrF++ from **36.19 to 45.35**. Corpus BLEU is no longer flat
(**33.03 → 38.34**); the earlier flat reading was the pre-fix pipeline. The
largest regression is `phinc_051` (59.4 → 14.8 BLEU), where the reference is
itself a partial transliteration; `phinc_032` loses a few points on casing.
`phinc_076`, which degenerated into a 260-character `Oooo…`, is now trimmed to
`@Swt_Sadhana Ooo` by the repetition guard.

**Protected tokens.** Hashtags, `@handles` and URLs are masked into placeholders
and restored. A decoder can still drop one, so `postprocess` re-appends any
protected token missing from the output; a URL glued to the preceding word is
now masked too, and a `@ `/`# ` gap is closed. On the earlier debug test, protected
tokens kept: **177/204 before the fix, 204/204 after** (both pre-pass and raw);
the fresh final test keeps 180/183. The fix is also why the debug-test base score
rose from 31.11 to 34.54 BLEU: the references
keep those tokens. A dropped protected token is now also a
`TranslationConfidence` flag.

**Tuning disclosure.** The gate was tuned only on the dev sample. The holdout
and test samples were not used to change it.

## IN22-Conv (conversational)

[IN22-Conv](https://huggingface.co/datasets/ai4bharat/IN22-Conv) (AI4Bharat,
CC-BY-4.0, gated) is the closest public conversational benchmark: **1,503**
aligned chat-style sentences across 22 languages plus English. A seeded random
100 per direction is scored with the app path.

IN22-Conv is gated, so the sentence text is **not redistributed** here. The
repository keeps the sampled line IDs ([`in22_sample_ids.txt`](in22_sample_ids.txt))
and [`fetch_in22.py`](fetch_in22.py); with accepted access, the script
reconstructs the input and the scores can be re-run. The aggregate scores below
are the reproducible artifact.

| Direction | N | BLEU [95% CI] | chrF++ [95% CI] |
|---|---:|---:|---:|
| Hindi → English | 100 | 39.92 [34.60, 44.96] | 58.60 [54.98, 62.24] |
| English → Hindi | 100 | 26.73 [22.16, 31.11] | 45.73 [41.75, 49.63] |
| Bengali → English | 100 | 36.02 [30.88, 41.19] | 56.08 [51.92, 60.31] |
| Tamil → English | 100 | 25.30 [19.36, 30.89] | 45.43 [41.38, 49.40] |
| Hindi → Bengali | 100 | 26.51 [21.16, 31.58] | 41.14 [37.61, 44.83] |
| Tamil → Hindi | 100 | 16.22 [13.01, 19.60] | 34.83 [31.44, 38.28] |
| **All** | **600** | **28.19 [26.02, 30.31]** | **47.11 [45.40, 48.89]** |

Conversational text is harder than FLORES: overall BLEU is 28.19 versus
**36.05** on the same 100-per-direction sample size. Tamil → Hindi is the
weakest pair (16.22), which matches the pivot and register findings in the chat
set. This is the public benchmark to cite for chat quality, with the caveat that
there is still one reference per sentence.

## Romanized input (IndicXlit)

Romanized chat is the weakest subset. A word-level IndicXlit pre-pass
([`xlit_prepass.py`](xlit_prepass.py), ONNX INT8 export) converts romanized
Indic words to native script before MT. It keeps URLs, emails, handles,
hashtags and common English words in Latin.

| Subset | N | Baseline | With IndicXlit | Δ BLEU [95% CI] | Δ chrF++ [95% CI] |
|---|---:|---:|---:|---:|---:|
| Romanized | 9 | 3.61 / 18.76 | 31.76 / 47.23 | +28.15 [+12.56, +42.79] | +28.46 [+17.04, +39.01] |
| Code-mixed | 15 | 25.15 / 38.35 | 32.29 / 50.32 | +7.15 [+2.55, +13.62] | +11.98 [+5.34, +19.42] |
| Messy | 12 | 26.53 / 39.36 | 31.27 / 52.35 | +4.74 [−2.55, +12.85] | +12.99 [+4.36, +23.35] |
| Formal (native script) | 28 | 47.39 / 65.54 | 47.39 / 65.54 | 0 | 0 |
| **All** | **64** | **32.43 / 47.26** | **38.89 / 56.61** | **+6.46 [+3.43, +10.29]** | **+9.35 [+5.81, +13.22]** |

The gate is a no-op on native-script input, so formal quality is unchanged
between the two columns (the absolute formal score moved from 46.80 to 45.55
when the protected-token fix changed URL/handle handling, then recovered to
47.39 once contraction/time detokenisation and the repetition guard landed).
The only URL-bearing formal segment (`en_hi_13`) moves its URL to the end; the
detokenisation fixes touched contractions and clock times across several rows.
The gate was tuned on PHINC, **not** on these
64 authored segments, but the
romanized row has only **9 items**; its BLEU interval is wide (+12.56 to +42.79)
and it should not be a headline. The pre-pass is implemented in the app;
[docs/xlit.md](../xlit.md) records the model, the gate and the device-test
results.

### Preprocessing improvements

The first run (60 segments, before emoji placeholders and URL/email cases)
scored **24.47 BLEU / 42.99 chrF++**. Re-running the same 60 segments with emoji
placeholders scored **25.60 / 43.65**; messy chat rose from **12.21 / 29.31** to
**17.38 / 33.85**. The current 64-segment set additionally covers URL/email
preservation, so its overall numbers are not directly comparable to the 60-set.

## FLORES-200 (standard benchmark)

FLORES-200 devtest (CC-BY-SA 4.0) is the stable, public benchmark. The **full
devtest** is run: 1,012 segments per direction, **6,072** rows total. Input and output are committed as
[`flores_full.tsv`](flores_full.tsv) and
[`flores_full_int8.tsv`](flores_full_int8.tsv).

| Direction | N | BLEU [95% CI] | chrF++ [95% CI] |
|---|---:|---:|---:|
| Hindi → English | 1,012 | 45.05 [43.84, 46.24] | 65.36 [64.52, 66.21] |
| English → Hindi | 1,012 | 40.97 [39.70, 42.20] | 57.87 [56.90, 58.83] |
| Bengali → English | 1,012 | 38.62 [37.52, 39.70] | 60.51 [59.69, 61.28] |
| Tamil → English | 1,012 | 36.70 [35.61, 37.83] | 58.51 [57.70, 59.35] |
| Hindi → Bengali | 1,012 | 30.20 [29.17, 31.27] | 44.77 [43.92, 45.59] |
| Tamil → Hindi | 1,012 | 27.20 [26.23, 28.26] | 45.49 [44.66, 46.38] |
| **All** | **6,072** | **36.09 [35.31, 36.85]** | **55.56 [54.97, 56.15]** |

The seeded 100-per-direction sample scored 36.05 / 55.41; the first-100 run
scored 38.95 / 57.70. Those differences were document sampling, which the full
set removes. Intervals come from
[`fast_bootstrap.py`](fast_bootstrap.py), which precomputes per-segment
sacrebleu statistics and resamples sentence IDs jointly across the six
directions (2,000 resamples); this is feasible where 2,000 full corpus rescores
are not.

**Reader bug.** An earlier pass used `csv` default quote handling and dropped
English line 162 from **English→Hindi** (1,011 rows). The model output was
present; a comma followed by a quote confused the reader. Quote-bearing rows in
other directions were also misparsed even when the row count looked right, which
is why Hindi→Bengali moved 30.66 → 30.20 after the fix. All scripts now use
`csv.QUOTE_NONE`; every direction has 1,012 rows. This was a parsing bug, not an
empty translation.

FLORES is formal, edited web text, so these numbers are much higher than chat
and IN22-Conv. They are not a claim about chat quality; they are the reference
point for precision changes.

The paper's Table 52 reports FLORES-200 chrF++ for the 211M distilled models.
For the four directions we can compare directly, ours are **0.6–1.4 points
lower**: hi→en 65.36 vs 66.0, bn→en 60.51 vs 61.4, ta→en 58.51 vs 59.4, en→hi
57.87 vs 59.3. That is consistent with ONNX/INT8 and preprocessing/decoding
differences, not a different model. The paper's 211M size matches the exported
200M checkpoint.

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
| Hindi | 60.07% | **60.23%** (95% CI 58.5–62.0) | 60.56% |
| Tamil | 65.53% | **65.47%** (95% CI 63.8–67.2) | 68.10% |

The published numbers are from the IndicXlit README (Dakshina, top-1). The
shipping greedy INT8 ONNX engine matches the reference model (60.23 vs 60.07
Hindi; 65.47 vs 65.53 Tamil), so the 13 MB export is not what causes the gap.
Against the published numbers the difference is **0.33 points (Hindi)** and
**2.63 points (Tamil)**. The Tamil gap is not decoding: beam 4 plus rescoring
on the same first 300 words gives 66.33%, identical to beam 4 alone and slightly
below beam 1 on that subset (67.67%). The gap is **unexplained**: the published
README does not pin the split or the matching rule, so do not attribute it to the
model. `XlitDakshinaTest` re-runs the shipping path; it is skipped
unless `IT2_XLIT_DIR` and `IT2_DAKSHINA_DIR` are set.

### Preservation checks

- **Emoji: 4/4 preserved** through placeholders, including ZWJ/skin-tone
  sequences.
- **URLs and emails: 4/4 preserved exactly** in Hindi→English, English→Hindi,
  Hindi→Bengali and Tamil→Hindi.
- Exact source copies remain 3/64, but many romanized/code-mixed outputs are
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
legitimate brand name or short reply. A decoder-probability score was evaluated
and rejected (see below); the UI now also shows a category-level romanized
disclaimer rather than a quality badge.

### Measured effectiveness

[`confidence.py`](confidence.py) labels a segment as bad when its sentence
chrF++ is below 20. Exact copies are reported separately, so precision is not
inflated by the heuristic's own copy rule. The runs cover the raw pipeline and
the IndicXlit pre-pass.

| Set | N | Bad | Flagged | Precision | Recall | F1 | Accuracy |
|---|---:|---:|---:|---:|---:|---:|---:|
| Chat · raw | 64 | 15 | 6 | 0.67 | 0.27 | 0.38 | 0.80 |
| Chat · Xlit | 64 | 1 | 0 | n/a | 0.00 | n/a | 0.98 |
| PHINC · raw | 100 | 23 | 19 | 0.32 | 0.26 | 0.29 | 0.70 |
| PHINC · Xlit | 100 | 11 | 2 | 1.00 | 0.18 | 0.31 | 0.91 |
| Combined · raw | 164 | 38 | 25 | 0.40 | 0.26 | 0.32 | 0.74 |
| Combined · Xlit | 164 | 12 | 2 | 1.00 | 0.17 | 0.29 | 0.94 |

These are descriptive rates on 64-200 rows, not population estimates; the
manual-label section below is the more trustworthy precision number.

With exact copies included in the label (the earlier definition), precision is
1.00 by construction on the rows the copy rule catches: combined raw 164 rows,
52 bad, 25 flagged, recall 0.48. That number says more about the label overlap
than about translation quality, which is why the chrF-only table is the
primary one.

Copy-through (case-insensitive exact copies): **6/64** chat raw and **18/100**
on the PHINC dev sample; zero after the pre-pass on that sample. Strict
byte-identical copies are 3/64 and 12/100.

Rank AUC on the chrF-only label, excluding the 31-row Indic subset (too few bad
rows to estimate): 0.99 chat raw, 0.86 PHINC raw, 1.00 PHINC Xlit (one bad row
after the pre-pass, so that 1.00 is not meaningful either). The candidate v2
has higher recall but lower precision and was not shipped.

**Shipping-pipeline check (200-row test, Xlit output).** The same 200-row test
was labelled on the output the app actually ships: **97/200 acceptable** under
the rubric in [`phinc_test_label_sheet.md`](phinc_test_label_sheet.md)
(single author, reference visible, not shuffled; not native-speaker
adjudicated). See
[`phinc_test_label_sheet_blinded.tsv`](phinc_test_label_sheet_blinded.tsv) for a
blinded sheet and [`kappa.py`](kappa.py) for agreement if a second rater becomes
available. The shipped
marker flags only
3 of the 103 bad rows (**precision 1.00, recall 0.03**). After Xlit, the copy
rule almost never fires, so the marker is nearly silent. The decoder score was
evaluated as a replacement and did not work (below). The Bengali/Tamil rows
especially need a native speaker; a second rater is not available, so the number
is single-author and should be quoted with that caveat. The blinded sheet and
`kappa.py` are ready if one becomes available.

### Decoder confidence (negative result)

The engine was instrumented to return the mean token log-probability and the
mean top-2 logit margin from the greedy decode. These signals were scored
against the same labels:

| Set | N | Bad | AUC −log-prob | AUC margin | AUC −margin |
|---|---:|---:|---:|---:|---:|
| Chat (chrF++ < 20) | 64 | 15 | 0.58 | 0.60 | 0.40 |
| PHINC dev (manual) | 100 | 89 | 0.69 | 0.26 | 0.74 |
| PHINC test (manual) | 200 | 103 | 0.49 | 0.44 | 0.56 |

The dev result did not generalise: on the held-out test the mean log-probability
is at chance (0.49) and the margin is anti-correlated (0.44). Combining the
existing heuristic with log-prob at a threshold that flags 55% of rows reaches
P0.51/R0.55 on test; at a usable threshold (−0.5) it falls to P0.33/R0.04, below
the heuristic alone (P0.56/R0.23). The best F1 (0.68) only comes from flagging
196/200 rows, i.e. predicting the 51.5% base rate. The decoder is confidently
wrong, so the score ships only in Settings diagnostics and is not used to mark
messages.

The UI therefore uses the deterministic input category: a received translation
whose stored original is romanized (Latin-script body plus a distinct English
pivot) gets the caveat **“Translated from romanized text, may be less
accurate.”** with **View original**. This is honest about the category without
pretending the decoder knows which individual outputs are bad.

**Manual semantic check (dev, raw).** chrF++ < 20 is a noisy label for copy-through: a
copied romanized sentence can score well when the reference shares its words.
All 18 flagged rows plus 82 random unflagged rows were labelled
acceptable/not acceptable by hand (single author, **not native-speaker
adjudicated**; [`phinc_manual_labels.tsv`](phinc_manual_labels.tsv),
[`confidence_manual.py`](confidence_manual.py)). 11/100 are acceptable. On
this label (made on the v3 raw output) the marker has precision **0.89**
(17/19) and recall **0.19** (17/89): it is trustworthy when it fires, but it
catches fewer than one in five bad translations. That is the number to quote,
not the chrF-label precision of 0.28.

The honest reading: the marker is **precise but low-recall**, especially on
PHINC. Its
Indic-target rules never fired on the 31 chat rows, and the five bad Indic
targets are native-script *transliterations* (Tamil input rendered in
Devanagari rather than translated), which script-ratio and length checks cannot
see. A "romanized input" flag catches all five but also 18 good rows (23/31
flagged, precision 0.22), so it is a useful pre-filter, not a badge. That is why
the shipped category label is a caveat (“may be less accurate”) with **View
original**, not a “bad translation” verdict. The decoder score did not solve
this (above); the marker remains for obvious copy/script/length failures.

## Interpretation

- Formal English↔Hindi is usable for a beta; English→Hindi is currently the
  strongest direction.
- Hindi→Bengali and Tamil→Hindi are the **weakest** pairs on public data:
  IN22-Conv 26.51 / 16.22 BLEU, FLORES 30.20 / 27.20. The pivot and register are
  the likely causes; do not call them promising.
- Native-script chatter is usable; **romanized input is not** without the
  IndicXlit pre-pass. With it, the romanized subset (9 authored segments) goes
  from 3.61 to 31.76 BLEU, but it still trails formal text and is not a
  headline.
- Indic→Indic quality is limited by both the pivot and the source style. A
  code-mixed Hindi message can become a transliterated Hindi string in Bengali
  output.

These numbers are useful for relative tracking and regression detection, not as
a claim of general translation quality. Do not compare the chat or IN22 scores
directly with published IndicTrans2 benchmarks: the domain, references, sample
size and preprocessing are different. FLORES is the exception: the INT8-vs-FP32
delta is a like-for-like comparison. Against the paper's Table 52 (211M
distilled, FLORES chrF++), hi→en is 66.0, bn→en 61.4, ta→en 59.4 and en→hi
59.3; ours are 65.36, 60.51, 58.51 and 57.87, i.e. 0.6–1.4 points lower. That is
consistent with port/preprocessing differences, not a different model.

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
| `bootstrap_ci.py` | Bootstrap CIs and paired deltas for any results TSV |
| `fast_bootstrap.py` | Sufficient-statistics bootstrap for large sets |
| `confidence_manual.py` | Manual-label precision/recall for the confidence marker |
| `fetch_in22.py` | Rebuild the gated IN22-Conv sample from line IDs |
| `eval_io.py` | Shared TSV loader with row-count assertions |

Re-run the quantization comparison:

```bash
uv run --with sacrebleu --with sentencepiece python docs/evaluation/flores_compare.py \
  docs/evaluation/flores_int8.tsv docs/evaluation/flores_fp32.tsv
```

(The committed INT8 file has 600 rows; the script compares the shared IDs.)

The romanized pre-pass uses `ai4bharat-transliteration` at evaluation time
only; the app ships the ONNX export. See [docs/xlit.md](../xlit.md).

`ai4bharat/IN22-Conv` is gated: accept the licence on the dataset page, run
`hf auth login`, then:

```bash
uv run --with huggingface_hub python docs/evaluation/fetch_in22.py /tmp/in22_eval.tsv
```

The sentence text is not committed; only the sampled line IDs and this script
are. The aggregate scores in this document are the reproducible artifact.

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

