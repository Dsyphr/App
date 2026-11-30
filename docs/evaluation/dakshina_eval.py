#!/usr/bin/env python3
"""Top-1 transliteration accuracy on the Dakshina lexicon test sets.

Dakshina is Google Research's romanization benchmark
(https://github.com/google-research-datasets/dakshina, CC-BY-SA 4.0).
Each test row is `native<TAB>romanized<TAB>count`; this script measures
romanized -> native, which is the direction the app needs.

Run:
    uv run --python 3.10 --with ai4bharat-transliteration \
      python docs/evaluation/dakshina_eval.py LANG [LIMIT] [BEAM]
"""
from __future__ import annotations

import sys
import types
from pathlib import Path

urduhack = types.ModuleType("urduhack")
urduhack.normalize = lambda text: text
sys.modules.setdefault("urduhack", urduhack)

import torch  # noqa: E402

_torch_load = torch.load
torch.load = lambda *a, **kw: _torch_load(*a, **{**kw, "weights_only": False})

from ai4bharat.transliteration import XlitEngine  # noqa: E402

DATA = Path("/tmp/opencode/dakshina/dakshina_dataset_v1.0")
BATCH = 256


def load_pairs(lang: str, limit: int) -> list[tuple[str, set[str]]]:
    path = DATA / lang / "lexicons" / f"{lang}.translit.sampled.test.tsv"
    pairs: dict[str, set[str]] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        cols = line.split("\t")
        if len(cols) < 2:
            continue
        native, roman = cols[0].strip(), cols[1].strip()
        if native and roman:
            pairs.setdefault(roman, set()).add(native)
    return list(pairs.items())[:limit]


def main() -> int:
    lang = sys.argv[1]
    limit = int(sys.argv[2]) if len(sys.argv) > 2 else 3000
    beam = int(sys.argv[3]) if len(sys.argv) > 3 else 1
    pairs = load_pairs(lang, limit)
    engine = XlitEngine(lang2use=[lang], beam_width=beam, rescore=False)

    correct = 0
    errors = []
    for start in range(0, len(pairs), BATCH):
        batch = pairs[start : start + BATCH]
        result = engine.batch_transliterate_words(
            [roman for roman, _ in batch], src_lang="en", tgt_lang=lang, topk=1
        )[0]
        for (roman, natives), predicted in zip(batch, result):
            if predicted in natives:
                correct += 1
            elif len(errors) < 15:
                errors.append((roman, sorted(natives)[0], predicted))
        print(f"{min(start + BATCH, len(pairs))}/{len(pairs)}", flush=True)

    print(f"\n{lang}: accepted {correct}/{len(pairs)} = {correct / len(pairs):.2%} (beam {beam})")
    for roman, native, predicted in errors:
        print(f"  {roman}: expected {native}, got {predicted}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
