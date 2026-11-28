#!/usr/bin/env python3
"""Convert IndicTrans2 Hugging Face `tokenizer_{src,tgt}.json` files into
compact, phone-friendly assets used by `:translation-core`.

The exported ONNX bundles ship Hugging Face fast-tokenizer JSONs.  They are
large (up to ~24 MB) and pull in a Rust runtime.  This script writes:

    src.vocab.tsv      id <TAB> token            (only ids < src_dict_size)
    src.merges.tsv     a <TAB> b                 (rank order = line order)
    src.added.tsv      token <TAB> id            (special tokens + language tags)
    src.properties     key = value
    tgt.*              same, for the target side
    fixtures.tsv       text <TAB> id,id,...      (for Kotlin unit tests)

The BPE algorithm implemented by `:translation-core` matches the HF tokenizer
for the tokenizers checked in by the export pipeline (see `--validate`).

Usage:
    python tools/prepare_tokenizer_assets.py \
        --src-json tokenizer_src.json --tgt-json tokenizer_tgt.json \
        --src-dict-size 122706 --tgt-dict-size 32296 \
        --name indic-en --out translation-core/src/main/resources/it2/indic_en \
        --validate

Only `tokenizers` is needed for `--validate`; asset generation is stdlib-only.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import unicodedata
from pathlib import Path
from typing import Iterable

SAMPLE_SENTENCES = {
    "en": [
        "This is a test sentence.",
        "Hello, how are you?",
        "I am going to the market today.",
        "Did you eat?",
        "This is very good!",
        "I like Hindi movies.",
        "Please help me.",
        "The weather is nice today.",
        "My name is Rahul.",
        "He went to school.",
        "Who will win the election?",
        "The quick brown fox jumps over the lazy dog.",
    ],
    "hi": [
        "यह एक परीक्षण वाक्य है।",
        "नमस्ते, आप कैसे हैं?",
        "मैं आज बाजार जा रहा हूँ।",
        "क्या आपने खाना खाया?",
        "यह बहुत अच्छा है!",
        "मुझे हिंदी फिल्में पसंद हैं।",
        "कृपया मेरी मदद करें।",
        "आज मौसम बहुत अच्छा है।",
        "मेरा नाम राहुल है।",
        "वह स्कूल गया।",
    ],
    "bn": [
        "এটি একটি পরীক্ষার বাক্য।",
        "নমস্কার, আপনি কেমন আছেন?",
        "আমি আজ বাজারে যাচ্ছি।",
        "আপনি কি খেয়েছেন?",
        "এটা খুব ভালো!",
        "আমার বাংলা সিনেমা ভালো লাগে।",
        "অনুগ্রহ করে আমাকে সাহায্য করুন।",
        "আজ আবহাওয়া খুব ভালো।",
        "আমার নাম রাহুল।",
        "সে স্কুলে গেছে।",
    ],
}


def _space_english(text: str) -> str:
    """Moses-style spacing around punctuation, matching IndicProcessor input."""
    text = re.sub(r"([.,!?;:])", r" \1 ", text)
    return re.sub(r"\s+", " ", text).strip()


def _load(path: Path) -> dict:
    with path.open(encoding="utf-8") as fh:
        return json.load(fh)


def _clean(value: str) -> str:
    if "\t" in value or "\n" in value or "\r" in value:
        raise ValueError(f"token contains a tab/newline: {value!r}")
    return value


def _write_vocab(path: Path, vocab: dict[str, int], dict_size: int) -> int:
    rows = sorted((int(i), tok) for tok, i in vocab.items() if int(i) < dict_size)
    with path.open("w", encoding="utf-8", newline="\n") as fh:
        for i, tok in rows:
            fh.write(f"{i}\t{_clean(tok)}\n")
    return len(rows)


def _write_merges(path: Path, merges: Iterable[list[str]]) -> int:
    count = 0
    with path.open("w", encoding="utf-8", newline="\n") as fh:
        for pair in merges:
            if len(pair) != 2:
                raise ValueError(f"unexpected merge entry: {pair!r}")
            fh.write(f"{_clean(pair[0])}\t{_clean(pair[1])}\n")
            count += 1
    return count


def _write_added(path: Path, added: list[dict]) -> int:
    with path.open("w", encoding="utf-8", newline="\n") as fh:
        for item in sorted(added, key=lambda a: int(a["id"])):
            fh.write(f"{_clean(str(item['content']))}\t{int(item['id'])}\n")
    return len(added)


def _write_properties(
    path: Path,
    *,
    name: str,
    side: str,
    dict_size: int,
    unk_id: int,
    eos_id: int,
    pad_id: int,
    bos_id: int,
    decoder_start_id: int,
    replacement: str,
    prepend_scheme: str,
    split: bool,
) -> None:
    lines = [
        f"name={name}",
        f"side={side}",
        f"dict_size={dict_size}",
        f"unk_id={unk_id}",
        f"eos_id={eos_id}",
        f"pad_id={pad_id}",
        f"bos_id={bos_id}",
        f"decoder_start_id={decoder_start_id}",
        f"replacement={replacement}",
        f"prepend_scheme={prepend_scheme}",
        f"split={str(split).lower()}",
    ]
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def _bpe_word(word: str, tok2id: dict[str, int], rank: dict[tuple[str, str], int]) -> list[str]:
    chars = list(word)
    while True:
        best_rank = None
        best_at = -1
        for i in range(len(chars) - 1):
            r = rank.get((chars[i], chars[i + 1]))
            if r is not None and (best_rank is None or r < best_rank):
                best_rank = r
                best_at = i
        if best_rank is None:
            return chars
        a, b = chars[best_at], chars[best_at + 1]
        merged: list[str] = []
        i = 0
        while i < len(chars):
            if i < len(chars) - 1 and chars[i] == a and chars[i + 1] == b:
                merged.append(a + b)
                i += 2
            else:
                merged.append(chars[i])
                i += 1
        chars = merged


def encode_compact(
    text: str,
    tok2id: dict[str, int],
    rank: dict[tuple[str, str], int],
    dict_size: int,
    unk_id: int,
    eos_id: int,
    replacement: str = "\u2581",
) -> list[int]:
    """Reference implementation of the Kotlin encoder (without language tags)."""
    text = unicodedata.normalize("NFKC", text)
    text = text.replace(" ", replacement)
    if not text.startswith(replacement):
        text = replacement + text
    words = [replacement + w for w in text.split(replacement) if w]
    ids: list[int] = []
    for word in words:
        for piece in _bpe_word(word, tok2id, rank):
            idx = tok2id.get(piece, unk_id)
            ids.append(idx if idx < dict_size else unk_id)
    ids.append(eos_id)
    return ids


def _validate(
    src_json: Path,
    tgt_json: Path,
    *,
    src_dict_size: int,
    tgt_dict_size: int,
    src_vocab: dict[str, int],
    src_rank: dict[tuple[str, str], int],
    tgt_vocab: dict[str, int],
    tgt_rank: dict[tuple[str, str], int],
    unk_id: int,
    eos_id: int,
) -> None:
    try:
        from tokenizers import Tokenizer
    except ImportError as exc:  # pragma: no cover - optional dependency
        raise SystemExit("--validate requires `pip install tokenizers`") from exc

    src_tok = Tokenizer.from_file(str(src_json))
    tgt_tok = Tokenizer.from_file(str(tgt_json))

    src_sents = SAMPLE_SENTENCES["hi"] + SAMPLE_SENTENCES["bn"]
    tgt_sents = SAMPLE_SENTENCES["en"]
    failures = 0
    for sent in src_sents:
        got = encode_compact(sent, src_vocab, src_rank, src_dict_size, unk_id, eos_id)
        exp = [
            i if i < src_dict_size else unk_id
            for i in src_tok.encode(sent).ids
        ]
        if got != exp:
            failures += 1
            print(f"[src] mismatch: {sent!r}\n  got={got[:30]}\n  exp={exp[:30]}")
    for sent in tgt_sents:
        got = encode_compact(sent, tgt_vocab, tgt_rank, tgt_dict_size, unk_id, eos_id)
        exp = [
            i if i < tgt_dict_size else unk_id
            for i in tgt_tok.encode(sent).ids
        ]
        if got != exp:
            failures += 1
            print(f"[tgt] mismatch: {sent!r}\n  got={got[:30]}\n  exp={exp[:30]}")
    if failures:
        raise SystemExit(f"compact tokenizer parity failed for {failures} sentence(s)")
    print(
        f"compact tokenizer parity OK ({len(src_sents)} src, {len(tgt_sents)} tgt sentences)"
    )


def _write_fixtures(
    path: Path,
    tokenizer_json: Path,
    sentences: list[str],
    dict_size: int,
    unk_id: int,
) -> None:
    from tokenizers import Tokenizer

    tok = Tokenizer.from_file(str(tokenizer_json))
    with path.open("w", encoding="utf-8", newline="\n") as fh:
        for sent in sentences:
            ids = [i if i < dict_size else unk_id for i in tok.encode(sent).ids]
            fh.write(f"{_clean(sent)}\t" + ",".join(str(i) for i in ids) + "\n")


def _write_decode_fixtures(
    path: Path,
    tokenizer_json: Path,
    sentences: list[str],
    dict_size: int,
    unk_id: int,
) -> None:
    from tokenizers import Tokenizer

    tok = Tokenizer.from_file(str(tokenizer_json))
    with path.open("w", encoding="utf-8", newline="\n") as fh:
        for sent in sentences:
            ids = [i if i < dict_size else unk_id for i in tok.encode(sent).ids]
            decoded = tok.decode(ids, skip_special_tokens=True)
            fh.write(",".join(str(i) for i in ids) + "\t" + _clean(decoded) + "\n")




def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--src-json", type=Path, required=True)
    parser.add_argument("--tgt-json", type=Path, required=True)
    parser.add_argument("--src-dict-size", type=int, required=True)
    parser.add_argument("--tgt-dict-size", type=int, required=True)
    parser.add_argument("--name", required=True)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--unk-id", type=int, default=3)
    parser.add_argument("--eos-id", type=int, default=2)
    parser.add_argument("--pad-id", type=int, default=1)
    parser.add_argument("--bos-id", type=int, default=0)
    parser.add_argument("--decoder-start-id", type=int, default=2)
    parser.add_argument("--validate", action="store_true")
    parser.add_argument("--fixtures", action="store_true")
    args = parser.parse_args()

    out: Path = args.out
    out.mkdir(parents=True, exist_ok=True)

    assets: dict[str, tuple[Path, dict, dict, dict[str, int]]] = {}
    for side, json_path, dict_size in (
        ("src", args.src_json, args.src_dict_size),
        ("tgt", args.tgt_json, args.tgt_dict_size),
    ):
        data = _load(json_path)
        model = data["model"]
        vocab = {str(k): int(v) for k, v in model["vocab"].items()}
        merges = [tuple(p) for p in model["merges"]]
        rank = {pair: i for i, pair in enumerate(merges)}

        vocab_path = out / f"{side}.vocab.tsv"
        merges_path = out / f"{side}.merges.tsv"
        added_path = out / f"{side}.added.tsv"
        props_path = out / f"{side}.properties"

        n_vocab = _write_vocab(vocab_path, vocab, dict_size)
        n_merges = _write_merges(merges_path, merges)
        n_added = _write_added(added_path, data.get("added_tokens", []))
        _write_properties(
            props_path,
            name=args.name,
            side=side,
            dict_size=dict_size,
            unk_id=args.unk_id,
            eos_id=args.eos_id,
            pad_id=args.pad_id,
            bos_id=args.bos_id,
            decoder_start_id=args.decoder_start_id,
            replacement="\u2581",
            prepend_scheme="always",
            split=True,
        )
        assets[side] = (json_path, vocab, rank, vocab)
        print(f"{side}: {n_vocab} vocab entries, {n_merges} merges, {n_added} added tokens")

    if args.validate:
        _validate(
            args.src_json,
            args.tgt_json,
            src_dict_size=args.src_dict_size,
            tgt_dict_size=args.tgt_dict_size,
            src_vocab=assets["src"][1],
            src_rank=assets["src"][2],
            tgt_vocab=assets["tgt"][1],
            tgt_rank=assets["tgt"][2],
            unk_id=args.unk_id,
            eos_id=args.eos_id,
        )

    if args.fixtures:
        if args.name == "indic-en":
            src_sents = SAMPLE_SENTENCES["hi"] + SAMPLE_SENTENCES["bn"]
            tgt_sents = [_space_english(s) for s in SAMPLE_SENTENCES["en"]]
        else:
            src_sents = SAMPLE_SENTENCES["en"]
            tgt_sents = SAMPLE_SENTENCES["hi"] + SAMPLE_SENTENCES["bn"]

        _write_fixtures(
            out / "src.fixtures.tsv",
            args.src_json,
            src_sents,
            args.src_dict_size,
            args.unk_id,
        )
        _write_fixtures(
            out / "tgt.fixtures.tsv",
            args.tgt_json,
            tgt_sents,
            args.tgt_dict_size,
            args.unk_id,
        )
        _write_decode_fixtures(
            out / "tgt.decode.tsv",
            args.tgt_json,
            tgt_sents,
            args.tgt_dict_size,
            args.unk_id,
        )
        print("wrote fixtures.tsv files")

    (out / "ATTRIBUTION.txt").write_text(
        "Derived from AI4Bharat IndicTrans2 tokenizers (MIT).\n"
        "AI4Bharat, IndicTrans2, TMLR 2023: "
        "https://github.com/AI4Bharat/IndicTrans2\n",
        encoding="utf-8",
    )


if __name__ == "__main__":
    main()
