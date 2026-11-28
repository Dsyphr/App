#!/usr/bin/env python3
"""Apply only the Supabase SQL migrations that have not run yet.

Used by `.github/workflows/supabase-migrate.yml`. Requires a Supabase personal
access token (Account -> Access Tokens) with database write access:

    SUPABASE_ACCESS_TOKEN=sbp_... python3 tools/apply_supabase_migrations.py

Applied versions are recorded in
`supabase_migrations.dsyphr_schema_migrations`, so re-running the workflow does
not replay old migrations. The three migrations that predate this tracker are
bootstrapped automatically when the core schema already exists.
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

TRACKING_SCHEMA = "supabase_migrations"
TRACKING_TABLE = "dsyphr_schema_migrations"
TRACKING = f"{TRACKING_SCHEMA}.{TRACKING_TABLE}"

# These ran before the tracker existed. They are only marked as applied when
# the core tables are already present, so a brand-new project still gets them.
BOOTSTRAP = (
    "20261128120000_dsyphr_init.sql",
    "20261128140000_security_hardening.sql",
    "20261128150000_profile_language_and_read_receipts.sql",
)


def query(sql: str) -> list[dict]:
    token = os.environ.get("SUPABASE_ACCESS_TOKEN", "").strip()
    if not token:
        raise SystemExit("SUPABASE_ACCESS_TOKEN is not set")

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
            raw = response.read().decode("utf-8", errors="replace")
            return json.loads(raw) if raw.strip() else []
    except urllib.error.HTTPError as exc:
        body = exc.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"HTTP {exc.code}: {body[:2000]}") from exc
    except Exception as exc:  # network/timeouts
        raise RuntimeError(str(exc)) from exc


def ensure_tracking() -> None:
    query(
        f"""
        create schema if not exists {TRACKING_SCHEMA};
        create table if not exists {TRACKING} (
            version    text primary key,
            applied_at timestamptz not null default now()
        );
        """
    )


def applied_versions() -> set[str]:
    rows = query(f"select version from {TRACKING};")
    return {row["version"] for row in rows}


def bootstrap_if_needed(files: list[Path]) -> None:
    if applied_versions():
        return

    rows = query("select to_regclass('public.messages') as messages;")
    core_exists = bool(rows and rows[0].get("messages"))
    if not core_exists:
        return

    known = [path.name for path in files if path.name in BOOTSTRAP]
    for version in known:
        query(
            f"insert into {TRACKING} (version) values ('{version}') "
            "on conflict (version) do nothing;"
        )
    print(f"bootstrapped {len(known)} pre-tracker migrations")


def main() -> int:
    files = sorted(MIGRATIONS.glob("*.sql"))
    if not files:
        print(f"No migrations found in {MIGRATIONS}", file=sys.stderr)
        return 2

    try:
        ensure_tracking()
        bootstrap_if_needed(files)
        applied = applied_versions()

        for path in files:
            if path.name in applied:
                print(f"{path.name}: already applied")
                continue

            sql = path.read_text(encoding="utf-8")
            query(sql)
            query(
                f"insert into {TRACKING} (version) values ('{path.name}') "
                "on conflict (version) do nothing;"
            )
            print(f"{path.name}: applied")
    except RuntimeError as exc:
        print(f"migration failed: {exc}", file=sys.stderr)
        return 1

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
