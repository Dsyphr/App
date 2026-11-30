# Rate limits and launch capacity

Dsyphr 1.0 signs in with Google OAuth only. Google verifies the email address,
so there is no SMTP provider, sending domain, confirmation email or Resend quota
to manage.

The remaining launch-day surfaces are Supabase Auth (Google token exchange),
Postgres/Realtime traffic, Edge Function fan-out and FCM. The goal is **degrade
safely**: a burst should return a clear 429/retry error, not take down chat for
everyone.

## Applied by Dsyphr

| Surface | Limit | Applied by |
|---|---|---|
| Sign-in requests | 100 per 5 minutes per IP | `supabase-rate-limits.yml` |
| Token refreshes | 600 per 5 minutes per IP | `supabase-rate-limits.yml` |
| Token / OAuth verifications | 100 per 5 minutes per IP | `supabase-rate-limits.yml` |
| Anonymous sign-ins | 10 per hour per IP (feature off) | `supabase-rate-limits.yml` |
| SMS | 10 per hour (feature off) | `supabase-rate-limits.yml` |
| Web3 sign-ins | 10 per 5 minutes (feature off) | `supabase-rate-limits.yml` |
| Messages | 60 per rolling minute per sender, server-stamped | `20261129200000_chat_and_message_integrity.sql` |
| Session tokens | AES-GCM encrypted SharedPreferences; no backup/transfer | `SupabaseProvider` / manifest |
| Blocks | One-way block hides the pair and rejects messages both ways | `20261129210000_blocks_and_reports.sql` |
| Reports | 10 per reporter per rolling hour, server-stamped | `20261129230000_report_rate_limit.sql` |
| Lock screen | Data-only FCM with a generic public notification | `send-push` / `DsyphrMessagingService` |
| Device tokens | 10 newest per user; older rows pruned | `20261129180000_traffic_guards.sql` |
| FCM fan-out | 10 tokens per message, 5 concurrent, 10s timeout | `supabase/functions/send-push` |
| FCM token registration | At most once per 24h unless the token rotates | `PushRepository` |

Email auth is disabled. `rate_limit_email_sent` and `smtp_max_frequency` are not
used by 1.0 and the limits workflow skips them.

Apply the Auth limits with the **Apply Supabase auth limits** workflow from
`main`, or manually:

```bash
SUPABASE_ACCESS_TOKEN=... python3 tools/apply_supabase_rate_limits.py
DRY_RUN=1 SUPABASE_ACCESS_TOKEN=... python3 tools/apply_supabase_rate_limits.py
```

Supabase's API field names are historical: `rate_limit_otp` is used for
sign-in per IP, and `rate_limit_verify` for token verifications.

## Provider quotas

### Supabase

| Resource | Free | Pro |
|---|---|---|
| Database | 500 MB, read-only near the cap | 8 GB disk |
| Realtime connections | 200 concurrent | 500 included |
| Realtime messages | 2M/month | 5M/month |
| Edge Function invocations | 500k/month | 2M/month |
| Inactivity | Project pauses after ~7 days | Never pauses |
| Backups | None | 7 days |

The closed beta runs on **Free**. Watch database size and Realtime connections;
Free projects pause after about a week of inactivity and have no automatic
backups. Move to Pro before opening signup beyond the invited test-user list.

### Google OAuth

- The OAuth consent screen stays in **Testing** for the closed beta. Only the
  listed test users can sign in; that is the access gate.
- Basic `email` and `profile` scopes do not require Google verification, but the
  consent screen must still be configured with the Dsyphr name, logo, support
  email and privacy policy URL.
- Authorised redirect URI:
  `https://svqrtnsbkmhynbnohzya.supabase.co/auth/v1/callback`
- App redirect: `io.github.dsyphr://login-callback`

There is no per-user login quota to manage beyond Supabase's token buckets.

### Firebase Cloud Messaging

- Default downstream quota: **600,000 messages/minute per project**.
- Per-device Android limit: **240 messages/minute, 5,000/hour**.
- The app sends at most one notification per recipient device per message, with
  a 10-token cap and 5-way concurrency, so normal chat stays far below these
  limits.
- `send-push` keeps tokens on 429/5xx (transient) and deletes only 400/404/410
  responses (invalid/unregistered).

### Model and APK delivery

Release APKs bundle both IndicTrans2 directions and the IndicXlit model, so a
normal install does not download model files. The launch egress is the signed
APK from GitHub Releases (`releases/latest/download/Dsyphr.apk`); the slim
update APK is used only when the device already has the matching model version.

Development builds without bundled assets can still download model bundles from
the Hugging Face CDN; those downloads are resumable and SHA-256 verified. The
export pipeline may also upload bundles to Hugging Face. Monitor download
failures/429s for that development path, and if release egress becomes a
constraint, mirror the signed APK to an object store and update `latest.json`
without changing the manifest hashes.

## 429 handling

- **Supabase Auth**: show “Too many attempts. Please wait a minute and try
  again.” Do not auto-retry in a loop.
- **FCM**: `send-push` returns `throttled` and keeps the token. Do not resend
  from the webhook in a tight loop.
- **Messages**: the database rejects the insert with “Too many messages. Try
  again in a minute.” This should only affect abusive senders.
- **Realtime/DB**: upgrade the plan or reduce connection churn; the client opens
  one channel per open chat and closes it on exit.

## Before publishing the 1.0 APK

- [ ] Google OAuth remains in Testing; test-user list is current
- [ ] Google provider enabled and `io.github.dsyphr://login-callback` allowed
- [ ] Email provider disabled (`supabase-google-only.yml`)
- [ ] Supabase Free limits accepted for the closed beta
- [ ] **Apply Supabase auth limits** workflow has run from `main`
- [ ] `20261129180000_traffic_guards.sql` has been applied from `main`
- [ ] `send-push` and `delete-account` are deployed
- [ ] FCM API is enabled and the service account is valid (FCM itself has no per-message charge)
- [ ] Google sign-in → deep link → Home tested on a real device
- [ ] A 429 from sign-in shows a friendly message
