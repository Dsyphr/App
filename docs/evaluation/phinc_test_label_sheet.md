# PHINC test — manual acceptability labels

This sheet is for the 200-row locked PHINC test set **with the IndicXlit
pre-pass**, i.e. what the app actually ships.

## Rubric

Label a row **acceptable (1)** if an English reader would understand the gist of
the source message and not be misled. Minor grammar, spelling, punctuation,
casing or word-order errors are fine. Proper nouns, loanwords, URLs, handles and
hashtags may stay in Latin script.

Label **not acceptable (0)** if:

- the main predicate or meaning is missing or wrong;
- the output is a copy of the romanized/Hindi source;
- the output is a transliteration rather than a translation;
- the output degenerates into repetition or empty filler;
- a dropped URL/hashtag/handle makes the message misleading.

Do not reward a fluent sentence that changes the meaning, and do not punish a
plain sentence that preserves it.

## How to label

`phinc_test_label_sheet.tsv` has one row per segment with `id`, `source`,
`hypothesis` and `reference`. Write your labels to
`phinc_test_labels_<rater>.tsv`:

```text
id	acceptable
phinc_t_001	1
phinc_t_002	0
```

Then compare raters:

```bash
uv run --with sacrebleu python docs/evaluation/confidence_manual.py \
  --labels docs/evaluation/phinc_test_labels_<rater>.tsv
```

Agreement (Cohen's kappa) and the marker's precision/recall should be reported
per rater and on the consensus. A single rater is not enough for a headline
claim; the current labels are one author's judgement and are marked as such.

Bengali and Tamil rows especially need a native speaker; the English gist is
not a substitute for judging those directions.
