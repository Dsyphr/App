# End-to-end encryption plan

Status: design, not shipped. Target: `1.0.99` beta, `1.1.0` launch.

## Decisions

- Protocol: Signal Protocol via `libsignal` (AGPL-3.0).
- App licence: move to AGPL-3.0 with contributor consent before shipping.
- One device per account. No multi-device sessions, key recovery or phone-to-phone
  transfer in the first release.
- Existing plaintext message history will be wiped during the migration.
- Metadata remains normal: who talks to whom, timestamps, device tokens and
  delivery information stay visible to Supabase/FCM.
- Text messages only. Attachments wait until after open beta.
- Reports are the explicit exception: the reporter selects recent messages
  (default last 5) and shares those excerpts with moderators.

## Why libsignal

`libsignal` is the reference Signal Protocol implementation: X3DH, Double
Ratchet, prekeys and safety-number fingerprints. Do not implement the protocol
by hand. The app will use a `:crypto` wrapper so the rest of the app never
touches raw keys or ratchet state.

If AGPL is rejected later, stop and switch to Matrix Olm/vodozemac rather than
writing a custom protocol.

## Threat model

Protected:

- message content and the English translation pivot
- attachments when they arrive
- content from Supabase operators, database leaks and FCM

Not protected:

- participant identities, chat graph, timestamps, message sizes
- IP addresses, device tokens, read/unread metadata
- a compromised phone, unlocked screen, screenshots or key theft
- content a user deliberately includes in a report

## Key lifecycle

- Generate an identity key pair on first E2EE launch.
- Generate a signed prekey and a pool of one-time prekeys.
- Publish public bundles to Supabase. Private keys never leave the phone.
- Encrypt private key material with an AES key held in Android Keystore.
- Claim one-time prekeys atomically through a security-definer RPC.
- Replenish prekeys when the pool is low.
- Rotate signed prekeys on a schedule.
- On reinstall or clear-data, create a new identity. Old messages stay
  undecryptable and the UI must say so.

## Message envelope

A message row contains:

- `chat_id`, `sender_id`, `created_at`, `read_at` (metadata)
- `ciphertext`, `message_type`, `sender_device_id`, `recipient_device_id`
- `encryption_version`

The plaintext payload contains:

- original body
- English pivot (`eng_body`)
- optional future attachment references

The server cannot decrypt any of it.

## Translation

Keep the current model: sender translates to English before encryption; the
encrypted payload carries both the original and pivot. The receiver decrypts and
uses the pivot or translates locally. No server-side translation.

## Push

`send-push` must stop sending `body`/`title` text. Push carries only metadata
such as `chat_id` and `message_id`; the app shows “New message” or performs a
background decrypt if the key material is available. Lock-screen privacy stays
in force.

## Home previews and search

- `get_contacts()` returns the encrypted last envelope, not plaintext
  `last_body`/`last_eng_body`.
- The client decrypts the latest envelope for Home.
- Search is local over decrypted loaded messages. No server full-text search.
- Pagination remains server-driven by `created_at`.

## Reports and moderation

- Report dialog preselects the last 5 messages.
- Reporter sees and can uncheck exactly what will be shared.
- Evidence is sent as plaintext with sender/timestamp context to a restricted
  report record readable only by the service role.
- Normal messages remain encrypted; the report is the deliberate exception.
- Privacy policy and terms explain that moderation is report-driven and cannot
  scan encrypted chats.

## Migration

1. Publish a mandatory E2EE build (`1.0.99`).
2. Force older clients below the E2EE version to update.
3. Wipe all pre-E2EE `messages` and `chats`; keep profiles, contacts and blocks.
4. Remove/stop using `body` and `eng_body`.
5. Add device/prekey tables and encrypted message columns.
6. Reject plaintext message inserts once the new version is active.
7. Announce the beta reset and the loss of old history.

## Safety numbers

- Show a per-contact safety number/fingerprint.
- Allow compare/scan.
- Warn on any identity-key change.
- Do not silently trust a replacement key.
- Automatic key transparency is later work.

## Testing

- protocol known-answer tests from libsignal
- prekey exhaustion and atomic claim
- out-of-order, replayed and delayed messages
- reinstall/key-change warning
- blocked pair
- translation payload round-trip
- push metadata only
- report evidence selection
- migration/wipe and forced update
- two physical devices and one killed process

## Release sequence

- `1.0.99` — E2EE beta; wipe; one device; text only.
- `1.1.0` — public/open launch candidate after audit, recovery decision and
  attachment plan if needed.

Do not claim E2EE in the app, README, website or legal pages until every path
above is implemented and tested.
