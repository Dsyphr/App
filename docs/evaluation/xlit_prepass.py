#!/usr/bin/env python3
"""Transliterate romanized Indic words before MT, for evaluation only.

Words stay in Latin script when they are common English words (wordfreq Zipf
>= 4.0), which keeps "meeting", "link" and "email" intact while converting
"kal", "shaam" and "bhej". The app integration plan uses the same gate.

Run:
    uv run --python 3.10 --with ai4bharat-transliteration --with wordfreq \
      python docs/evaluation/xlit_prepass.py INPUT.tsv OUTPUT.tsv
"""
from __future__ import annotations

import re
import sys
import types
from pathlib import Path

# ai4bharat-transliteration imports urduhack at module load; the normalizer is
# only needed for Urdu, which this evaluation does not use.
urduhack = types.ModuleType("urduhack")
urduhack.normalize = lambda text: text
sys.modules.setdefault("urduhack", urduhack)

import torch  # noqa: E402

_torch_load = torch.load
torch.load = lambda *a, **kw: _torch_load(*a, **{**kw, "weights_only": False})

from ai4bharat.transliteration import XlitEngine  # noqa: E402
from wordfreq import zipf_frequency  # noqa: E402

WORD = re.compile(r"(?i)(?:https?://|www\.)\S+|\S+@\S+|[@#][\w]+|[A-Za-z]+")
ENGLISH_ZIPF = 4.0
# Short Hinglish particles ("se", "ko", "ek", "ho", "bhi") look frequent in
# English corpora, so the frequency gate alone leaves them in Latin script.
# Keep only unambiguous English function words in Latin.
ENGLISH_KEEP = {
    "the", "a", "an", "and", "or", "but", "if", "so", "to", "of", "in", "on",
    "at", "for", "is", "are", "am", "was", "were", "be", "been", "do", "does",
    "did", "not", "no", "yes", "you", "your", "my", "me", "we", "us", "our",
    "he", "she", "it", "they", "them", "his", "her", "its", "their", "this",
    "that", "these", "those", "with", "from", "by", "as", "up", "out", "just",
    "very", "can", "could", "will", "would", "should", "have", "has", "had",
    "here", "there", "what", "when", "where", "who", "how", "why", "thanks",
    "thank", "please", "ok", "okay", "hi", "hello", "hey", "bye", "good", "bad",
}


def is_romanized(text: str) -> bool:
    letters = [c for c in text if c.isalpha()]
    if not letters:
        return False
    latin = sum(c.isascii() for c in letters)
    return latin / len(letters) > 0.6


def main() -> int:
    src_path, out_path = Path(sys.argv[1]), Path(sys.argv[2])
    lines = src_path.read_text(encoding="utf-8").splitlines()
    header, body = lines[0], lines[1:]
    rows = [cols for cols in (line.split("\t") for line in body) if len(cols) >= 6]
    iso = {"hin_Deva": "hi", "ben_Beng": "bn", "tam_Taml": "ta"}
    available = sorted({iso[cols[1]] for cols in rows if cols[1] in iso})
    engine = XlitEngine(lang2use=available, beam_width=1, rescore=False)

    out = [header]
    changed = 0
    for cols in rows:
        source = cols[4]
        lang = iso.get(cols[1])
        if lang and is_romanized(source):
            words = WORD.findall(source)

            def convert(match: re.Match[str]) -> str:
                word = match.group(0)
                lower = word.lower()
                if len(word) < 2 or not word.isalpha() or lower in ENGLISH_KEEP:
                    return word
                if word.isupper():
                    return word
                limit = 5.0 if len(word) <= 3 else ENGLISH_ZIPF
                if zipf_frequency(lower, "en") >= limit:
                    return word
                try:
                    return engine.translit_word(word.lower(), lang_code=lang, topk=1)[0]
                except Exception:
                    return word

            def convert_part(part: str) -> str:
                # Keep handles, hashtags and anything URL-shaped intact.
                if part.startswith(("#", "@")) or re.search(r"[A-Za-z0-9][./@][A-Za-z0-9]", part):
                    return part
                return WORD.sub(convert, part)

            converted = "".join(
                piece if piece.isspace() else convert_part(piece)
                for piece in re.split(r"(\s+)", source)
            )
            if converted != source:
                changed += 1
            cols[4] = converted
        out.append("\t".join(cols))
    out_path.write_text("\n".join(out) + "\n", encoding="utf-8")
    print(f"rows={len(rows)} changed={changed} -> {out_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
