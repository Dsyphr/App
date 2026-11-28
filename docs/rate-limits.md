# Rate limits and launch capacity

Dsyphr has a small number of moving parts that can be abused or exhausted on a
launch day: Supabase Auth email delivery, Postgres/Realtime traffic, Edge
Function fan-out, FCM, and Resend. This document is the source of truth for the
limits we apply and the ones we rely on providers to enforce.

The goal is **degrade safely, not fail open**: a burst of signups or messages
should return a clear 429/retry error, not take down chat for everyone.

## Applied by Dsyphr

| Surface | Limit | Applied by |
|---|---|---|
| Auth emails (confirmation, recovery) | 300 per hour, project-wide | `supabase-rate-limits.yml` |
| Sign-up / sign-in requests | 100 per 5 minutes per IP | `supabase-rate-limits.yml` |
| Token / OTP verifications | 100 per 5 minutes per IP | `supabase-rate-limits.yml` |
| Token refreshes | 600 per 5 minutes per IP | `supabase-rate-limits.yml` |
| Email to the same address | 1 per 60 seconds | `smtp_max_frequency` |
| Anonymous sign-ins | 10 per hour per IP (feature off) | `supabase-rate-limits.yml` |
| SMS | 10 per hour (feature off) | `supabase-rate-limits.yml` |
| Web3 sign-ins | 10 per 5 minutes (feature off) | `supabase-rate-limits.yml` |
| Messages | 60 per rolling minute per sender | `20261129180000_traffic_guards.sql` |
| Device tokens | 10 newest per user; older rows pruned | `20261129180000_traffic_guards.sql` |
| FCM fan-out | 10 tokens per message, 5 concurrent, 10s timeout | `supabase/functions/send-push` |
| FCM token registration | At most once per 24h unless the token rotates | `PushRepository` |
| Confirmation resend | 60-second client cooldown + Supabase per-user window | `LoginViewModel` |

The Auth values can be applied with the **Apply Supabase auth limits** workflow
from `main`, or manually. Supabase rejects `rate_limit_email_sent` and
`smtp_max_frequency` until custom SMTP exists, so the script applies the other
limits now and prints a warning; rerun it after adding Resend SMTP to apply the
email limits.

```bash
SUPABASE_ACCESS_TOKEN=... python3 tools/apply_supabase_rate_limits.py
DRY_RUN=1 SUPABASE_ACCESS_TOKEN=... python3 tools/apply_supabase_rate_limits.py
```

The script only changes rate limits and `smtp_max_frequency`; it never reads or
writes the SMTP password. It prints whether SMTP is configured and warns if
`mailer_autoconfirm` is still on.

Supabase's API field names are historical: `rate_limit_otp` is used for
sign-up/sign-in per IP, and `rate_limit_verify` for token verifications.

## Provider quotas

### Resend

Resend is the SMTP provider behind Supabase Auth.

| Plan | Transactional quota | Rate limit |
|---|---|---|
| Free | 100/day, 3,000/month | 10 requests/second per team |
| Pro | 50,000/month | 10 requests/second per team |
| Scale+ | 100,000+/month | 10 requests/second per team |

The 10 req/s limit is shared by the whole Resend team, not per API key. Auth
emails are low volume, so this is only a concern if other products use the same
team.

**Launch requirement:** the free plan's 100/day cap is not enough for a public
launch. Upgrade to Pro (or higher) before announcing the APK. Keep the Supabase
email limit (300/hour) below what the Resend plan can absorb.

### Supabase

| Resource | Free | Pro |
|---|---|---|
| Database | 500 MB, read-only near the cap | 8 GB disk |
| Realtime connections | 200 concurrent | 500 included |
| Realtime messages | 2M/month | 5M/month |
| Edge Function invocations | 500k/month | 2M/month |
| Inactivity | Project pauses after ~7 days | Never pauses |
| Backups | None | 7 days |

A public launch should run on **Pro** so the project does not pause and has
backups. If staying on Free, watch database size and Realtime connections, and
expect restrictions rather than overage billing.

### Firebase Cloud Messaging

- Default downstream quota: **600,000 messages/minute per project**.
- Per-device Android limit: **240 messages/minute, 5,000/hour**.
- The app sends at most one notification per recipient device per message, with
  a 10-token cap and 5-way concurrency, so normal chat is orders of magnitude
  below these limits.
- `send-push` keeps tokens on 429/5xx (transient) and deletes only 400/404/410
  responses (invalid/unregistered).

### Hugging Face

Model bundles are downloaded from the Hugging Face CDN and are resumable and
SHA-256 verified. A launch spike can produce a lot of egress. Monitor download
failures/429s; if they appear, mirror the bundles to a CDN or object store and
update the manifest.

## 429 handling

- **Supabase Auth**: show “Too many attempts. Please wait a minute and try
  again.” Do not auto-retry in a loop. Check Auth logs and Resend logs.
- **Resend**: a 429 means the team rate or plan quota is exhausted. Do not retry
  immediately; upgrade the plan or wait for the quota reset.
- **FCM**: `send-push` returns `throttled` and keeps the token. Do not resend
  from the webhook in a tight loop.
- **Messages**: the database rejects the insert with “Too many messages. Try
  again in a minute.” This should only affect abusive senders.
- **Realtime/DB**: upgrade the plan or reduce connection churn; the client opens
  one channel per open chat and closes it on exit.

## Before publishing the 1.0 APK

- [ ] Resend domain verified with SPF, DKIM and DMARC
- [ ] Resend plan is Pro or higher (free is 100/day)
- [ ] Supabase project is on Pro (or the free limits are accepted)
- [ ] `mailer_autoconfirm` is off; confirmation emails arrive through Resend
- [ ] `io.github.dsyphr://login-callback` is in the redirect allow list
- [ ] **Apply Supabase auth limits** workflow has run from `main`
- [ ] `20261129180000_traffic_guards.sql` has been applied from `main`
- [ ] `send-push` and `delete-account` are deployed
- [ ] FCM API is enabled and the service account is valid (FCM itself has no per-message charge)
- [ ] Signup → email → deep link → sign-in tested on a real device
- [ ] A 429 from signup/resend shows a friendly message
