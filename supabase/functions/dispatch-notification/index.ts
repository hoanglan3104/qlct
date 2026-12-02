// Gọi từ trigger notification_dispatch qua pg_net (không có JWT người dùng) — DESIGN D9, mục 7.
// Gửi push tới mọi thiết bị của người nhận, và email cho budget_100 / monthly_digest / weekly_digest nếu người dùng bật.
// Email tới profiles.notify_email nếu người dùng đặt, không thì tới email đăng nhập.
import { emailProvider, sendEmail } from '../_shared/email.ts';
import { fcmConfigured, sendPush } from '../_shared/fcm.ts';
import { adminClient, error, isInternalCall, json } from '../_shared/http.ts';

const EMAIL_KINDS = new Set(['budget_100', 'monthly_digest', 'weekly_digest', 'balance_change', 'fund_tx']);

Deno.serve(async (req) => {
  if (!isInternalCall(req)) return error(401, 'unauthorized', 'Chỉ database được gọi function này');
  const { id } = await req.json().catch(() => ({}));
  if (!id) return error(400, 'bad_request', 'Thiếu id');

  const admin = adminClient();
  const { data: n } = await admin.from('notifications').select('*').eq('id', id).maybeSingle();
  if (!n) return error(404, 'not_found', 'Không có thông báo');

  const { data: profile } = await admin.from('profiles').select('email, notify_email, notify_prefs').eq('id', n.user_id).single();
  const prefs = profile?.notify_prefs ?? {};
  const result = { push: 0, invalidTokens: 0, email: false };

  if (prefs.push !== false && fcmConfigured() && !n.pushed_at) {
    const { data: tokens } = await admin.from('device_tokens').select('token').eq('user_id', n.user_id);
    for (const { token } of tokens ?? []) {
      const r = await sendPush(token, {
        title: n.title,
        body: n.body,
        data: { notification_id: n.id, kind: n.kind, ledger_id: n.ledger_id ?? '', ...Object.fromEntries(Object.entries(n.payload ?? {}).map(([k, v]) => [k, String(v)])) },
      });
      if (r === 'sent') result.push++;
      if (r === 'invalid_token') {
        result.invalidTokens++;
        await admin.from('device_tokens').delete().eq('token', token);
      }
    }
    if (result.push > 0) await admin.from('notifications').update({ pushed_at: new Date().toISOString() }).eq('id', n.id);
  }

  const emailTo = profile?.notify_email || profile?.email;
  const wantEmailForKind = n.kind === 'balance_change' ? (prefs.balance_change !== false && prefs.email !== false) : (prefs.email !== false);
  if (EMAIL_KINDS.has(n.kind) && wantEmailForKind && emailTo && emailProvider() && !n.emailed_at) {
    result.email = await sendEmail(emailTo, n.title, n.body);
    if (result.email) await admin.from('notifications').update({ emailed_at: new Date().toISOString() }).eq('id', n.id);
  }

  return json({ ok: true, ...result });
});
