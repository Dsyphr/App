#!/usr/bin/env python3
"""Verify downloaded INT8 bundles against the packaged manifest."""

from __future__ import annotations

import hashlib
import json
import sys
from pathlib import Path


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> int:
    if len(sys.argv) != 3:
        print(f"usage: {sys.argv[0]} MANIFEST MODEL_DIR", file=sys.stderr)
        return 2

    manifest_path, model_dir = Path(sys.argv[1]), Path(sys.argv[2])
    manifest = json.loads(manifest_path.read_text())
    failed = 0

    for direction, node in manifest["directions"].items():
        for spec in node["files"]:
            path = model_dir / direction / spec["path"]
            if not path.is_file():
                print(f"MISSING {direction}/{spec['path']}")
                failed += 1
                continue
            size = path.stat().st_size
            if size != spec["size"]:
                print(f"SIZE    {direction}/{spec['path']} {size} != {spec['size']}")
                failed += 1
                continue
            actual = sha256(path)
            if actual.lower() != spec["sha256"].lower():
                print(f"SHA256  {direction}/{spec['path']} {actual} != {spec['sha256']}")
                failed += 1
                continue
            print(f"OK      {direction}/{spec['path']}")

    if failed:
        print(f"{failed} model file(s) failed verification", file=sys.stderr)
        return 1
    print("All bundled model files match the manifest.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
