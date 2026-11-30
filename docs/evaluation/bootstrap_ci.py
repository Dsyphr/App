#!/usr/bin/env python3
"""Bootstrap confidence intervals for the evaluation tables.

Usage:
    python bootstrap_ci.py RESULTS.tsv [--group direction|style|none]
                                      [--compare OTHER.tsv]

With `--compare`, rows are matched by `id` and the interval is for the paired
score difference (RESULTS - OTHER), which is the right interval for an
improvement claim. Without it, the interval is for the corpus score itself.

Run with:
    uv run --with sacrebleu --with sentencepiece python docs/evaluation/bootstrap_ci.py ...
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
        return [r for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE) if r.get("hypothesis")]


def group_key(row: dict[str, str], mode: str) -> str:
    if mode == "style":
        return row.get("style", "all")
    if mode == "none":
        return "all"
    return f"{row['src']} → {row['tgt']}"


def score(rows: list[dict[str, str]], metric) -> float:
    hypotheses = [r["hypothesis"] for r in rows]
    references = [[r["reference"] for r in rows]]
    return metric.corpus_score(hypotheses, references).score


def interval(
    rows: list[dict[str, str]],
    compare: list[dict[str, str]] | None,
    metric,
    seed: int = 42,
) -> tuple[float, float]:
    rng = random.Random(seed)
    n = len(rows)
    values = []
    for _ in range(ITERATIONS):
        idx = [rng.randrange(n) for _ in range(n)]
        value = score([rows[i] for i in idx], metric)
        if compare is not None:
            value -= score([compare[i] for i in idx], metric)
        values.append(value)
    values.sort()
    return values[int(0.025 * ITERATIONS)], values[int(0.975 * ITERATIONS)]


def main() -> int:
    path = Path(sys.argv[1])
    mode = "direction"
    compare_path = None
    args = sys.argv[2:]
    for i, arg in enumerate(args):
        if arg == "--group":
            mode = args[i + 1]
        if arg == "--compare":
            compare_path = Path(args[i + 1])

    rows = load(path)
    compare = None
    if compare_path:
        other = {r["id"]: r for r in load(compare_path)}
        rows = [r for r in rows if r["id"] in other]
        compare = [other[r["id"]] for r in rows]

    groups: dict[str, list[int]] = defaultdict(list)
    for i, row in enumerate(rows):
        groups[group_key(row, mode)].append(i)

    metric_label = "Δ BLEU" if compare else "BLEU"
    print(f"| Group | N | {metric_label} | 95% CI | {'Δ chrF++' if compare else 'chrF++'} | 95% CI |")
    print("|---|---:|---:|---:|---:|---:|")
    for name, indices in groups.items():
        subset = [rows[i] for i in indices]
        paired = [compare[i] for i in indices] if compare else None
        b = score(subset, BLEU)
        c = score(subset, CHRF)
        if paired is not None:
            b -= score(paired, BLEU)
            c -= score(paired, CHRF)
        b_ci = interval(subset, paired, BLEU)
        c_ci = interval(subset, paired, CHRF)
        print(
            f"| {name} | {len(subset)} | {b:.2f} | {b_ci[0]:.2f}–{b_ci[1]:.2f} "
            f"| {c:.2f} | {c_ci[0]:.2f}–{c_ci[1]:.2f} |"
        )

    if compare is None:
        b = score(rows, BLEU)
        c = score(rows, CHRF)
        b_ci = interval(rows, None, BLEU)
        c_ci = interval(rows, None, CHRF)
        print(
            f"| **All** | **{len(rows)}** | **{b:.2f}** | **{b_ci[0]:.2f}–{b_ci[1]:.2f}** "
            f"| **{c:.2f}** | **{c_ci[0]:.2f}–{c_ci[1]:.2f}** |"
        )
    else:
        all_b = score(rows, BLEU) - score(compare, BLEU)
        all_c = score(rows, CHRF) - score(compare, CHRF)
        b_ci = interval(rows, compare, BLEU)
        c_ci = interval(rows, compare, CHRF)
        print(
            f"| **Paired delta** | **{len(rows)}** | **{all_b:+.2f}** | "
            f"**{b_ci[0]:+.2f}–{b_ci[1]:+.2f}** | **{all_c:+.2f}** | "
            f"**{c_ci[0]:+.2f}–{c_ci[1]:+.2f}** |"
        )
    return 0


if __name__ == "__main__":
    sys.exit(main())
