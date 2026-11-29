#!/usr/bin/env python3
"""Disable Supabase email auth and keep Google as the only sign-in provider.

Dsyphr 1.0 uses Google OAuth so it does not need SMTP, a sending domain or
email confirmation. Run this only after Google sign-in has been tested.

    SUPABASE_ACCESS_TOKEN=... python3 tools/set_google_only_auth.py
    DRY_RUN=1 SUPABASE_ACCESS_TOKEN=... python3 tools/set_google_only_auth.py
"""

from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request

PROJECT_REF = os.environ.get("SUPABASE_PROJECT_REF", "svqrtnsbkmhynbnohzya")
TOKEN = os.environ.get("SUPABASE_ACCESS_TOKEN", "").strip()
DRY_RUN = os.environ.get("DRY_RUN", "").lower() in {"1", "true", "yes"}
API = f"https://api.supabase.com/v1/projects/{PROJECT_REF}/config/auth"


def request(method: str, body: dict | None = None) -> dict:
    if not TOKEN:
        raise SystemExit("SUPABASE_ACCESS_TOKEN is not set")
    req = urllib.request.Request(
        API,
        data=json.dumps(body).encode() if body is not None else None,
        method=method,
        headers={
            "Authorization": f"Bearer {TOKEN}",
            "Content-Type": "application/json",
            "Accept": "application/json",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=30) as response:
            raw = response.read()
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as error:
        raw = error.read().decode(errors="replace")
        raise SystemExit(
            f"Supabase Management API {method} failed: {error.code} {raw}"
        ) from error


def summary(config: dict) -> dict:
    return {
        "external_email_enabled": config.get("external_email_enabled"),
        "external_google_enabled": config.get("external_google_enabled"),
        "external_google_client_id": config.get("external_google_client_id"),
        "mailer_autoconfirm": config.get("mailer_autoconfirm"),
        "disable_signup": config.get("disable_signup"),
        "smtp_configured": bool(config.get("smtp_host") and config.get("smtp_pass")),
    }


def main() -> int:
    before = request("GET")
    print("Auth providers before:")
    print(json.dumps(summary(before), indent=2, sort_keys=True))

    if before.get("external_google_enabled") is not True:
        print(
            "Google OAuth is not enabled. Enable it and test it before disabling email.",
            file=sys.stderr,
        )
        return 2

    if DRY_RUN:
        print("DRY_RUN=1; would disable external_email_enabled")
        return 0

    request("PATCH", {"external_email_enabled": False})
    after = request("GET")
    print("Auth providers after:")
    print(json.dumps(summary(after), indent=2, sort_keys=True))

    if after.get("external_email_enabled") is not False:
        print("Email auth is still enabled.", file=sys.stderr)
        return 1
    if after.get("external_google_enabled") is not True:
        print("Google auth is not enabled; fix this before shipping.", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
