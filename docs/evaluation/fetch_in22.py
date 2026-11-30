#!/usr/bin/env python3
"""Rebuild the IN22-Conv evaluation TSV from the gated dataset.

The sentence text is deliberately not committed to this repository. Accept the
dataset terms on Hugging Face, run `hf auth login`, then:

    uv run --with huggingface_hub python docs/evaluation/fetch_in22.py /tmp/in22_eval.tsv

The sampled line IDs are in `in22_sample_ids.txt` (0-based, aligned across
languages because IN22-Conv is n-way parallel).
"""
from __future__ import annotations

import sys
import tarfile
from pathlib import Path

from huggingface_hub import hf_hub_download

ROOT = Path(__file__).resolve().parent
PAIRS = [
    ("hin_Deva", "eng_Latn"),
    ("eng_Latn", "hin_Deva"),
    ("ben_Beng", "eng_Latn"),
    ("tam_Taml", "eng_Latn"),
    ("hin_Deva", "ben_Beng"),
    ("tam_Taml", "hin_Deva"),
]


def main() -> int:
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("/tmp/in22_eval.tsv")
    ids = [int(line) for line in (ROOT / "in22_sample_ids.txt").read_text().split()]
    archive = hf_hub_download(
        "ai4bharat/IN22-Conv", "IN22_benchmark.tar.gz", repo_type="dataset"
    )
    lines: dict[str, list[str]] = {}
    with tarfile.open(archive) as tar:
        for lang in {lang for pair in PAIRS for lang in pair}:
            member = tar.extractfile(f"IN22_benchmark/conv/test.{lang}")
            if member is None:
                raise SystemExit(f"missing test.{lang}")
            lines[lang] = member.read().decode("utf-8").splitlines()

    rows = ["id\tsrc\ttgt\tstyle\tsource\treference"]
    for index, (src, tgt) in enumerate(PAIRS, 1):
        for n, line_id in enumerate(ids, 1):
            rows.append(
                f"in22_{index}_{n:03d}\t{src}\t{tgt}\tconversational\t"
                f"{lines[src][line_id].strip()}\t{lines[tgt][line_id].strip()}"
            )
    out.write_text("\n".join(rows) + "\n", encoding="utf-8")
    print(f"wrote {len(rows) - 1} rows to {out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
