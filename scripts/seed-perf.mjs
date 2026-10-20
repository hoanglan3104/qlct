// Dữ liệu đo hiệu năng — REQUIREMENTS NFR-3: danh sách 2.000 giao dịch cuộn không giật (PLAN P9.3).
// Tạo tài khoản riêng demo.nhieu@qlct.local (mật khẩu = DEMO_PASSWORD, mặc định "demo1234") để không lẫn vào
// dữ liệu demo. Chạy lại được: xoá tài khoản cũ rồi tạo lại.
//   node scripts/seed-perf.mjs [số giao dịch, mặc định 2000]
import { loadEnv } from './lib/supabase-env.mjs';

const env = loadEnv();
const COUNT = Number(process.argv[2] ?? 2000);
const EMAIL = 'demo.nhieu@qlct.local';
const PASSWORD = process.env.DEMO_PASSWORD ?? 'demo1234';

async function admin(method, path, body, extra = {}) {
  const res = await fetch(env.url + path, {
    method,
    headers: { apikey: env.serviceKey, Authorization: `Bearer ${env.serviceKey}`, 'Content-Type': 'application/json', Prefer: 'return=representation', ...extra },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`${method} ${path} → ${res.status} ${text.slice(0, 300)}`);
  return text ? JSON.parse(text) : null;
}

const existing = await admin('GET', '/auth/v1/admin/users?per_page=1000');
for (const u of existing.users ?? []) if (u.email === EMAIL) await admin('DELETE', `/auth/v1/admin/users/${u.id}`);
const user = await admin('POST', '/auth/v1/admin/users', { email: EMAIL, password: PASSWORD, email_confirm: true, user_metadata: { display_name: 'Nhiều giao dịch' } });
const ledger = (await admin('GET', `/rest/v1/ledgers?created_by=eq.${user.id}&kind=eq.personal&select=id`))[0].id;
const cats = await admin('GET', '/rest/v1/categories?ledger_id=is.null&type=eq.expense&select=id,name');

let seed = 42;
const rand = () => ((seed = (seed * 1664525 + 1013904223) % 4294967296) / 4294967296);
const notes = ['Cà phê', 'Cơm trưa', 'Grab đi làm', 'Đi chợ', 'Trà sữa', 'Phở', 'Tiền điện', 'Mua sách', 'Xem phim', 'Đổ xăng'];
const today = new Date(Date.now() + 7 * 3600e3);
const rows = Array.from({ length: COUNT }, (_, i) => {
  const d = new Date(today.getTime() - Math.floor((i / COUNT) * 365) * 86400e3).toISOString().slice(0, 10);
  const c = cats[Math.floor(rand() * cats.length)];
  return {
    ledger_id: ledger, created_by: user.id, type: 'expense', category_id: c.id,
    amount: Math.round((20000 + rand() * 300000) / 1000) * 1000, occurred_on: d,
    occurred_at: `${d}T${String(7 + Math.floor(rand() * 14)).padStart(2, '0')}:${String(Math.floor(rand() * 60)).padStart(2, '0')}:00+07:00`,
    note: `${notes[Math.floor(rand() * notes.length)]} #${COUNT - i}`, source: 'manual',
  };
});
for (let i = 0; i < rows.length; i += 500) await admin('POST', '/rest/v1/transactions', rows.slice(i, i + 500), { Prefer: 'return=minimal' });
console.log(`Đã tạo ${EMAIL} với ${COUNT} giao dịch trong 365 ngày.`);
