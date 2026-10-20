import { createClient, type SupabaseClient } from 'npm:@supabase/supabase-js@2';

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json; charset=utf-8' } });
}

export function error(status: number, code: string, message: string): Response {
  return json({ error: code, message }, status);
}

/** Client chạy dưới quyền người gọi — RLS áp như khi app gọi thẳng. */
export function userClient(req: Request): SupabaseClient {
  return createClient(Deno.env.get('SUPABASE_URL')!, Deno.env.get('SUPABASE_ANON_KEY')!, {
    global: { headers: { Authorization: req.headers.get('Authorization') ?? '' } },
    auth: { persistSession: false },
  });
}

/** Client service role — chỉ dùng cho việc người dùng không được tự làm (ghi extractions, insights, tải ảnh). */
export function adminClient(): SupabaseClient {
  return createClient(Deno.env.get('SUPABASE_URL')!, Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!, {
    auth: { persistSession: false },
  });
}

export async function requireUser(req: Request) {
  const client = userClient(req);
  const { data, error: err } = await client.auth.getUser();
  if (err || !data.user) return { client, user: null };
  return { client, user: data.user };
}

/** Function chỉ gọi từ database (pg_net) — kiểm header bí mật thay cho JWT (verify_jwt = false). */
export function isInternalCall(req: Request): boolean {
  const expected = Deno.env.get('INTERNAL_SECRET');
  return !!expected && req.headers.get('x-internal-secret') === expected;
}

/** Ngày hiện tại giờ Việt Nam, YYYY-MM-DD. */
export function vnToday(now = new Date()): string {
  return new Date(now.getTime() + 7 * 3600e3).toISOString().slice(0, 10);
}

export function base64FromBytes(bytes: Uint8Array): string {
  let binary = '';
  const chunk = 0x8000;
  for (let i = 0; i < bytes.length; i += chunk) binary += String.fromCharCode(...bytes.subarray(i, i + chunk));
  return btoa(binary);
}
