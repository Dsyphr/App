#!/usr/bin/env python3
"""Score docs/evaluation/results.tsv with sacrebleu.

Requires: uv run --with sacrebleu --with sentencepiece python score.py
"""
import collections
import csv
import re
import sys
from pathlib import Path

from sacrebleu.metrics import BLEU, CHRF

ROOT = Path(__file__).resolve().parent
ROWS = list(csv.DictReader((ROOT / "results.tsv").open(), delimiter="\t", quoting=csv.QUOTE_NONE))


def score(rows):
    hyps = [row["hypothesis"] for row in rows]
    refs = [[row["reference"] for row in rows]]
    bleu = BLEU(tokenize="flores200", effective_order=True).corpus_score(hyps, refs).score
    chrf = CHRF(word_order=2).corpus_score(hyps, refs).score
    return f"{bleu:.2f}\t{chrf:.2f}"


def table(title, groups):
    print(title)
    print("group\tN\tBLEU\tchrF++")
    for name, rows in groups.items():
        print(f"{name}\t{len(rows)}\t{score(rows)}")


def main():
    by_direction = collections.defaultdict(list)
    by_style = collections.defaultdict(list)
    for row in ROWS:
        by_direction[f"{row['src']}->{row['tgt']}"].append(row)
        by_style[row["style"]].append(row)

    table("Direction", by_direction)
    print()
    table("Style", by_style)
    print()

    copies = sum(r["source"].strip() == r["hypothesis"].strip() for r in ROWS)
    emoji = re.compile(r"[\U0001F300-\U0001FAFF\u2600-\u27BF]")
    emoji_ref = [r for r in ROWS if emoji.search(r["reference"])]
    emoji_lost = sum(not emoji.search(r["hypothesis"]) for r in emoji_ref)
    print(f"exact_copies\t{copies}/{len(ROWS)}")
    print(f"emoji_lost\t{emoji_lost}/{len(emoji_ref)}")


if __name__ == "__main__":
    sys.exit(main())
