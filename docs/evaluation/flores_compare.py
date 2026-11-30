#!/usr/bin/env python3
"""Compare INT8 and FP32 ONNX outputs on the same FLORES segments.

Both files must come from ChatEvaluationTest with identical `id` order.

Run:
    uv run --with sacrebleu --with sentencepiece python docs/evaluation/flores_compare.py \
      /tmp/flores_int8.tsv /tmp/flores_fp32.tsv
"""
from __future__ import annotations

import csv
import random
import sys
from collections import defaultdict
from pathlib import Path

from sacrebleu.metrics import BLEU, CHRF

BLEU = BLEU(tokenize="flores200", effective_order=True)
CHRF = CHRF(word_order=2)

PAIR_NAMES = {
    ("hin_Deva", "eng_Latn"): "Hindi → English",
    ("eng_Latn", "hin_Deva"): "English → Hindi",
    ("ben_Beng", "eng_Latn"): "Bengali → English",
    ("tam_Taml", "eng_Latn"): "Tamil → English",
    ("hin_Deva", "ben_Beng"): "Hindi → Bengali",
    ("tam_Taml", "hin_Deva"): "Tamil → Hindi",
}


def load(path: Path) -> dict[str, dict[str, str]]:
    with path.open(encoding="utf-8", newline="") as f:
        return {r["id"]: r for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE)}


def score(rows: list[dict[str, str]]) -> tuple[float, float]:
    hypotheses = [r["hypothesis"] for r in rows]
    references = [[r["reference"] for r in rows]]
    return (
        BLEU.corpus_score(hypotheses, references).score,
        CHRF.corpus_score(hypotheses, references).score,
    )


def bootstrap_delta(
    int8_rows: list[dict[str, str]],
    fp32_rows: list[dict[str, str]],
    iterations: int = 400,
    seed: int = 42,
) -> tuple[float, float]:
    """Paired bootstrap of the corpus-BLEU difference (INT8 - FP32)."""
    rng = random.Random(seed)
    n = len(int8_rows)
    deltas = []
    for _ in range(iterations):
        sample = [rng.randrange(n) for _ in range(n)]
        hypotheses8 = [int8_rows[i]["hypothesis"] for i in sample]
        hypotheses32 = [fp32_rows[i]["hypothesis"] for i in sample]
        references = [[int8_rows[i]["reference"] for i in sample]]
        deltas.append(
            BLEU.corpus_score(hypotheses8, references).score
            - BLEU.corpus_score(hypotheses32, references).score
        )
    deltas.sort()
    return deltas[int(0.025 * iterations)], deltas[int(0.975 * iterations)]


def main() -> int:
    int8 = load(Path(sys.argv[1]))
    fp32 = load(Path(sys.argv[2]))
    ids = [i for i in int8 if i in fp32]
    if not ids:
        raise SystemExit("no shared ids")

    groups: dict[tuple[str, str], list[str]] = defaultdict(list)
    for i in ids:
        groups[(int8[i]["src"], int8[i]["tgt"])].append(i)

    print("| Pair | N | INT8 BLEU | FP32 BLEU | Δ BLEU | INT8 chrF++ | FP32 chrF++ | Δ chrF++ | Identical |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|---:|")
    all_int8, all_fp32 = [], []
    for pair, group in groups.items():
        i8 = [int8[i] for i in group]
        f32 = [fp32[i] for i in group]
        b8, c8 = score(i8)
        bf, cf = score(f32)
        same = sum(
            int8[i]["hypothesis"].strip() == fp32[i]["hypothesis"].strip() for i in group
        )
        print(
            f"| {PAIR_NAMES.get(pair, str(pair))} | {len(group)} | {b8:.2f} | {bf:.2f} | "
            f"{b8 - bf:+.2f} | {c8:.2f} | {cf:.2f} | {c8 - cf:+.2f} | {same}/{len(group)} |"
        )
        all_int8 += i8
        all_fp32 += f32

    b8, c8 = score(all_int8)
    bf, cf = score(all_fp32)
    same = sum(
        int8[i]["hypothesis"].strip() == fp32[i]["hypothesis"].strip() for i in ids
    )
    print(
        f"| **All** | **{len(ids)}** | **{b8:.2f}** | **{bf:.2f}** | **{b8 - bf:+.2f}** | "
        f"**{c8:.2f}** | **{cf:.2f}** | **{c8 - cf:+.2f}** | **{same}/{len(ids)}** |"
    )

    ratios = [
        len(int8[i]["hypothesis"]) / max(len(fp32[i]["hypothesis"]), 1) for i in ids
    ]
    print()
    print(f"Mean INT8/FP32 output length ratio: {sum(ratios) / len(ratios):.3f}")

    if "--bootstrap" in sys.argv:
        overall = bootstrap_delta(all_int8, all_fp32)
        print(
            f"Paired bootstrap, overall BLEU delta (INT8 - FP32): "
            f"{b8 - bf:+.2f} [{overall[0]:+.2f}, {overall[1]:+.2f}] (95%, 400 resamples)"
        )
        for pair, group in groups.items():
            i8 = [int8[i] for i in group]
            f32 = [fp32[i] for i in group]
            low, high = bootstrap_delta(i8, f32, iterations=300)
            delta = score(i8)[0] - score(f32)[0]
            print(
                f"  {PAIR_NAMES.get(pair, str(pair))}: {delta:+.2f} "
                f"[{low:+.2f}, {high:+.2f}] (n={len(group)}, 300 resamples)"
            )
    return 0


if __name__ == "__main__":
    sys.exit(main())
