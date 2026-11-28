# Supabase + FCM setup

Project URL: `https://svqrtnsbkmhynbnohzya.supabase.co`

## 1. Database

Apply the files in `supabase/migrations/` with the Supabase SQL editor, the CI
workflow below, or the CLI:

**Option A — SQL editor:** open
`https://supabase.com/dashboard/project/svqrtnsbkmhynbnohzya/sql/new`, paste the
migration files in order, and Run.

**Option B — GitHub Actions (no secret shared with anyone):**
1. Create a Supabase personal access token at Account → Access Tokens.
2. Add it to the repository secret `SUPABASE_ACCESS_TOKEN`.
3. Run the **Apply Supabase migrations** workflow **from `main`**.

The workflow refuses to run from other branches. Re-running an old branch can
reapply stale SQL (this previously restored a signup trigger that referenced the
removed `profiles.email` column and broke new signups). Treat applied migrations
as immutable: add a new file instead of editing one that has run.

The token needs database write access; revoke it after the migration. The
workflow calls the Management API and does not need the database password.

**Option C — CLI:**

```bash
supabase link --project-ref svqrtnsbkmhynbnohzya
supabase db push
```

Migrations run in filename order. `20261128120000_dsyphr_init.sql` creates the
tables/RPCs/RLS/Realtime setup; `20261128140000_security_hardening.sql` removes
`profiles.email` (emails are only available to the owner via Auth) and adds
immutability guards; `20261128150000_profile_language_and_read_receipts.sql`
adds the profile language and read timestamps on contact summaries.

The files are written to be idempotent, but do not edit a migration that has
already run; add a new file instead.

## 2. Auth

Enable **Email** and **Google** providers in Authentication → Providers.

For Google, Google Cloud needs an OAuth web client whose authorized redirect URI
is:

```
https://svqrtnsbkmhynbnohzya.supabase.co/auth/v1/callback
```

In Supabase Authentication → URL Configuration:

- **Site URL:** `https://dsyphr.github.io`
- **Redirect URLs:** `https://dsyphr.github.io/**` and
  `io.github.dsyphr://login-callback`

The Android client sets the same scheme/host and uses PKCE. If the app scheme is
missing from the allow list, Supabase falls back to the Site URL and the OAuth
code is lost (for example, a redirect to `localhost:3000`).

**Email confirmation:** for the current beta, the project has
`mailer_autoconfirm: true`, so signup returns a session immediately and no auth
email is sent. This avoids the default mailer's bounce and rate limits. Before
public launch, configure custom SMTP and turn confirmation back on; the app
handles the unconfirmed state and exposes a 60-second resend action. The signup
and resend calls pass `io.github.dsyphr://login-callback` as the redirect.

### Resend SMTP

Resend is the intended production sender:

| Field | Value |
|---|---|
| Host | `smtp.resend.com` |
| Port | `465` (SSL) or `587` (STARTTLS) |
| Username | `resend` |
| Password | Resend API key |
| Sender | An address on a domain verified in Resend |
| Frequency | 60 seconds per address (`smtp_max_frequency`) |

Verify the domain in Resend and publish its SPF/DKIM records, plus a DMARC
policy. The free plan is 100 emails/day and 3,000/month; upgrade before opening
signup publicly. After changing SMTP, send a real confirmation email and check
Resend → Emails and Supabase Auth logs before turning `mailer_autoconfirm` off.

Rate limits and the launch capacity checklist are in
[docs/rate-limits.md](../docs/rate-limits.md). The **Apply Supabase auth limits**
workflow (`supabase-rate-limits.yml`) applies the hosted Auth limits from
`main`. Until the dashboard has SMTP_HOST/SMTP_PASS, the workflow skips the
email-related fields and applies the rest; rerun it after adding Resend.

### Email deliverability

Supabase's built-in SMTP service is for testing only: it has a very low rate
limit and can restrict delivery to organization members. Before opening email
signup to the public:

1. Configure a custom SMTP provider (Brevo, Resend, Postmark, SES, SendGrid or
   similar) under Authentication → Emails → SMTP Settings.
2. Verify the sender domain and set SPF, DKIM and DMARC.
3. Keep email confirmation enabled.
4. Add CAPTCHA (hCaptcha or Cloudflare Turnstile) to signup.
5. Never test with made-up addresses at `gmail.com` or other real domains; use
   addresses you control or an email sandbox such as Mailtrap.

While using the default mailer, only test with addresses that belong to the
Supabase organization. Bounce-backs can get the project's email sending
restricted.

## 3. Edge Functions

Full FCM walkthrough: [docs/fcm-setup.md](../docs/fcm-setup.md).

Deploy both functions (or use the **Deploy Supabase functions** workflow):

```bash
supabase functions deploy delete-account
supabase functions deploy send-push --no-verify-jwt
supabase secrets set \
  FCM_SERVICE_ACCOUNT="$(cat /path/to/firebase-service-account.json)" \
  WEBHOOK_SECRET="$(openssl rand -hex 24)"
```

The function reads `SUPABASE_SECRET_KEY` and falls back to the legacy
`SUPABASE_SERVICE_ROLE_KEY` if the runtime injects it. If your project does not
inject either, set `SUPABASE_SECRET_KEY` explicitly with `supabase secrets set`
(never commit it). `FCM_SERVICE_ACCOUNT` is the Firebase service-account JSON
with the Firebase Cloud Messaging API enabled.

`--no-verify-jwt` is used for `send-push` because the new secret key is not
necessarily a JWT; the function is protected by `WEBHOOK_SECRET` instead.

`delete-account` keeps JWT verification enabled. It reads the caller's session
token, verifies it with Supabase Auth, and deletes only that user. Foreign keys
cascade to `profiles`, `contacts`, `chats`, `messages` and `device_tokens`. It
needs no extra secrets beyond the service key that Supabase injects.

Create a Database Webhook (Database → Webhooks):

- Table: `public.messages`
- Events: `INSERT`
- Type: HTTP Request, `POST`
- URL: `https://svqrtnsbkmhynbnohzya.supabase.co/functions/v1/send-push`
- Headers:
  - `x-webhook-secret: <WEBHOOK_SECRET>`

If you prefer JWT verification on the function, use a service-role JWT instead
of the new secret key in an `Authorization: Bearer ...` header and deploy
without `--no-verify-jwt`.

## 4. API keys (publishable vs secret)

Supabase now issues **publishable** keys (`sb_publishable_...`) and **secret**
keys (`sb_secret_...`). Legacy anon/service-role JWTs are being retired.

- **Publishable key** → Android client. It is designed to be public; RLS still
  protects every row.
- **Secret key** → server-side only: Edge Function / Database Webhook. It
  bypasses RLS. Never put it in the app, `local.properties`, a commit, or chat.

Add the URL and publishable key to the git-ignored `local.properties` (or CI
secrets):

```properties
SUPABASE_URL=https://svqrtnsbkmhynbnohzya.supabase.co
SUPABASE_PUBLISHABLE_KEY=sb_publishable_...
```

The app reads them into `BuildConfig` (`SUPABASE_PUBLISHABLE_KEY`; a legacy
`SUPABASE_ANON_KEY` is accepted as a fallback). If the key is blank the app shows
a configuration screen instead of crashing.

## 5. FCM

The app still uses Firebase Cloud Messaging, so it needs a real Firebase
project with the Android app `io.github.dsyphr` and `app/google-services.json`.
The FCM service account JSON goes only into the Edge Function secret above.

## Security verification

After applying the migrations, run the RLS/immutability checks with two real
sessions (tokens come from the clients or from password sign-in; do not commit
them):

```bash
SUPABASE_TOKEN_A=... SUPABASE_TOKEN_B=... SUPABASE_CHAT_ID=... \
  python3 tools/verify_supabase_security.py
```

It verifies that profile emails are not selectable, A cannot update B's profile,
A cannot insert as B, A cannot edit B's message body, A cannot change chat
membership, and A can read the chat.

## 6. What is still manual

- Copy the project **publishable key** from Settings → API.
- Add the **secret key** only to the Edge Function secrets/webhook header; never
  into the Android app, `local.properties`, git, or chat.
- Deploy `delete-account` and `send-push`, and create the Database Webhook.
- Enable Google in Supabase Auth and add the redirect URL above.
- Configure Resend SMTP, turn off `mailer_autoconfirm`, and run the auth-limits
  workflow.
- Apply `20261129180000_traffic_guards.sql` on `main`.
- Keep the Play Data Safety answers in `docs/play-data-safety.md` in sync with
  the shipped app.
