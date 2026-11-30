#!/usr/bin/env python3
"""Catch migrations that would fail on a fresh replay.

Postgres cannot change a function's OUT/return row type with
`create or replace`. A migration that replaces a `returns table` function must
drop it first, otherwise Supabase Preview (which replays migrations on a fresh
branch) fails with SQLSTATE 42P13.

Run:
    python3 tools/check_migrations.py
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

MIGRATIONS = Path("supabase/migrations")
CREATE = re.compile(
    r"create\s+(or\s+replace\s+)?function\s+public\.(\w+)\s*\([^)]*\)\s*"
    r"returns\s+table\s*\((.*?)\)",
    re.IGNORECASE | re.DOTALL,
)
DROP = re.compile(r"drop\s+function\s+if\s+exists\s+public\.(\w+)", re.IGNORECASE)


def signature(columns: str) -> str:
    return re.sub(r"\s+", " ", columns.strip().lower())


def main() -> int:
    defined: dict[str, str] = {}
    errors: list[str] = []
    for path in sorted(MIGRATIONS.glob("*.sql")):
        text = path.read_text(encoding="utf-8")
        dropped = {name.lower() for name in DROP.findall(text)}
        for match in CREATE.finditer(text):
            replace, name, columns = match.groups()
            name = name.lower()
            current = signature(columns)
            previous = defined.get(name)
            # A preview branch can start from an older schema than the latest
            # migration, so `create or replace` is unsafe for any function that
            # already exists in the history. Require an explicit drop.
            if previous is not None and name not in dropped:
                errors.append(
                    f"{path.name}: public.{name}() is redefined without "
                    f"`drop function if exists public.{name};`"
                )
            defined[name] = current
    if errors:
        print("Migration replay check failed:", file=sys.stderr)
        for error in errors:
            print(f"  - {error}", file=sys.stderr)
        return 1
    print(f"Migration replay check passed ({len(defined)} functions tracked).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
