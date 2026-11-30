#!/usr/bin/env python3
"""Score with URLs/emails/handles/hashtags removed from both sides.

Re-appended protected tokens earn n-gram credit when the reference keeps them,
so the raw BLEU delta overstates translation quality. This strips them from
hypothesis and reference before scoring, and reports token survival separately.

Usage:
    python protected_stripped.py BASE.tsv XLIT.tsv [--strip]

BASE is the raw pipeline, XLIT the pre-pass. Both are matched by id.
"""
from __future__ import annotations

import csv
import random
import re
import sys
from pathlib import Path

from sacrebleu.metrics import BLEU, CHRF

BLEU = BLEU(tokenize="flores200", effective_order=True)
CHRF = CHRF(word_order=2)
PROTECTED = re.compile(r"(?i)(?:https?://|www\.)\S+|\S+@\S+|[@#]\w+")
ITERATIONS = 2000


def load(path: Path) -> dict[str, dict[str, str]]:
    with path.open(encoding="utf-8", newline="") as f:
        return {r["id"]: r for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE) if r.get("hypothesis")}


def clean(text: str) -> str:
    return re.sub(r"\s+", " ", PROTECTED.sub(" ", text)).strip()


def score(rows: list[dict[str, str]], strip: bool) -> tuple[float, float]:
    hypotheses = [clean(r["hypothesis"]) if strip else r["hypothesis"] for r in rows]
    references = [[clean(r["reference"]) if strip else r["reference"] for r in rows]]
    return (
        BLEU.corpus_score(hypotheses, references).score,
        CHRF.corpus_score(hypotheses, references).score,
    )


def delta_ci(base, xlit, metric, strip: bool) -> tuple[float, float, float]:
    rng = random.Random(42)
    n = len(base)
    values = []
    for _ in range(ITERATIONS):
        idx = [rng.randrange(n) for _ in range(n)]
        b = score([base[i] for i in idx], strip)[0 if metric is BLEU else 1]
        x = score([xlit[i] for i in idx], strip)[0 if metric is BLEU else 1]
        values.append(x - b)
    values.sort()
    return sum(values) / len(values), values[int(0.025 * ITERATIONS)], values[int(0.975 * ITERATIONS)]


def main() -> int:
    base = load(Path(sys.argv[1]))
    xlit = load(Path(sys.argv[2]))
    ids = [i for i in base if i in xlit]
    b = [base[i] for i in ids]
    x = [xlit[i] for i in ids]
    strip = "--strip" in sys.argv

    tokens = sum(len(PROTECTED.findall(r["source"])) for r in b)
    kept = sum(
        sum(1 for t in PROTECTED.findall(r["source"]) if t in r["hypothesis"])
        for r in b
    )
    print(f"ids={len(ids)} protected_tokens={kept}/{tokens}")
    for name, subset in [("base", b), ("xlit", x)]:
        raw = score(subset, False)
        stripped = score(subset, True)
        print(f"  {name}: raw BLEU/chrF {raw[0]:.2f}/{raw[1]:.2f}  stripped {stripped[0]:.2f}/{stripped[1]:.2f}")
    for metric, label in [(BLEU, "BLEU"), (CHRF, "chrF++")]:
        d, low, high = delta_ci(b, x, metric, True)
        print(f"  stripped paired delta {label}: {d:+.2f} [{low:+.2f}, {high:+.2f}]")
    return 0


if __name__ == "__main__":
    sys.exit(main())
