#!/usr/bin/env python3
"""Apply the hosted Supabase Auth rate limits used by Dsyphr.

The values are deliberately conservative enough to protect Resend, Auth email
delivery and the database during a launch, while still allowing normal use.
They do not touch SMTP credentials, so the Resend key stays in the dashboard.

Usage:
    SUPABASE_ACCESS_TOKEN=... python3 tools/apply_supabase_rate_limits.py
    DRY_RUN=1 SUPABASE_ACCESS_TOKEN=... python3 tools/apply_supabase_rate_limits.py

The Management API token only needs auth:read/auth:write (or the fine-grained
auth_config_read/auth_config_write permissions).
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

# Supabase's field names are historical. In the CLI mapping:
#   rate_limit_otp        -> sign-in / sign-up requests per 5 min per IP
#   rate_limit_verify     -> token/OTP verifications per 5 min per IP
#   rate_limit_email_sent -> project-wide auth emails per hour
DESIRED = {
    "rate_limit_email_sent": 300,
    "rate_limit_sms_sent": 10,
    "rate_limit_verify": 100,
    "rate_limit_token_refresh": 600,
    "rate_limit_otp": 100,
    "rate_limit_anonymous_users": 10,
    "rate_limit_web3": 10,
    "smtp_max_frequency": 60,
}

# Never print these, even if the API returns them.
SECRET_KEYS = {
    "smtp_pass",
    "security_captcha_secret",
    "external_google_secret",
    "external_github_secret",
    "external_gitlab_secret",
    "external_azure_secret",
}


def request(method: str, body: dict | None = None) -> dict:
    if not TOKEN:
        raise SystemExit("SUPABASE_ACCESS_TOKEN is not set")
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(
        API,
        data=data,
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
        raise SystemExit(f"Supabase Management API {method} failed: {error.code} {raw}") from error


def summary(config: dict) -> dict:
    keys = sorted(k for k in config if k.startswith("rate_limit_") or k == "smtp_max_frequency")
    result = {k: config.get(k) for k in keys}
    result["mailer_autoconfirm"] = config.get("mailer_autoconfirm")
    result["external_email_enabled"] = config.get("external_email_enabled")
    result["disable_signup"] = config.get("disable_signup")
    result["smtp_host"] = config.get("smtp_host")
    result["smtp_sender_name"] = config.get("smtp_sender_name")
    result["smtp_configured"] = bool(config.get("smtp_host") and config.get("smtp_pass"))
    return result


def main() -> int:
    before = request("GET")
    print("Auth config before:")
    print(json.dumps(summary(before), indent=2, sort_keys=True))

    smtp_ready = bool(before.get("smtp_host") and before.get("smtp_pass"))
    desired = dict(DESIRED)
    if not smtp_ready:
        # Supabase rejects these fields until SMTP_HOST/PORT/USER/PASS and
        # SMTP_ADMIN_EMAIL exist. Apply the rest now; rerun after adding Resend.
        for key in ("rate_limit_email_sent", "smtp_max_frequency"):
            desired.pop(key, None)
        print(
            "WARNING: custom SMTP is not configured; skipping email limits "
            "until SMTP_HOST/SMTP_PASS are set.",
            file=sys.stderr,
        )

    if DRY_RUN:
        print("DRY_RUN=1; would apply:")
        print(json.dumps(desired, indent=2, sort_keys=True))
        return 0

    request("PATCH", desired)
    after = request("GET")
    print("Auth config after:")
    print(json.dumps(summary(after), indent=2, sort_keys=True))

    warnings: list[str] = []
    if not after.get("smtp_host"):
        warnings.append("SMTP host is empty; confirmation emails will use the built-in sender.")
    elif "resend.com" not in str(after.get("smtp_host", "")).lower():
        warnings.append(f"SMTP host is {after.get('smtp_host')!r}, not smtp.resend.com.")
    if after.get("mailer_autoconfirm") is True:
        warnings.append("mailer_autoconfirm is still true; turn it off after testing Resend.")
    if after.get("external_email_enabled") is False:
        warnings.append("Email auth is disabled.")
    if after.get("disable_signup") is True:
        warnings.append("Signups are disabled.")

    for warning in warnings:
        print(f"WARNING: {warning}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
