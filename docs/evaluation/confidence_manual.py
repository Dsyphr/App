#!/usr/bin/env python3
"""Score the confidence marker against a manual PHINC label set.

The default 100-row sample is all 18 flagged rows plus 82 random unflagged rows
from the PHINC dev sample. Labels are a single author's judgement of whether the
hypothesis is an acceptable English translation; they are not native-speaker
adjudicated.

Run on another sheet:
    python docs/evaluation/confidence_manual.py \
      --results docs/evaluation/phinc_test_xlit_results.tsv \
      --labels docs/evaluation/phinc_test_labels_rater2.tsv
"""
from __future__ import annotations

import argparse
import csv
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from confidence import current_heuristic, load  # noqa: E402

ROOT = Path(__file__).resolve().parent


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--results", default=str(ROOT / "phinc_results.tsv"))
    parser.add_argument("--labels", default=str(ROOT / "phinc_manual_labels.tsv"))
    parser.add_argument("--dataset", default="phinc")
    args = parser.parse_args()

    rows = {r.id: r for r in load(Path(args.results), args.dataset, "manual")}
    labels: dict[str, bool] = {}
    with open(args.labels, encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE):
            labels[r["id"]] = r["acceptable"] == "1"

    tp = fp = fn = tn = 0
    for row_id, acceptable in labels.items():
        bad = not acceptable
        flagged = current_heuristic(rows[row_id])
        if flagged and bad:
            tp += 1
        elif flagged:
            fp += 1
        elif bad:
            fn += 1
        else:
            tn += 1
    precision = tp / (tp + fp) if tp + fp else float("nan")
    recall = tp / (tp + fn) if tp + fn else float("nan")
    print(f"rows={len(labels)} acceptable={tn + fp} bad={tp + fn}")
    print(f"flagged={tp + fp} tp={tp} fp={fp} fn={fn} tn={tn}")
    print(f"precision={precision:.2f} recall={recall:.2f}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
