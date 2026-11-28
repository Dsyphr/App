#!/usr/bin/env python3
"""Verify the Supabase RLS/immutability guards with two real user sessions.

Usage (tokens are secrets: pass them through the environment, never commit):

    SUPABASE_TOKEN_A=sb_... \
    SUPABASE_TOKEN_B=sb_... \
    SUPABASE_CHAT_ID=<dm chat id> \
    python3 tools/verify_supabase_security.py

Optional: SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY, SUPABASE_USER_ID_B.

Tests:
  - profile email is not selectable
  - A cannot change B's profile
  - A cannot insert a message as B
  - A cannot edit B's message body
  - A cannot change chat membership
  - A can read the chat
"""

from __future__ import annotations

import base64
import json
import os
import sys
import time
import urllib.error
import urllib.request
from typing import Any

URL = os.environ.get("SUPABASE_URL", "https://svqrtnsbkmhynbnohzya.supabase.co").rstrip("/")
KEY = os.environ.get(
    "SUPABASE_PUBLISHABLE_KEY",
    "sb_publishable_c_AlnYNOfB59We0LFty7cw_DD1PUoLb",
)
TOKEN_A = os.environ.get("SUPABASE_TOKEN_A", "")
TOKEN_B = os.environ.get("SUPABASE_TOKEN_B", "")
CHAT_ID = os.environ.get("SUPABASE_CHAT_ID", "")

failures: list[str] = []


def check(name: str, ok: bool, detail: str = "") -> None:
    print(f"{'PASS' if ok else 'FAIL'}  {name}" + (f"  ({detail})" if detail else ""))
    if not ok:
        failures.append(name)


def jwt_sub(token: str) -> str:
    payload = token.split(".")[1]
    payload += "=" * (-len(payload) % 4)
    data = json.loads(base64.urlsafe_b64decode(payload))
    return data["sub"]


def api(
    method: str,
    path: str,
    token: str,
    body: Any = None,
    prefer: str | None = None,
) -> tuple[int, Any]:
    headers = {
        "apikey": KEY,
        "Authorization": f"Bearer {token}",
        "Content-Type": "application/json",
    }
    if prefer:
        headers["Prefer"] = prefer
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(
        URL + path,
        data=data,
        headers=headers,
        method=method,
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            text = response.read().decode("utf-8", errors="replace")
            try:
                return response.status, json.loads(text) if text else None
            except json.JSONDecodeError:
                return response.status, text
    except urllib.error.HTTPError as exc:
        text = exc.read().decode("utf-8", errors="replace")
        try:
            parsed = json.loads(text) if text else None
        except json.JSONDecodeError:
            parsed = text
        return exc.code, parsed


def main() -> int:
    if not TOKEN_A or not TOKEN_B:
        print("SUPABASE_TOKEN_A and SUPABASE_TOKEN_B are required", file=sys.stderr)
        return 2

    a_id = jwt_sub(TOKEN_A)
    b_id = os.environ.get("SUPABASE_USER_ID_B") or ""

    status, profiles = api("GET", "/rest/v1/profiles?select=id,username", TOKEN_A)
    check("A can list public profiles", status == 200, f"HTTP {status}")
    if b_id == "" and isinstance(profiles, list):
        b_id = next((p["id"] for p in profiles if p.get("id") != a_id), "")
    if not b_id:
        print("Could not determine B's user id; set SUPABASE_USER_ID_B", file=sys.stderr)
        return 2

    # 1. Email must not be selectable on public.profiles.
    status, body = api("GET", "/rest/v1/profiles?select=email", TOKEN_A)
    check("profile email is not exposed", status in (400, 403, 404), f"HTTP {status}")

    # 2. A cannot update B's profile.
    original_username = next(
        (p["username"] for p in profiles if p.get("id") == b_id), ""
    ) if isinstance(profiles, list) else ""
    marker = f"hacked_{int(time.time())}"
    status, _ = api(
        "PATCH",
        f"/rest/v1/profiles?id=eq.{b_id}",
        TOKEN_A,
        {"username": marker},
        "return=representation",
    )
    _, after = api("GET", f"/rest/v1/profiles?id=eq.{b_id}&select=username", TOKEN_A)
    current = after[0]["username"] if isinstance(after, list) and after else ""
    check(
        "A cannot change B's profile",
        status in (401, 403) or current == original_username,
        f"HTTP {status}",
    )
    if current and current != original_username:
        api("PATCH", f"/rest/v1/profiles?id=eq.{b_id}", TOKEN_B, {"username": original_username})

    # Resolve a DM chat for the remaining tests.
    chat_id = CHAT_ID
    if not chat_id:
        status, chats = api("GET", "/rest/v1/chats?select=id", TOKEN_A)
        if status == 200 and isinstance(chats, list) and chats:
            chat_id = chats[0]["id"]

    if not chat_id:
        print("No chat found; set SUPABASE_CHAT_ID", file=sys.stderr)
        return 2

    # 3. A cannot insert a message pretending to be B.
    probe_body = f"rls_insert_probe_{int(time.time())}"
    status, inserted = api(
        "POST",
        "/rest/v1/messages",
        TOKEN_A,
        {"chat_id": chat_id, "sender_id": b_id, "body": probe_body},
        "return=representation",
    )
    check("A cannot insert as B", status in (401, 403), f"HTTP {status}")
    if status in (200, 201) and isinstance(inserted, list) and inserted:
        api("DELETE", f"/rest/v1/messages?id=eq.{inserted[0]['id']}", TOKEN_B)

    # 4. A cannot edit B's message body.
    status, messages = api(
        "GET",
        f"/rest/v1/messages?chat_id=eq.{chat_id}&select=id,sender_id,body&order=created_at.asc",
        TOKEN_A,
    )
    probe_id = ""
    if status == 200 and isinstance(messages, list):
        probe_id = next((m["id"] for m in messages if m.get("sender_id") == b_id), "")
    if not probe_id:
        status, inserted = api(
            "POST",
            "/rest/v1/messages",
            TOKEN_B,
            {"chat_id": chat_id, "sender_id": b_id, "body": "security probe"},
            "return=representation",
        )
        if status in (200, 201) and isinstance(inserted, list) and inserted:
            probe_id = inserted[0]["id"]

    if probe_id:
        status, _ = api(
            "PATCH",
            f"/rest/v1/messages?id=eq.{probe_id}",
            TOKEN_A,
            {"body": "hacked"},
            "return=representation",
        )
        _, after = api(
            "GET",
            f"/rest/v1/messages?id=eq.{probe_id}&select=body",
            TOKEN_A,
        )
        body = after[0]["body"] if isinstance(after, list) and after else ""
        check(
            "A cannot edit B's message body",
            status in (400, 401, 403) or body != "hacked",
            f"HTTP {status}",
        )
        api("DELETE", f"/rest/v1/messages?id=eq.{probe_id}", TOKEN_B)

    # 5. A cannot change chat membership.
    status, before_chats = api(
        "GET", f"/rest/v1/chats?id=eq.{chat_id}&select=user_a,user_b", TOKEN_A
    )
    before = before_chats[0] if isinstance(before_chats, list) and before_chats else {}
    status, _ = api(
        "PATCH",
        f"/rest/v1/chats?id=eq.{chat_id}",
        TOKEN_A,
        {"user_a": a_id},
        "return=representation",
    )
    _, after_chats = api(
        "GET", f"/rest/v1/chats?id=eq.{chat_id}&select=user_a,user_b", TOKEN_A
    )
    after = after_chats[0] if isinstance(after_chats, list) and after_chats else {}
    check(
        "A cannot change chat membership",
        status in (400, 401, 403) or after == before,
        f"HTTP {status}",
    )

    # Positive check: A can read the chat.
    status, _ = api("GET", f"/rest/v1/messages?chat_id=eq.{chat_id}&limit=1", TOKEN_A)
    check("A can read the chat", status == 200, f"HTTP {status}")

    print()
    if failures:
        print(f"{len(failures)} security check(s) failed")
        return 1
    print("All security checks passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
