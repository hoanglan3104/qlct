// Kiểm tra trọn luồng trên project đã deploy (PLAN P1.1, P9.4), dùng AI thật — không dùng bản giả như test-functions.mjs.
// Tạo một user tạm, quét một ảnh hoá đơn, tạo khoản chi vượt ngân sách (sinh thông báo → pg_net gọi
// dispatch-notification), xin nhận xét tháng, rồi xoá user tạm.
//
//   SUPABASE_URL=... SUPABASE_ANON_KEY=... SUPABASE_SERVICE_ROLE_KEY=... node scripts/smoke-cloud.mjs <ảnh-hoá-đơn.jpg>
import { randomBytes } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { createClient, loadEnv } from './lib/supabase-env.mjs';

const image = process.argv[2];
if (!image) {
  console.error('Cần đường dẫn ảnh hoá đơn: node scripts/smoke-cloud.mjs <ảnh.jpg>');
  process.exit(1);
}
const env = loadEnv();
const api = createClient(env);
let failed = 0;
const check = (ok, label, detail = '') => {
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${label}${detail ? ` — ${detail}` : ''}`);
  if (!ok) failed++;
};
const admin = (method, path, body) => fetch(env.url + path, {
  method,
  headers: { apikey: env.serviceKey, Authorization: `Bearer ${env.serviceKey}`, 'Content-Type': 'application/json' },
  body: body === undefined ? undefined : JSON.stringify(body),
});
const fn = async (token, name, body) => {
  const started = Date.now();
  const r = await api.request('POST', `/functions/v1/${name}`, { token, body });
  return { ...r, ms: Date.now() - started };
};

const email = `smoke.${Date.now()}@qlct.local`;
const user = await api.signUp(email, randomBytes(12).toString('base64url'), 'Smoke test');
check(Boolean(user.token), 'Đăng ký không cần xác nhận email', email);
try {
  const ledger = (await api.select(user.token, `ledgers?kind=eq.personal&select=id`)).data[0].id;
  await api.update(user.token, `profiles?id=eq.${user.id}`, { ai_consent_at: new Date().toISOString() });

  // --- Quét hoá đơn bằng AI thật ---
  const attachmentId = crypto.randomUUID();
  const path = `${ledger}/${attachmentId}.jpg`;
  await api.insert(user.token, 'attachments', { id: attachmentId, ledger_id: ledger, kind: 'receipt', storage_path: path });
  const up = await api.request('POST', `/storage/v1/object/attachments/${path}`, { token: user.token, body: readFileSync(image), headers: { 'Content-Type': 'image/jpeg' } });
  check(up.status === 200, 'Tải ảnh lên Storage', `HTTP ${up.status}`);
  const scan = await fn(user.token, 'extract-receipt', { attachmentId });
  check(scan.status === 200, 'extract-receipt (AI thật)', `HTTP ${scan.status}, ${scan.ms} ms`);
  if (scan.status === 200) console.log(`      → ${JSON.stringify(scan.data.draft).slice(0, 300)}`);
  else console.log(`      → ${JSON.stringify(scan.data).slice(0, 300)}`);

  // --- Vượt ngân sách → thông báo → pg_net gọi dispatch-notification ---
  const cat = (await api.select(user.token, 'categories?ledger_id=is.null&type=eq.expense&select=id&limit=1')).data[0].id;
  await api.insert(user.token, 'budgets', { ledger_id: ledger, category_id: cat, amount: 100000 });
  const today = new Date(Date.now() + 7 * 3600e3).toISOString().slice(0, 10);
  const tx = await api.insert(user.token, 'transactions', { ledger_id: ledger, type: 'expense', category_id: cat, amount: 150000, occurred_on: today, note: 'smoke test', source: 'manual' });
  check(tx.status === 201, 'Ghi khoản chi', `HTTP ${tx.status}`);
  let notes = [];
  for (let i = 0; i < 10 && notes.length === 0; i++) {
    notes = (await api.select(user.token, 'notifications?select=kind,title')).data ?? [];
    if (notes.length === 0) await new Promise((r) => setTimeout(r, 1000));
  }
  check(notes.some((n) => n.kind.startsWith('budget_')), 'Thông báo vượt ngân sách', notes.map((n) => n.title).join(' | '));

  // --- Nhận xét tháng bằng AI thật (cần ≥ 10 giao dịch trong tháng) ---
  const cats = (await api.select(user.token, 'categories?ledger_id=is.null&type=eq.expense&select=id&limit=4')).data;
  const more = Array.from({ length: 10 }, (_, i) => ({
    ledger_id: ledger, type: 'expense', category_id: cats[i % cats.length].id, amount: 20000 + i * 5000,
    occurred_on: today, note: `smoke ${i + 1}`, source: 'manual',
  }));
  await api.insert(user.token, 'transactions', more);
  const month = `${today.slice(0, 7)}-01`;
  const insight = await fn(user.token, 'monthly-insight', { ledgerId: ledger, month });
  check(insight.status === 200, 'monthly-insight (AI thật)', `HTTP ${insight.status}, ${insight.ms} ms`);
  console.log(`      → ${String(insight.data?.insight?.content ?? JSON.stringify(insight.data)).slice(0, 240)}`);
} finally {
  const del = await admin('DELETE', `/auth/v1/admin/users/${user.id}`);
  check(del.ok, 'Xoá user tạm', `HTTP ${del.status}`);
}
console.log(failed ? `\n${failed} kiểm tra lỗi` : '\nTất cả đạt');
process.exit(failed ? 1 : 0);
