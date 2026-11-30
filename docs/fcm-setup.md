# FCM push setup

Dsyphr keeps Firebase only for push notifications. Everything else (auth,
database, realtime) runs on Supabase.

The pieces are already in the repository:

- `DsyphrMessagingService` receives FCM messages and posts a notification.
- `PushRepository` registers the device token in `public.device_tokens`.
- `supabase/functions/send-push` sends a notification for each new
  `public.messages` row, using the recipient's registered tokens.
- `.github/workflows/supabase-functions.yml` can deploy the function.

You need a Firebase project and a few one-time settings.

## 1. Create the Firebase Android app

1. Open the [Firebase console](https://console.firebase.google.com/) and create
   a project (or use an existing one).
2. Add an **Android** app with package name:

   ```
   io.github.dsyphr
   ```

3. Optional: add the debug SHA-1 if you later use Google Sign-In through
   Firebase. FCM itself does not need it.
4. Skip the Firebase SDK setup instructions; this app only needs the
   `google-services.json` file.

## 2. Add `google-services.json`

Download the config file and place it at:

```
app/google-services.json
```

It is already ignored by `.gitignore`; never commit it.

The Gradle build applies the Google Services plugin only when this file exists,
so CI builds without Firebase still succeed (with push disabled).

## 3. Create the FCM service account

In Firebase console → **Project settings** → **Service accounts** → **Generate
new private key**. Save the JSON somewhere outside the repository, for example:

```
/tmp/dsyphr-firebase-service-account.json
```

That JSON is what the Edge Function expects in `FCM_SERVICE_ACCOUNT`. It must
not be committed, pasted into chat, or added to the Android app.

If you create the service account manually in Google Cloud instead, grant it
the **Firebase Cloud Messaging API Admin** role and make sure the Firebase
Cloud Messaging API is enabled.

## 4. Deploy `send-push` and set secrets

Use the CLI (after `supabase login` and
`supabase link --project-ref svqrtnsbkmhynbnohzya`):

```bash
supabase functions deploy send-push \
  --no-verify-jwt \
  --remote=svqrtnsbkmhynbnohzya --yes

supabase secrets set \
  FCM_SERVICE_ACCOUNT="$(cat /tmp/dsyphr-firebase-service-account.json)" \
  WEBHOOK_SECRET="$(openssl rand -hex 24)" \
  --project-ref svqrtnsbkmhynbnohzya
```

Or use the GitHub **Deploy Supabase functions** workflow and set the secrets in
the Supabase Dashboard under **Edge Functions → Secrets**.

`--no-verify-jwt` is intentional: the database webhook authenticates with
`WEBHOOK_SECRET`, not a user JWT. Keep the generated `WEBHOOK_SECRET` for the
next step.

Supabase injects `SUPABASE_URL` and the server key into Edge Functions. The
function reads `SUPABASE_SECRET_KEY` first and falls back to the legacy
`SUPABASE_SERVICE_ROLE_KEY`.

## 5. Create the database webhook

Supabase Dashboard → **Database** → **Webhooks** → **Create a new hook**:

| Field | Value |
|---|---|
| Name | `send-push-on-message` |
| Table | `public.messages` |
| Events | `INSERT` |
| Type | HTTP Request |
| Method | `POST` |
| URL | `https://svqrtnsbkmhynbnohzya.supabase.co/functions/v1/send-push` |
| Header | `x-webhook-secret: <the WEBHOOK_SECRET from step 4>` |
| Header | `Content-Type: application/json` |

The function reads the inserted `record` (chat id, sender, body), looks up the
other chat member, fetches their `device_tokens`, and sends the notification.

## 6. Build and install the app

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Android 13+, allow notifications when prompted. The token is registered
after login; you can verify it in the Supabase table editor:

```sql
select user_id, platform, updated_at from public.device_tokens;
```

## 7. Test with two accounts

1. Sign in on two devices (or one device plus an emulator) with two accounts.
2. Open a chat on the recipient's device and grant notifications.
3. Send a message from the other account.
4. Unlock the recipient device; the notification should show the sender's
   username and the message text. The lock screen should keep the generic
   “New message” version.

If nothing arrives:

- Check **Edge Functions → send-push → Logs** for errors.
- Check **Database → Webhooks** delivery logs.
- Confirm `device_tokens` has the recipient's token.
- Confirm `FCM_SERVICE_ACCOUNT` was set in the Edge Function secrets.
- Confirm the recipient granted notification permission and Google Play
  services is available.
- Rebuild after adding `google-services.json`; without it the Firebase plugin
  is not applied and no token is generated.

The function removes tokens that FCM reports as invalid/unregistered.

## 8. CI and release builds

The **Translation CI** workflow reads the repository secret
`GOOGLE_SERVICES_JSON` and writes it to `app/google-services.json` before the
build. The secret may contain either the raw JSON or a base64-encoded copy of
the file. If the secret is absent, CI still builds with push disabled.

For release APK/AAB builds, keep the same secret available to the release
workflow; never commit the file.

Do not commit the file. If it leaks, rotate the Firebase Android app config and
the service-account key.

## 9. Security and privacy

- The FCM payload contains the sender's username and message text, but the app
  builds the notification with `VISIBILITY_PRIVATE` and a “New message” public
  version. A locked device shows the generic version; the sender and text appear
  only after unlock (and may remain in notification history). The privacy policy
  discloses this.
- The service account bypasses Firebase security rules; treat it as a secret.
- The webhook secret protects the public function URL.
- Firebase is used only for FCM. Auth, messages and realtime updates stay in
  Supabase.

## Notification taps

The notification carries `chat_id` in its data payload. Tapping it opens the
matching chat, both when the app is already running and when it is cold-started
from the notification. The payload also sets the Android notification channel to
`dsyphr_messages`.
