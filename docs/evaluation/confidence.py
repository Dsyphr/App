#!/usr/bin/env python3
"""Measure the chat low-confidence heuristic against reference-based labels.

The heuristic is a Python mirror of
`app/src/main/java/io/github/dsyphr/ui/chat/TranslationConfidence.kt`.
References label a translation as useful or not; they are not part of the app
heuristic.

Primary label: sentence chrF++ < 20. A second table keeps exact copies in the
label so the effect of that overlap is visible.

Run:
    uv run --with sacrebleu --with sentencepiece python docs/evaluation/confidence.py
"""
from __future__ import annotations

import csv
import re
import sys
from dataclasses import dataclass
from pathlib import Path

from sacrebleu.metrics import CHRF

ROOT = Path(__file__).resolve().parent
CHRF = CHRF(word_order=2)

URL_OR_EMAIL = re.compile(r"(?i)\b(?:https?://|www\.)\S+|\S+@\S+")
LATIN = re.compile(r"[A-Za-z]")
TOKEN = re.compile(r"[A-Za-z\u0900-\u097F\u0980-\u09FF\u0B80-\u0BFF]+")

INDIC = {
    "hin_Deva": "\u0900-\u097F",
    "ben_Beng": "\u0980-\u09FF",
    "tam_Taml": "\u0B80-\u0BFF",
}


@dataclass
class Row:
    dataset: str
    pipeline: str
    id: str
    src: str
    tgt: str
    source: str
    reference: str
    hypothesis: str
    romanized: bool = False

    @property
    def is_english(self) -> bool:
        return self.tgt == "eng_Latn"

    @property
    def chrf(self) -> float:
        return CHRF.sentence_score(self.hypothesis, [self.reference]).score

    @property
    def copied(self) -> bool:
        return self.source.strip().casefold() == self.hypothesis.strip().casefold()


def is_romanized(text: str) -> bool:
    letters = [c for c in text if c.isalpha()]
    if not letters:
        return False
    latin = sum(c.isascii() for c in letters)
    return latin / len(letters) > 0.6


def load(path: Path, dataset: str, pipeline: str) -> list[Row]:
    rows = []
    with path.open(encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE):
            if not r.get("hypothesis"):
                continue
            rows.append(
                Row(
                    dataset=dataset,
                    pipeline=pipeline,
                    id=r["id"],
                    src=r["src"],
                    tgt=r["tgt"],
                    source=r["source"],
                    reference=r["reference"],
                    hypothesis=r["hypothesis"],
                    romanized=is_romanized(r["source"]),
                )
            )
    return rows


def letters(text: str) -> int:
    return sum(ch.isalpha() for ch in text)


def latin_letters(text: str) -> int:
    return len(LATIN.findall(text))


def target_script_letters(text: str, tgt: str) -> int:
    pattern = INDIC.get(tgt)
    if not pattern:
        return 0
    return len(re.findall(f"[{pattern}]", text))


def current_heuristic(row: Row) -> bool:
    """Mirror of TranslationConfidence.isLow (v1.0.10)."""
    src, out = row.source.strip(), row.hypothesis.strip()
    if not src or not out:
        return True
    if src.casefold() == out.casefold():
        return True
    stripped = URL_OR_EMAIL.sub(" ", out)
    count = letters(stripped)
    if not row.is_english and count and latin_letters(stripped) / count > 0.25:
        return True
    ratio = len(out) / max(len(src), 1)
    return ratio < 0.35 or ratio > 3.0


def content_tokens(text: str) -> set[str]:
    stop = {
        "the", "a", "an", "and", "or", "but", "to", "of", "in", "on", "at", "for",
        "is", "are", "was", "were", "be", "been", "am", "i", "you", "he", "she",
        "it", "we", "they", "me", "him", "her", "us", "them", "my", "your", "his",
        "its", "our", "their", "this", "that", "these", "those", "with", "from",
        "as", "by", "so", "if", "not", "no", "yes", "do", "does", "did", "have",
        "has", "had", "will", "would", "can", "could", "should", "there", "here",
        "what", "when", "where", "who", "how", "why", "very", "just", "also",
    }
    return {
        t.casefold()
        for t in TOKEN.findall(URL_OR_EMAIL.sub(" ", text))
        if len(t) >= 3 and t.casefold() not in stop
    }


def improved_heuristic(row: Row) -> bool:
    """Candidate v2: script coverage plus romanized-copy detection."""
    src, out = row.source.strip(), row.hypothesis.strip()
    if not src or not out:
        return True
    if src.casefold() == out.casefold():
        return True

    ratio = len(out) / max(len(src), 1)
    if ratio < 0.4 or ratio > 2.6:
        return True

    stripped = URL_OR_EMAIL.sub(" ", out)
    count = letters(stripped)
    if not row.is_english:
        if not count:
            return True
        native = target_script_letters(stripped, row.tgt)
        if native / count < 0.5:
            return True
        if latin_letters(stripped) / count > 0.15:
            return True
        return False

    src_tokens = content_tokens(src)
    if not src_tokens:
        return False
    kept = len(src_tokens & content_tokens(out)) / len(src_tokens)
    return kept >= 0.6 and ratio < 1.5


def metrics(rows: list[Row], flag, label) -> dict[str, float]:
    tp = fp = fn = tn = 0
    for r in rows:
        bad = label(r)
        predicted = flag(r)
        if predicted and bad:
            tp += 1
        elif predicted:
            fp += 1
        elif bad:
            fn += 1
        else:
            tn += 1
    precision = tp / (tp + fp) if tp + fp else 0.0
    recall = tp / (tp + fn) if tp + fn else 0.0
    f1 = 2 * precision * recall / (precision + recall) if precision + recall else 0.0
    return {
        "n": len(rows),
        "bad": tp + fn,
        "flagged": tp + fp,
        "tp": tp, "fp": fp, "fn": fn, "tn": tn,
        "precision": precision,
        "recall": recall,
        "f1": f1,
        "accuracy": (tp + tn) / len(rows) if rows else 0.0,
    }


def fmt(name: str, m: dict[str, float]) -> str:
    return (
        f"| {name} | {m['n']} | {m['bad']} | {m['flagged']} | "
        f"{m['precision']:.2f} | {m['recall']:.2f} | {m['f1']:.2f} | {m['accuracy']:.2f} |"
    )


def auc(rows: list[Row], score, label) -> float:
    pairs = sorted(((score(r), label(r)) for r in rows))
    positives = sum(1 for _, bad in pairs if bad)
    negatives = len(pairs) - positives
    if not positives or not negatives:
        return float("nan")
    rank_sum = 0.0
    for i, (_, bad) in enumerate(pairs, 1):
        if bad:
            rank_sum += i
    return (rank_sum - positives * (positives + 1) / 2) / (positives * negatives)


def main() -> None:
    raw_chat = load(ROOT / "results.tsv", "chat", "raw")
    xlit_chat = load(ROOT / "results_xlit.tsv", "chat", "xlit")
    raw_phinc = load(ROOT / "phinc_results.tsv", "phinc", "raw")
    xlit_phinc = load(ROOT / "phinc_xlit_results.tsv", "phinc", "xlit")

    chrf_only = lambda r: r.chrf < 20
    with_copies = lambda r: r.chrf < 20 or r.copied

    groups = [
        ("chat · raw", raw_chat),
        ("chat · Xlit", xlit_chat),
        ("PHINC · raw", raw_phinc),
        ("PHINC · Xlit", xlit_phinc),
        ("combined · raw (chat + PHINC)", raw_chat + raw_phinc),
        ("combined · Xlit (chat + PHINC)", xlit_chat + xlit_phinc),
    ]

    print("Primary label: sentence chrF++ < 20 (copies are not included).")
    print()
    print("| Set | N | Bad | Flagged | Precision | Recall | F1 | Accuracy |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|")
    for name, rows in groups:
        print(fmt(name, metrics(rows, current_heuristic, chrf_only)))

    print()
    print("Label also includes exact copies (the shipped heuristic detects those directly).")
    print()
    print("| Set | N | Bad | Flagged | Precision | Recall | F1 | Accuracy |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|")
    for name, rows in groups:
        print(fmt(name, metrics(rows, current_heuristic, with_copies)))

    indic_raw = [r for r in raw_chat if not r.is_english]
    indic_xlit = [r for r in xlit_chat if not r.is_english]
    print()
    print("Indic-target chat only (31 rows each; the raw set has 5 bad rows, so")
    print("treat rates as descriptive, not as an estimate).")
    print()
    print("| Set | Rule | Flagged | Precision | Recall |")
    print("|---|---|---:|---:|---:|")
    for name, rows in [("raw", indic_raw), ("Xlit", indic_xlit)]:
        for rule_name, rule in [
            ("shipped heuristic", current_heuristic),
            ("romanized input", lambda r: r.romanized),
            ("shipped OR romanized", lambda r: current_heuristic(r) or r.romanized),
        ]:
            m = metrics(rows, rule, chrf_only)
            print(f"| {name} | {rule_name} | {m['flagged']} | {m['precision']:.2f} | {m['recall']:.2f} |")

    print()
    print("Rank AUC (chrF++ < 20 label), excluding the 31-row Indic subset:")
    print()
    print("| Set | AUC shipped | AUC candidate v2 |")
    print("|---|---:|---:|")
    for name, rows in [
        ("chat · raw", raw_chat),
        ("chat · Xlit", xlit_chat),
        ("PHINC · raw", raw_phinc),
        ("PHINC · Xlit", xlit_phinc),
    ]:
        print(
            f"| {name} | {auc(rows, lambda r: 1.0 if current_heuristic(r) else 0.0, chrf_only):.2f} "
            f"| {auc(rows, lambda r: 1.0 if improved_heuristic(r) else 0.0, chrf_only):.2f} |"
        )

    print()
    print("Exact copies:")
    for name, rows in groups:
        copies = sum(r.copied for r in rows)
        print(f"  {name}: {copies}/{len(rows)}")


if __name__ == "__main__":
    sys.exit(main())
