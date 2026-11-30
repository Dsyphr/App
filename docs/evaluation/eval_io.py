#!/usr/bin/env python3
"""Shared TSV loading with row-count assertions.

A silent parse drop is the worst failure mode in an evaluation pipeline. All
scripts read through `load_rows`, which disables CSV quote handling and checks
the expected row count for known files.
"""
from __future__ import annotations

import csv
from pathlib import Path

EXPECTED = {
    "results.tsv": 64,
    "results_xlit.tsv": 64,
    "phinc_results.tsv": 100,
    "phinc_xlit_results.tsv": 100,
    "phinc_test_results.tsv": 200,
    "phinc_test_xlit_results.tsv": 200,
    "phinc_test2_results.tsv": 200,
    "phinc_test2_xlit_results.tsv": 200,
    "flores_int8.tsv": 600,
    "flores_fp32.tsv": 300,
    "flores_full_int8.tsv": 6072,
    "in22_int8.tsv": 600,
}

GROUPS = {
    "flores_full_int8.tsv": 1012,
    "flores_int8.tsv": 100,
    "flores_fp32.tsv": 50,
    "in22_int8.tsv": 100,
}


def load_rows(path: str | Path, delimiter: str = "\t") -> list[dict[str, str]]:
    with open(path, encoding="utf-8", newline="") as f:
        rows = [
            r for r in csv.DictReader(f, delimiter=delimiter, quoting=csv.QUOTE_NONE)
            if r.get("hypothesis")
        ]
    name = Path(path).name
    expected = EXPECTED.get(name)
    if expected is not None and len(rows) != expected:
        raise SystemExit(f"{path}: expected {expected} rows, got {len(rows)}")
    per_group = GROUPS.get(name)
    if per_group is not None:
        counts: dict[tuple[str, str], int] = {}
        for r in rows:
            key = (r["src"], r["tgt"])
            counts[key] = counts.get(key, 0) + 1
        bad = {k: v for k, v in counts.items() if v != per_group}
        if bad:
            raise SystemExit(f"{path}: expected {per_group} rows per direction, got {bad}")
    return rows
