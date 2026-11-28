#!/usr/bin/env python3
"""Apply Supabase SQL migrations through the Management API.

Used by `.github/workflows/supabase-migrate.yml`.  Requires only a Supabase
personal access token (Account -> Access Tokens) with database write access:

    SUPABASE_ACCESS_TOKEN=sbp_... python3 tools/apply_supabase_migrations.py

The token is read from the environment and never printed.
"""

from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request
from pathlib import Path

PROJECT_REF = "svqrtnsbkmhynbnohzya"
API = f"https://api.supabase.com/v1/projects/{PROJECT_REF}/database/query"
MIGRATIONS = Path("supabase/migrations")


def main() -> int:
    token = os.environ.get("SUPABASE_ACCESS_TOKEN", "").strip()
    if not token:
        print("SUPABASE_ACCESS_TOKEN is not set", file=sys.stderr)
        return 2

    files = sorted(MIGRATIONS.glob("*.sql"))
    if not files:
        print(f"No migrations found in {MIGRATIONS}", file=sys.stderr)
        return 2

    for path in files:
        sql = path.read_text(encoding="utf-8")
        request = urllib.request.Request(
            API,
            data=json.dumps({"query": sql}).encode("utf-8"),
            headers={
                "Authorization": f"Bearer {token}",
                "Content-Type": "application/json",
            },
            method="POST",
        )
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                body = response.read().decode("utf-8", errors="replace")
                print(f"{path.name}: HTTP {response.status} {body[:500]}")
        except urllib.error.HTTPError as exc:
            body = exc.read().decode("utf-8", errors="replace")
            print(f"{path.name}: HTTP {exc.code} {body[:2000]}", file=sys.stderr)
            return 1
        except Exception as exc:  # network/timeouts
            print(f"{path.name}: {exc}", file=sys.stderr)
            return 1

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
