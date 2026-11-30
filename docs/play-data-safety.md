# Google Play Data Safety mapping

> **Deferred:** Play Store submission is not part of Dsyphr 1.0. The 1.0
> distribution is a signed APK on GitHub Releases. This sheet is retained so the
> future Play submission does not have to start from scratch.

This is the working answer sheet for **Play Console → App content → Data
safety**. Update it whenever the app, SDKs or backend change.

App: `io.github.dsyphr` · Privacy policy: https://dsyphr.github.io/privacy/ ·
Deletion: https://dsyphr.github.io/delete-account/

## Summary

- No ads, no analytics, no crash-reporting SDK, no sale of data.
- Account, contacts, messages and push tokens are stored in Supabase.
- Translation runs on-device; message text is not sent to a translation API.
- Data is encrypted in transit with TLS.
- Users can delete their account and data in the app or on the web.

## Data types

| Play category | Data type | Collected | Required / optional | Purpose | Shared |
|---|---|---|---|---|---|
| Personal info | Email address | Yes | Required for an account | Account management, app functionality | No (Supabase processes it on our behalf) |
| Personal info | User IDs (username, internal user ID) | Yes | Required | Account management, app functionality | No (visible to other signed-in users as a username) |
| Messages | In-app messages (original text, English pivot, timestamps, read status) | Yes | Required for chat | App functionality | No |
| Device or other IDs | FCM registration token / installation ID | Yes | Required for push setup; notifications themselves are optional | App functionality (delivery of notifications) | No (Google FCM processes it on our behalf) |
| App info and performance | Diagnostics (provider/server logs) | No app SDK collects this | — | Security and reliability, handled by Supabase/Google | No |

### Not collected

Location, health, financial info, photos or videos, audio, files or documents,
calendar, device contacts, web browsing history, installed apps, or advertising
IDs. The app does **not** read the phone’s address book.

## Security practices

| Question | Answer |
|---|---|
| Is all data encrypted in transit? | **Yes** (TLS for Supabase, FCM and update downloads) |
| Do you provide a way for users to request that their data be deleted? | **Yes** |
| Do you have an independent security review? | **No** |
| Is data sold to third parties? | **No** |
| Is data used for advertising or marketing? | **No** |
| Is data used for personalisation? | **No** |

## Account deletion

Play requires both an in-app path and a web link when account creation is
offered.

- In app: **Settings → Delete account → type `DELETE` → Delete account**.
- Web: https://dsyphr.github.io/delete-account/
- What is deleted: auth record, profile, contacts, chat memberships, messages
  sent by the user, blocks, reports and device tokens.
- What may remain: copies already delivered to another user’s device,
  screenshots, notifications already shown, and backup copies for a limited
  rotation period.

The deletion flow is implemented by the `delete-account` Edge Function
(`supabase/functions/delete-account/index.ts`). It derives the user from the
caller’s JWT, so it can only delete the signed-in account.

## Third-party SDK notes

| SDK/service | Data safety relevance |
|---|---|
| Supabase Auth / Postgrest / Realtime | Processes account data and messages as a service provider. No analytics. |
| Firebase Cloud Messaging | Processes the FCM token and notification content (sender username + message text) to deliver push. Declare device IDs. |
| ONNX Runtime / IndicTrans2 / IndicXlit | Runs locally. No network calls during translation. |
| Model assets | Both IndicTrans2 INT8 directions and the IndicXlit bundle ship inside the signed APK. No runtime model download and no message content sent for translation. |
| GitHub update manifest/APK | Serves update metadata and signed APKs; receives IP/user-agent. No message content. |
| Settings → Diagnostics (beta) | Local-only latency, log-probability, margin and heap values. Not transmitted and not part of Data safety collection. |

Review Google’s current Data Safety guidance for Firebase Messaging before
submitting, because the SDK’s diagnostics behaviour can change between
versions. The app does not include Firebase Analytics or Crashlytics.

## Screens to capture for the listing

1. Settings showing **Privacy & safety**, **Privacy policy**, **Terms of
   service**, **Support**, **Licences** and **Delete account**.
2. Delete confirmation dialog with the `DELETE` field.
3. Home, native-script chat and a romanized chat with the accuracy caveat (for
   the store listing, not Data safety).
