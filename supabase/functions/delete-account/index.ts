// Supabase Edge Function: delete the caller's own account.
//
// Deploy:
//   supabase functions deploy delete-account
//
// No extra secrets are required. Supabase injects SUPABASE_URL and either
// SUPABASE_SECRET_KEY (new API keys) or SUPABASE_SERVICE_ROLE_KEY (legacy).
//
// The caller's JWT is verified against Supabase Auth, then the matching auth
// user is deleted. Foreign keys cascade to profiles, contacts, chats, messages
// and device_tokens. A client can only ever delete the account it is signed in
// to, because the user id is derived from the JWT, never from the request body.

import { createClient } from "npm:@supabase/supabase-js@2";

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Cache-Control": "no-store",
    },
  });
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);

  const authorization = req.headers.get("Authorization") ?? "";
  const match = authorization.match(/^Bearer\s+(.+)$/i);
  const jwt = match?.[1]?.trim();
  if (!jwt) return json({ error: "missing bearer token" }, 401);

  const url = Deno.env.get("SUPABASE_URL");
  const serviceKey =
    Deno.env.get("SUPABASE_SECRET_KEY") ??
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !serviceKey) {
    return json({ error: "server configuration missing" }, 500);
  }

  const admin = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const {
    data: { user },
    error: userError,
  } = await admin.auth.getUser(jwt);

  if (userError || !user) return json({ error: "invalid session" }, 401);

  const { error: deleteError } = await admin.auth.admin.deleteUser(user.id);
  if (deleteError) {
    console.error("delete-account failed", deleteError.message);
    return json({ error: "account deletion failed" }, 500);
  }

  return json({ deleted: true, userId: user.id });
});
