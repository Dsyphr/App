#!/usr/bin/env python3
"""Measure the chat low-confidence heuristic against reference-based labels.

The heuristic is a Python mirror of
`app/src/main/java/io/github/dsyphr/ui/chat/TranslationConfidence.kt`.
References are used only to label a translation as useful or not; they are not
part of the app heuristic.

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
    "mar_Deva": "\u0900-\u097F",
    "guj_Gujr": "\u0A80-\u0AFF",
    "pan_Guru": "\u0A00-\u0A7F",
    "tel_Telu": "\u0C00-\u0C7F",
    "kan_Knda": "\u0C80-\u0CFF",
    "mal_Mlym": "\u0D00-\u0D7F",
    "ory_Orya": "\u0B00-\u0B7F",
}

STOPWORDS = {
    "the", "a", "an", "and", "or", "but", "to", "of", "in", "on", "at", "for",
    "is", "are", "was", "were", "be", "been", "am", "i", "you", "he", "she",
    "it", "we", "they", "me", "him", "her", "us", "them", "my", "your", "his",
    "its", "our", "their", "this", "that", "these", "those", "with", "from",
    "as", "by", "so", "if", "not", "no", "yes", "do", "does", "did", "have",
    "has", "had", "will", "would", "can", "could", "should", "there", "here",
    "what", "when", "where", "who", "how", "why", "very", "just", "also",
}


@dataclass
class Row:
    dataset: str
    id: str
    src: str
    tgt: str
    source: str
    reference: str
    hypothesis: str

    @property
    def is_english(self) -> bool:
        return self.tgt == "eng_Latn"

    @property
    def chrf(self) -> float:
        return CHRF.sentence_score(self.hypothesis, [self.reference]).score


def load(path: Path, dataset: str) -> list[Row]:
    rows = []
    with path.open(encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f, delimiter="\t"):
            if not r.get("hypothesis"):
                continue
            rows.append(
                Row(
                    dataset=dataset,
                    id=r["id"],
                    src=r["src"],
                    tgt=r["tgt"],
                    source=r["source"],
                    reference=r["reference"],
                    hypothesis=r["hypothesis"],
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
    return {
        t.casefold()
        for t in TOKEN.findall(URL_OR_EMAIL.sub(" ", text))
        if len(t) >= 3 and t.casefold() not in STOPWORDS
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
        # A translation into an Indic language must mostly use that script.
        if native / count < 0.5:
            return True
        # Romanized copies that got script-converted still keep Latin words.
        if latin_letters(stripped) / count > 0.15:
            return True
        return False

    # English target: the usual failure is a romanized Indic source left in
    # place. English chat also mixes Latin words, so only flag when most of the
    # source content survives verbatim and the output barely grew.
    src_tokens = content_tokens(src)
    if not src_tokens:
        return False
    kept = len(src_tokens & content_tokens(out)) / len(src_tokens)
    return kept >= 0.6 and ratio < 1.5


def auc(rows: list[Row], score) -> float:
    """Rank AUC of score as a 'low confidence' ranking, labelled by chrf<20."""
    pairs = sorted(((score(r), r.chrf < 20) for r in rows))
    positives = sum(1 for _, bad in pairs if bad)
    negatives = len(pairs) - positives
    if not positives or not negatives:
        return float("nan")
    rank_sum = 0.0
    for i, (_, bad) in enumerate(pairs, 1):
        if bad:
            rank_sum += i
    return (rank_sum - positives * (positives + 1) / 2) / (positives * negatives)


def metrics(rows: list[Row], flag) -> dict[str, float]:
    tp = fp = fn = tn = 0
    for r in rows:
        bad = r.chrf < 20 or r.source.strip().casefold() == r.hypothesis.strip().casefold()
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


def report(rows: list[Row]) -> None:
    print("| Set | N | Bad | Flagged | Precision | Recall | F1 | Accuracy |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|")
    groups = {
        "chat (all)": rows,
        "chat Indic targets": [r for r in rows if not r.is_english],
        "chat English target": [r for r in rows if r.is_english],
        "PHINC (Hi→En, real)": [r for r in rows if r.dataset == "phinc"],
    }
    for name, subset in groups.items():
        if not subset:
            continue
        print(fmt(f"{name} · v1.0.10", metrics(subset, current_heuristic)))
        print(fmt(f"{name} · candidate v2", metrics(subset, improved_heuristic)))

    print()
    print("| Set | AUC v1.0.10 | AUC v2 |")
    print("|---|---:|---:|")
    for name, subset in groups.items():
        if not subset:
            continue
        print(
            f"| {name} | {auc(subset, lambda r: 1.0 if current_heuristic(r) else 0.0):.2f} "
            f"| {auc(subset, lambda r: 1.0 if improved_heuristic(r) else 0.0):.2f} |"
        )

    print()
    print("| Latin threshold (Indic targets) | Precision | Recall | F1 |")
    print("|---:|---:|---:|---:|")
    indic = [r for r in rows if not r.is_english]
    for threshold in (0.10, 0.15, 0.20, 0.25, 0.30, 0.40, 0.50):
        def flag(r, t=threshold):
            src, out = r.source.strip(), r.hypothesis.strip()
            if not src or not out:
                return True
            if src.casefold() == out.casefold():
                return True
            stripped = URL_OR_EMAIL.sub(" ", out)
            count = letters(stripped)
            if count and latin_letters(stripped) / count > t:
                return True
            ratio = len(out) / max(len(src), 1)
            return ratio < 0.35 or ratio > 3.0
        m = metrics(indic, flag)
        print(f"| {threshold:.2f} | {m['precision']:.2f} | {m['recall']:.2f} | {m['f1']:.2f} |")

    print()
    print("Label = exact copy or sentence chrF++ < 20. Candidate v2 is not shipped.")


def main() -> None:
    rows = load(ROOT / "results.tsv", "chat")
    for extra in sorted(ROOT.glob("phinc_results.tsv")):
        rows += load(extra, "phinc")
    report(rows)


if __name__ == "__main__":
    sys.exit(main())
