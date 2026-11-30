#!/usr/bin/env python3
"""Fast bootstrap using per-segment sufficient statistics.

`bootstrap_ci.py` rescoring the corpus 2,000 times is too slow for the full
FLORES set. This precomputes BLEU/chrF++ statistics once per segment and sums
the resampled statistics, which is how sacrebleu's own paired bootstrap works.

FLORES rows are grouped by sentence id (the last four digits), so a sentence is
resampled jointly across all six directions when `--group none` is used.

    python fast_bootstrap.py RESULTS.tsv [--group direction|none]
                                        [--compare OTHER.tsv] [--iterations 2000]
"""
from __future__ import annotations

import csv
import os
import random
import sys
from collections import defaultdict
from pathlib import Path

from sacrebleu.metrics import BLEU, CHRF

BLEU = BLEU(tokenize="flores200", effective_order=True)
CHRF = CHRF(word_order=2)
ITERATIONS = int(os.environ.get("BOOTSTRAP_ITERATIONS", "2000"))


def load(path: Path) -> list[dict[str, str]]:
    with path.open(encoding="utf-8", newline="") as f:
        return [
            r for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE)
            if r.get("hypothesis")
        ]


def segment_stats(rows: list[dict[str, str]], metric):
    return [
        metric._extract_corpus_statistics([r["hypothesis"]], [[r["reference"]]])[0]
        for r in rows
    ]


def sum_stats(stats, indices):
    total = None
    for i in indices:
        item = stats[i]
        if total is None:
            total = list(item)
        else:
            total = [a + b for a, b in zip(total, item)]
    return total


def group_key(row: dict[str, str], mode: str) -> str:
    if mode == "direction":
        return f"{row['src']} → {row['tgt']}"
    return row["id"].split("_")[-1]


def main() -> int:
    rows = load(Path(sys.argv[1]))
    mode = "direction"
    compare_path = None
    args = sys.argv[2:]
    for i, arg in enumerate(args):
        if arg == "--group":
            mode = args[i + 1]
        if arg == "--compare":
            compare_path = Path(args[i + 1])

    compare = None
    if compare_path:
        other = {r["id"]: r for r in load(compare_path)}
        rows = [r for r in rows if r["id"] in other]
        compare = [other[r["id"]] for r in rows]

    stats_b = segment_stats(rows, BLEU)
    stats_c = segment_stats(rows, CHRF)
    if compare:
        stats_b_other = segment_stats(compare, BLEU)
        stats_c_other = segment_stats(compare, CHRF)

    rng = random.Random(42)
    by_sentence: dict[str, list[int]] = defaultdict(list)
    for i, row in enumerate(rows):
        by_sentence[row["id"].split("_")[-1]].append(i)

    groups: dict[str, list[int]] = defaultdict(list)
    if mode == "none":
        groups["all"] = list(range(len(rows)))
    else:
        for i, row in enumerate(rows):
            groups[group_key(row, mode)].append(i)

    def resample(indices: list[int]) -> list[int]:
        if mode == "none":
            keys = list(by_sentence)
            chosen = [rng.choice(keys) for _ in keys]
            return [i for key in chosen for i in by_sentence[key]]
        return [rng.choice(indices) for _ in indices]

    print("| Group | N | BLEU | 95% CI | chrF++ | 95% CI |")
    print("|---|---:|---:|---:|---:|---:|")
    for name, indices in groups.items():
        b = BLEU._compute_score_from_stats(sum_stats(stats_b, indices)).score
        c = CHRF._compute_score_from_stats(sum_stats(stats_c, indices)).score
        db, dc = [], []
        for _ in range(ITERATIONS):
            sample = resample(indices)
            sb = sum_stats(stats_b, sample)
            sc = sum_stats(stats_c, sample)
            if compare:
                db.append(
                    BLEU._compute_score_from_stats(sb).score
                    - BLEU._compute_score_from_stats(sum_stats(stats_b_other, sample)).score
                )
                dc.append(
                    CHRF._compute_score_from_stats(sc).score
                    - CHRF._compute_score_from_stats(sum_stats(stats_c_other, sample)).score
                )
            else:
                db.append(BLEU._compute_score_from_stats(sb).score)
                dc.append(CHRF._compute_score_from_stats(sc).score)
        db.sort(); dc.sort()
        print(
            f"| {name} | {len(indices)} | {b:.2f} | {db[int(.025 * ITERATIONS)]:.2f}–{db[int(.975 * ITERATIONS)]:.2f} "
            f"| {c:.2f} | {dc[int(.025 * ITERATIONS)]:.2f}–{dc[int(.975 * ITERATIONS)]:.2f} |"
        )
    return 0


if __name__ == "__main__":
    sys.exit(main())
