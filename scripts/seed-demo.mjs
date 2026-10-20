// Nạp dữ liệu demo — PLAN P7.1, DoD 5: ≥ 3 tháng giao dịch có 5 giao dịch bất thường cài sẵn,
// 1 quỹ chung 2 thành viên, ngân sách. Chạy lại được: xoá tài khoản demo cũ rồi tạo lại.
//
//   npm run db:seed-demo                       (local, lấy key từ `supabase status`)
//   SUPABASE_URL=... SUPABASE_ANON_KEY=... SUPABASE_SERVICE_ROLE_KEY=... DEMO_PASSWORD=... npm run db:seed-demo
//
// Tài khoản: demo.an@qlct.local (chủ quỹ), demo.binh@qlct.local (thành viên). Mật khẩu = DEMO_PASSWORD
// (mặc định "demo1234" — chỉ dùng cho local; trên project thật hãy đặt DEMO_PASSWORD khác).
import { loadEnv } from './lib/supabase-env.mjs';

const env = loadEnv();
const PASSWORD = process.env.DEMO_PASSWORD ?? 'demo1234';
const ACCOUNTS = [
  { email: 'demo.an@qlct.local', name: 'An' },
  { email: 'demo.binh@qlct.local', name: 'Bình' },
];

async function admin(method, path, body, extraHeaders = {}) {
  const res = await fetch(env.url + path, {
    method,
    headers: {
      apikey: env.serviceKey,
      Authorization: `Bearer ${env.serviceKey}`,
      'Content-Type': 'application/json',
      Prefer: 'return=representation',
      ...extraHeaders,
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) throw new Error(`${method} ${path} → ${res.status} ${text.slice(0, 500)}`);
  return data;
}

// PRNG cố định để mỗi lần chạy ra cùng dữ liệu.
let seed = 20261019;
const rand = () => ((seed = (seed * 1664525 + 1013904223) % 4294967296) / 4294967296);
const pick = (arr) => arr[Math.floor(rand() * arr.length)];
const between = (min, max, step = 1000) => Math.round((min + rand() * (max - min)) / step) * step;

const vnNow = new Date(Date.now() + 7 * 3600e3);
const todayIso = vnNow.toISOString().slice(0, 10);
const addDays = (iso, n) => new Date(Date.parse(`${iso}T00:00:00Z`) + n * 86400e3).toISOString().slice(0, 10);
const startIso = (() => {
  const d = new Date(Date.UTC(vnNow.getUTCFullYear(), vnNow.getUTCMonth() - 3, 1));
  return d.toISOString().slice(0, 10);
})();

console.log(`Dữ liệu từ ${startIso} tới ${todayIso}`);

// --- Xoá tài khoản demo cũ (cascade xoá sổ, giao dịch) ---
const existing = await admin('GET', '/auth/v1/admin/users?per_page=1000');
for (const u of existing.users ?? []) {
  if (ACCOUNTS.some((a) => a.email === u.email)) await admin('DELETE', `/auth/v1/admin/users/${u.id}`);
}

const users = [];
for (const a of ACCOUNTS) {
  const u = await admin('POST', '/auth/v1/admin/users', { email: a.email, password: PASSWORD, email_confirm: true, user_metadata: { display_name: a.name } });
  users.push({ ...a, id: u.id });
}
const [an, binh] = users;

const categories = await admin('GET', '/rest/v1/categories?ledger_id=is.null&select=id,name,type');
const cat = (name) => categories.find((c) => c.name === name).id;
const ledgers = await admin('GET', `/rest/v1/ledgers?kind=eq.personal&created_by=in.(${an.id},${binh.id})&select=id,created_by`);
const personal = (u) => ledgers.find((l) => l.created_by === u.id).id;
const stores = await admin('GET', '/rest/v1/stores?is_sample=eq.true&select=id,name');
const prices = await admin('GET', '/rest/v1/price_observations?source=eq.sample&select=store_id,product_name,unit_price');

const txs = [];
function tx(ledger, user, type, category, amount, date, extra = {}) {
  if (date > todayIso) return null;
  const hour = extra.hour ?? 12;
  const t = {
    ledger_id: ledger, created_by: user.id, type, category_id: cat(category), amount, occurred_on: date,
    occurred_at: `${date}T${String(hour).padStart(2, '0')}:${String(Math.floor(rand() * 60)).padStart(2, '0')}:00+07:00`,
    note: extra.note ?? null, merchant_name: extra.merchant ?? null, store_id: extra.store_id ?? null,
    source: extra.source ?? 'manual',
  };
  txs.push({ row: t, items: extra.items ?? [] });
  return t;
}

// --- Sổ cá nhân của An: thói quen đều đặn ---
const anLedger = personal(an);
for (let d = startIso; d <= todayIso; d = addDays(d, 1)) {
  const day = Number(d.slice(8, 10));
  const dow = new Date(`${d}T00:00:00Z`).getUTCDay(); // 0 = CN

  if (day === 5) tx(anLedger, an, 'income', 'Lương', 12000000, d, { note: 'Lương tháng', hour: 9 });
  if (day === 1) tx(anLedger, an, 'expense', 'Nhà ở', 3500000, d, { note: 'Tiền phòng trọ', hour: 20 });
  if (day === 10) tx(anLedger, an, 'expense', 'Sinh hoạt', between(420000, 610000), d, { note: 'Tiền điện', merchant: 'EVN Hà Nội', hour: 21 });
  if (day === 10) tx(anLedger, an, 'expense', 'Sinh hoạt', 220000, d, { note: 'Internet', merchant: 'FPT Telecom', hour: 21 });
  if (day === 12) tx(anLedger, an, 'expense', 'Sinh hoạt', between(90000, 130000), d, { note: 'Tiền nước', hour: 21 });

  if (rand() < 0.85) tx(anLedger, an, 'expense', 'Ăn uống', between(25000, 45000), d, { note: pick(['Phở', 'Bánh mì', 'Xôi', 'Bún chả']), hour: 7 });
  if (rand() < 0.8) tx(anLedger, an, 'expense', 'Ăn uống', between(35000, 65000), d, { note: pick(['Cơm trưa', 'Cơm tấm', 'Bún bò']), hour: 12 });
  if (rand() < 0.45) tx(anLedger, an, 'expense', 'Ăn uống', between(25000, 55000), d, { note: pick(['Cà phê', 'Trà sữa', 'Cà phê sữa đá']), hour: 15 });
  if (dow >= 1 && dow <= 5 && rand() < 0.35) tx(anLedger, an, 'expense', 'Đi lại', between(28000, 75000), d, { note: 'Grab đi làm', merchant: 'Grab', hour: 8 });
  if (rand() < 0.08) tx(anLedger, an, 'expense', 'Đi lại', between(60000, 90000), d, { note: 'Đổ xăng', hour: 18 });

  if (dow === 6) {
    // Đi chợ / siêu thị cuối tuần, kèm dòng hàng → sinh bảng giá thật của An.
    const store = pick(stores);
    const available = prices.filter((p) => p.store_id === store.id);
    const chosen = [...available].sort(() => rand() - 0.5).slice(0, 3 + Math.floor(rand() * 3));
    const items = chosen.map((p) => ({ name: p.product_name, quantity: 1, unit_price: p.unit_price }));
    const total = items.reduce((s, i) => s + i.unit_price, 0);
    if (total > 0) tx(anLedger, an, 'expense', 'Mua sắm', total, d, { merchant: store.name, store_id: store.id, items, source: 'receipt', hour: 10 });
  }
  if (rand() < 0.05) tx(anLedger, an, 'expense', 'Giải trí', between(90000, 220000), d, { note: pick(['Xem phim CGV', 'Karaoke']), hour: 20 });
  if (rand() < 0.03) tx(anLedger, an, 'expense', 'Sức khỏe', between(50000, 180000), d, { note: 'Nhà thuốc', hour: 19 });
  if (rand() < 0.04) tx(anLedger, an, 'expense', 'Học tập', between(40000, 150000), d, { note: pick(['Photo tài liệu', 'Sách']), hour: 16 });
}

// --- 5 giao dịch bất thường cài sẵn (F5.1b AC3) ---
const anomalies = [
  ['Ăn uống', 850000, addDays(startIso, 40), 'Ăn nhà hàng sinh nhật bạn'],
  ['Đi lại', 450000, addDays(startIso, 55), 'Taxi ra sân bay'],
  ['Ăn uống', 720000, addDays(startIso, 70), 'Liên hoan nhóm'],
  ['Mua sắm', 2400000, addDays(startIso, 84), 'Mua giày chạy bộ'],
  ['Ăn uống', 950000, addDays(todayIso, -2), 'Lẩu nướng cuối tuần'],
];
for (const [category, amount, date, note] of anomalies) tx(anLedger, an, 'expense', category, amount, date, { note, hour: 19 });

// --- Sổ cá nhân của Bình: ít giao dịch hơn ---
const binhLedger = personal(binh);
for (let d = startIso; d <= todayIso; d = addDays(d, 1)) {
  if (Number(d.slice(8, 10)) === 5) tx(binhLedger, binh, 'income', 'Lương', 10000000, d, { note: 'Lương tháng', hour: 9 });
  if (rand() < 0.6) tx(binhLedger, binh, 'expense', 'Ăn uống', between(30000, 60000), d, { note: pick(['Cơm trưa', 'Bún', 'Bánh mì']), hour: 12 });
}

// --- Quỹ chung "Nhà mình" ---
const fund = (await admin('POST', '/rest/v1/ledgers', { kind: 'shared', name: 'Nhà mình', description: 'Quỹ chi tiêu chung của An và Bình', created_by: an.id }))[0];
await admin('POST', '/rest/v1/ledger_members', { ledger_id: fund.id, user_id: binh.id, role: 'member' });
for (let d = startIso; d <= todayIso; d = addDays(d, 1)) {
  const day = Number(d.slice(8, 10));
  if (day === 6) {
    tx(fund.id, an, 'contribution', 'Đóng góp quỹ', 3000000, d, { note: 'Góp quỹ tháng', hour: 10 });
    tx(fund.id, binh, 'contribution', 'Đóng góp quỹ', 3000000, d, { note: 'Góp quỹ tháng', hour: 11 });
  }
  if (rand() < 0.3) {
    const who = rand() < 0.5 ? an : binh;
    // Ghi chú đi cùng danh mục hợp lý, để dữ liệu demo trông như thật.
    const [category, note] = pick([['Mua sắm', 'Đi chợ'], ['Mua sắm', 'Đồ dùng nhà'], ['Ăn uống', 'Ăn tối cùng nhau'], ['Sinh hoạt', 'Tiền gas']]);
    tx(fund.id, who, 'expense', category, between(80000, 450000), d, { note, hour: 18 });
  }
}

// --- Ghi vào DB theo lô ---
const sorted = txs.sort((a, b) => a.row.occurred_on.localeCompare(b.row.occurred_on));
let inserted = 0;
for (let i = 0; i < sorted.length; i += 200) {
  const batch = sorted.slice(i, i + 200);
  const rows = await admin('POST', '/rest/v1/transactions', batch.map((b) => b.row));
  const items = rows.flatMap((r, idx) => batch[idx].items.map((it) => ({ ...it, transaction_id: r.id, ledger_id: r.ledger_id })));
  if (items.length) await admin('POST', '/rest/v1/transaction_items', items, { Prefer: 'return=minimal' });
  inserted += rows.length;
}

await admin('POST', '/rest/v1/budgets', [
  { ledger_id: anLedger, category_id: cat('Ăn uống'), amount: 2500000 },
  { ledger_id: anLedger, category_id: cat('Đi lại'), amount: 600000 },
  { ledger_id: anLedger, category_id: null, amount: 9000000 },
  { ledger_id: fund.id, category_id: null, amount: 5000000 },
]);

// Giao dịch quỹ nhập bù sinh ra hàng chục thông báo "fund_tx" cũ — xoá để danh sách thông báo demo gọn.
await admin('DELETE', `/rest/v1/notifications?kind=eq.fund_tx&user_id=in.(${an.id},${binh.id})`, undefined, { Prefer: 'return=minimal' });

// Đồng ý AI sẵn cho tài khoản demo để thử ngay tính năng đọc ảnh.
await admin('PATCH', `/rest/v1/profiles?id=in.(${an.id},${binh.id})`, { ai_consent_at: new Date().toISOString() });

console.log(`Đã tạo ${inserted} giao dịch, quỹ "${fund.name}", 4 ngân sách cho ${users.map((u) => u.email).join(', ')}.`);
