#!/usr/bin/env python3
"""Build (or merge) the Android model manifest for one IndicTrans2 bundle.

The app expects the five ONNX/weight files to live in a flat directory per
direction.  This script records their sizes and SHA-256 digests so the
downloader can resume and verify them.

Example:
    python tools/build_manifest.py \
        --direction indic-en \
        --bundle scratch/indic-en-onnx-int8 \
        --base-url https://huggingface.co/me/dsyphr-indictrans2-mobile/resolve/main/indic-en/ \
        --version 2026-11-28 \
        --out translation-android/src/main/assets/it2/manifest.json \
        --merge
"""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

REQUIRED = (
    "encoder_model.onnx",
    "encoder_model.onnx.data",
    "decoder_model.onnx",
    "decoder_with_past_model.onnx",
    "decoder_shared.onnx.data",
)


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def build_direction(bundle: Path, base_url: str) -> dict:
    missing = [name for name in REQUIRED if not (bundle / name).is_file()]
    if missing:
        raise SystemExit(f"{bundle} is missing: {', '.join(missing)}")
    files = []
    for name in REQUIRED:
        path = bundle / name
        files.append(
            {
                "path": name,
                "size": path.stat().st_size,
                "sha256": sha256(path),
            }
        )
    return {"baseUrl": base_url if base_url.endswith("/") else base_url + "/", "files": files}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--direction", required=True, choices=["indic-en", "en-indic"])
    parser.add_argument("--bundle", required=True, type=Path)
    parser.add_argument("--base-url", required=True)
    parser.add_argument("--version", required=True)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--merge", action="store_true", help="Merge into an existing manifest")
    parser.add_argument(
        "--attribution",
        default="AI4Bharat IndicTrans2 (MIT). ONNX export/quantisation by the Dsyphr export pipeline.",
    )
    args = parser.parse_args()

    manifest: dict = {
        "version": args.version,
        "license": "MIT",
        "attribution": args.attribution,
        "directions": {},
    }
    if args.merge and args.out.is_file():
        manifest = json.loads(args.out.read_text(encoding="utf-8"))
        manifest.setdefault("directions", {})

    manifest["version"] = args.version
    manifest["directions"][args.direction] = build_direction(args.bundle, args.base_url)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"wrote {args.out} ({args.direction})")


if __name__ == "__main__":
    main()
