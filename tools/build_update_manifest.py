#!/usr/bin/env python3
"""Generate latest.json for the in-app updater."""

from __future__ import annotations

import argparse
import hashlib
import json
import re
from datetime import datetime, timezone
from pathlib import Path


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def artifact(path: Path, url: str) -> dict:
    return {
        "url": url,
        "size": path.stat().st_size,
        "sha256": sha256(path),
    }


def clean_inline(text: str) -> str:
    text = re.sub(r"`([^`]*)`", r"\1", text)
    text = text.replace("**", "")
    return text


def release_notes(changelog: Path, version: str) -> str:
    lines = changelog.read_text().splitlines()
    start = None
    for index, line in enumerate(lines):
        if line.startswith(f"## [{version}]"):
            start = index + 1
            break
    if start is None:
        return "Bug fixes and improvements."
    section: list[str] = []
    for line in lines[start:]:
        if line.startswith("## ["):
            break
        stripped = line.strip()
        if not stripped:
            section.append("")
        elif stripped.startswith("### "):
            section.append(stripped[4:])
        elif stripped.startswith("- "):
            section.append("• " + clean_inline(stripped[2:]))
        else:
            section.append(clean_inline(stripped))
    notes = "\n".join(section).strip()
    return notes or "Bug fixes and improvements."


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--version", required=True)
    parser.add_argument("--code", required=True, type=int)
    parser.add_argument("--full", required=True, type=Path)
    parser.add_argument("--update", type=Path)
    parser.add_argument("--changelog", required=True, type=Path)
    parser.add_argument("--model-manifest", required=True, type=Path)
    parser.add_argument("--base-url", required=True, help="Release asset base URL, no trailing slash")
    parser.add_argument("--min-supported", type=int, default=10000)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()

    model_version = json.loads(args.model_manifest.read_text()).get("version", "")
    payload = {
        "versionCode": args.code,
        "versionName": args.version,
        "minSupportedVersionCode": args.min_supported,
        "modelVersion": model_version,
        "publishedAt": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "releaseUrl": f"https://github.com/Dsyphr/App/releases/tag/v{args.version}",
        "notes": release_notes(args.changelog, args.version),
        "full": artifact(args.full, f"{args.base_url}/Dsyphr.apk"),
    }
    if args.update and args.update.is_file():
        payload["update"] = artifact(args.update, f"{args.base_url}/Dsyphr-update.apk")

    args.output.write_text(json.dumps(payload, indent=2) + "\n")
    print(f"Wrote {args.output}")
    print(json.dumps(payload, indent=2))


if __name__ == "__main__":
    main()
