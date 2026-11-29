// Supabase Edge Function: send an FCM push when a message row is inserted.
//
// Deploy:
//   supabase functions deploy send-push
//
// Secrets:
//   FCM_SERVICE_ACCOUNT = the Firebase service-account JSON (string)
//   WEBHOOK_SECRET      = shared secret checked in x-webhook-secret
//
// The function is normally invoked by a Supabase Database Webhook on
// public.messages INSERT.  Supabase injects SUPABASE_URL and
// SUPABASE_SERVICE_ROLE_KEY into Edge Functions.

import { createClient } from "npm:@supabase/supabase-js@2";
import { GoogleAuth } from "npm:google-auth-library@9";

type MessageRecord = {
  id: string;
  chat_id: string;
  sender_id: string;
  body: string;
};

const MAX_TOKENS = 10;
const FCM_CONCURRENCY = 5;
const FCM_TIMEOUT_MS = 10_000;

type WebhookPayload = {
  type?: string;
  table?: string;
  record?: MessageRecord;
};

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);

  const webhookSecret = Deno.env.get("WEBHOOK_SECRET");
  if (!webhookSecret) {
    return json({ error: "server configuration missing" }, 500);
  }
  if (req.headers.get("x-webhook-secret") !== webhookSecret) {
    return json({ error: "unauthorized" }, 401);
  }

  let payload: WebhookPayload;
  try {
    payload = await req.json();
  } catch {
    return json({ error: "invalid json" }, 400);
  }

  const record = payload.record ?? (payload as unknown as MessageRecord);
  if (!record?.chat_id || !record?.id || !record?.sender_id) {
    return json({ error: "missing message record" }, 400);
  }

  const serviceKey =
    Deno.env.get("SUPABASE_SECRET_KEY") ??
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!serviceKey) return json({ error: "server key missing" }, 500);

  const supabase = createClient(
    Deno.env.get("SUPABASE_URL")!,
    serviceKey,
    { auth: { persistSession: false, autoRefreshToken: false } },
  );

  const { data: chat, error: chatError } = await supabase
    .from("chats")
    .select("user_a,user_b")
    .eq("id", record.chat_id)
    .maybeSingle();

  if (chatError || !chat) return json({ error: "chat not found" }, 404);

  const recipient =
    chat.user_a === record.sender_id ? chat.user_b : chat.user_a;

  const [{ data: sender }, { data: tokens }] = await Promise.all([
    supabase.from("profiles").select("username").eq("id", record.sender_id).maybeSingle(),
    supabase
      .from("device_tokens")
      .select("token")
      .eq("user_id", recipient)
      .order("updated_at", { ascending: false })
      .limit(MAX_TOKENS),
  ]);

  if (!tokens || tokens.length === 0) return json({ sent: 0, reason: "no tokens" });

  const serviceAccountRaw = Deno.env.get("FCM_SERVICE_ACCOUNT");
  if (!serviceAccountRaw) return json({ error: "FCM_SERVICE_ACCOUNT missing" }, 500);

  const credentials = JSON.parse(serviceAccountRaw);
  const auth = new GoogleAuth({
    credentials,
    scopes: ["https://www.googleapis.com/auth/firebase.messaging"],
  });
  const client = await auth.getClient();
  const accessToken = await client.getAccessToken();
  if (!accessToken.token) return json({ error: "no FCM access token" }, 500);

  const projectId = credentials.project_id;
  const title = sender?.username ?? "New message";
  const body = record.body.length > 180 ? `${record.body.slice(0, 177)}...` : record.body;
  const invalidTokens: string[] = [];
  let sent = 0;
  let throttled = 0;

  async function sendToToken(token: string) {
    try {
      const response = await fetch(
        `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`,
        {
          method: "POST",
          headers: {
            Authorization: `Bearer ${accessToken.token}`,
            "Content-Type": "application/json",
          },
          signal: AbortSignal.timeout(FCM_TIMEOUT_MS),
          body: JSON.stringify({
            message: {
              token,
              notification: { title, body },
              android: {
                notification: {
                  channel_id: "dsyphr_messages",
                  tag: record.chat_id,
                },
              },
              data: {
                chat_id: record.chat_id,
                message_id: record.id,
              },
            },
          }),
        },
      );

      if (response.ok) {
        sent += 1;
        return;
      }

      if (response.status === 429 || response.status >= 500) {
        // Transient. Do not drop the token; FCM asks callers to back off.
        throttled += 1;
        return;
      }

      if (response.status === 400 || response.status === 404 || response.status === 410) {
        // Unregistered/invalid token: remove it so we stop retrying.
        invalidTokens.push(token);
      }
    } catch {
      // Network/timeouts are transient too.
      throttled += 1;
    }
  }

  // Cap concurrency so a user with several devices cannot create a burst and
  // so the function stays inside its CPU/time budget.
  for (let i = 0; i < tokens.length; i += FCM_CONCURRENCY) {
    await Promise.all(
      tokens.slice(i, i + FCM_CONCURRENCY).map(({ token }) => sendToToken(token)),
    );
  }

  if (invalidTokens.length > 0) {
    await supabase.from("device_tokens").delete().in("token", invalidTokens);
  }

  return json({ sent, invalid: invalidTokens.length, throttled });
});
