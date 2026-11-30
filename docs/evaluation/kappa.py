#!/usr/bin/env python3
"""Cohen's kappa for two PHINC acceptability label files.

    python kappa.py LABELS_A.tsv LABELS_B.tsv [--results RESULTS.tsv]

Both files use `id<TAB>acceptable`. With `--results`, also prints each rater's
precision/recall against the shipped marker.
"""
from __future__ import annotations

import csv
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from confidence import current_heuristic, load  # noqa: E402


def read(path: str) -> dict[str, bool]:
    with open(path, encoding="utf-8", newline="") as f:
        return {
            r["id"]: r["acceptable"] == "1"
            for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE)
            if r.get("acceptable") in {"0", "1"}
        }


def main() -> int:
    a = read(sys.argv[1])
    b = read(sys.argv[2])
    ids = sorted(set(a) & set(b))
    agree = sum(a[i] == b[i] for i in ids)
    po = agree / len(ids)
    pa = sum(a[i] for i in ids) / len(ids)
    pb = sum(b[i] for i in ids) / len(ids)
    pe = pa * pb + (1 - pa) * (1 - pb)
    kappa = (po - pe) / (1 - pe) if pe < 1 else float("nan")
    print(f"n={len(ids)} agreement={po:.3f} kappa={kappa:.3f}")

    if "--results" in sys.argv:
        rows = {r.id: r for r in load(Path(sys.argv[sys.argv.index("--results") + 1]), "phinc", "manual")}
        for name, labels in [("A", a), ("B", b)]:
            tp = fp = fn = 0
            for i in ids:
                flagged = current_heuristic(rows[i])
                if flagged and not labels[i]:
                    tp += 1
                elif flagged:
                    fp += 1
                elif not labels[i]:
                    fn += 1
            precision = tp / (tp + fp) if tp + fp else float("nan")
            recall = tp / (tp + fn) if tp + fn else float("nan")
            print(f"  rater {name}: precision={precision:.2f} recall={recall:.2f}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
