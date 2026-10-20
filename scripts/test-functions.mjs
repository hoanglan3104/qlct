// Kiểm tra tích hợp các Edge Function trên Supabase local (PLAN P3.4, P3.11, P7.5).
// Cần: `supabase start`, `npm run functions:serve` (AI_PROVIDER=fake), và `npm run db:seed-demo`.
import { randomUUID } from 'node:crypto';
import { loadEnv, createClient } from './lib/supabase-env.mjs';

const env = loadEnv();
const api = createClient(env);
const results = [];
function check(name, condition, detail) {
  results.push(!!condition);
  console.log(`${condition ? 'PASS' : 'FAIL'}  ${name}${condition ? '' : `\n      ${JSON.stringify(detail).slice(0, 800)}`}`);
}
const rows = (r) => (Array.isArray(r.data) ? r.data : []);
const fn = (token, name, body, headers) => api.request('POST', `/functions/v1/${name}`, { token, body, headers });
const service = (method, path, body) => api.request(method, path, { token: env.serviceKey, body, headers: { apikey: env.serviceKey, Prefer: 'return=representation' } });
const jpeg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 0x10, 0x4a, 0x46, 0x49, 0x46, 0, 1, 0xff, 0xd9]);

// AI giả (AI_PROVIDER=fake) coi ảnh có chữ "UNREADABLE" là ảnh mờ không đọc được.
const unreadableJpeg = new Uint8Array([...jpeg.slice(0, -2), ...new TextEncoder().encode('UNREADABLE'), 0xff, 0xd9]);

async function uploadAttachment(user, ledgerId, kind, bytes = jpeg) {
  const id = randomUUID();
  const path = `${ledgerId}/${id}.jpg`;
  await api.insert(user.token, 'attachments', { id, ledger_id: ledgerId, kind, storage_path: path });
  await api.request('POST', `/storage/v1/object/attachments/${path}`, { token: user.token, body: bytes, headers: { 'Content-Type': 'image/jpeg' } });
  return id;
}

const run = randomUUID().slice(0, 8);
const U = await api.signUp(`fn-u-${run}@qlct.local`, 'matkhau123', 'Uyên');
const V = await api.signUp(`fn-v-${run}@qlct.local`, 'matkhau123', 'Vy');
const ledger = rows(await api.select(U.token, 'ledgers?select=id'))[0].id;
const cats = rows(await api.select(U.token, 'categories?ledger_id=is.null&select=id,name'));

// --- extract-receipt ---
const receiptId = await uploadAttachment(U, ledger, 'receipt');
let r = await fn(U.token, 'extract-receipt', { attachmentId: receiptId, kindHint: 'receipt' });
check('Chưa đồng ý gửi ảnh cho AI → 403 consent_required (F1.2 AC2)', r.status === 403 && r.data?.error === 'consent_required', r);

await api.update(U.token, `profiles?id=eq.${U.id}`, { ai_consent_at: new Date().toISOString() });
r = await fn(U.token, 'extract-receipt', { attachmentId: receiptId, kindHint: 'receipt' });
const d = r.data?.draft;
check('Đọc hóa đơn trả bản nháp đủ trường (F1.2 AC3)', r.status === 200 && d?.amount === 152000 && d?.merchantName && d?.items?.length === 4, r);
check('Gợi ý danh mục Mua sắm cho siêu thị', d?.suggestedCategoryId === cats.find((c) => c.name === 'Mua sắm')?.id, r.data);
check('Trường AI không chắc được đánh dấu (F1.2 AC5)', r.data?.lowConfidence?.includes('occurredAt'), r.data);
check('Có latencyMs để đo AC7', Number.isInteger(r.data?.latencyMs), r.data);

const slipId = await uploadAttachment(U, ledger, 'transfer_slip');
r = await fn(U.token, 'extract-receipt', { attachmentId: slipId, kindHint: 'transfer_slip' });
check('Bill chuyển khoản: chỉ còn 4 số cuối, nội dung đã che (F1.2 AC4)',
  r.data?.draft?.accountLast4 === '9123' && !JSON.stringify(r.data).includes('0123456789123') && r.data?.draft?.note?.includes('••••9123'), r.data);
check('Bill tiền nhà → danh mục Nhà ở', r.data?.draft?.suggestedCategoryId === cats.find((c) => c.name === 'Nhà ở')?.id, r.data);

r = await api.select(U.token, 'extractions?select=status,draft');
check('Người dùng đọc được lịch sử trích xuất của mình', rows(r).length === 2 && rows(r).every((e) => e.status === 'ok'), r);

const blurryId = await uploadAttachment(U, ledger, 'receipt', unreadableJpeg);
r = await fn(U.token, 'extract-receipt', { attachmentId: blurryId, kindHint: 'receipt' });
check('Ảnh không đọc được → 422 unreadable, app chuyển sang nhập tay (F1.2 AC6)', r.status === 422 && r.data?.error === 'unreadable', r);
r = await api.select(U.token, `extractions?attachment_id=eq.${blurryId}&select=status`);
check('Lượt đọc hỏng vẫn được ghi lại (tính vào quota, đo được tỷ lệ lỗi)', rows(r)[0]?.status === 'unreadable', r);
check('Bảng extractions không lưu số tài khoản đầy đủ (NFR-6)', !JSON.stringify(r.data).includes('0123456789123'), r);

r = await fn(V.token, 'extract-receipt', { attachmentId: receiptId });
check('Người ngoài sổ gọi với ảnh của U → 404', r.status === 404, r);
r = await fn(undefined, 'extract-receipt', { attachmentId: receiptId });
check('Không đăng nhập → 401', r.status === 401, r);

// Quota: chèn sẵn 30 lượt hôm nay → lượt kế tiếp bị chặn.
const filler = Array.from({ length: 30 }, () => ({ attachment_id: receiptId, created_by: U.id, status: 'ok', provider: 'fake', model: 'fake' }));
await service('POST', '/rest/v1/extractions', filler);
r = await fn(U.token, 'extract-receipt', { attachmentId: receiptId });
check('Hết 30 lượt / ngày → 429 ai_quota (PLAN R2)', r.status === 429 && r.data?.error === 'ai_quota', r);

// --- monthly-insight ---
const month = new Date(Date.now() + 7 * 3600e3).toISOString().slice(0, 7) + '-01';
r = await fn(U.token, 'monthly-insight', { ledgerId: ledger, month });
check('Dưới 10 giao dịch → insufficient_data (F4.4 AC4)', r.status === 200 && r.data?.status === 'insufficient_data', r);

const login = await api.request('POST', '/auth/v1/token?grant_type=password', { body: { email: 'demo.an@qlct.local', password: process.env.DEMO_PASSWORD ?? 'demo1234' } });
const demo = { token: login.data?.access_token };
check('Đăng nhập được tài khoản demo (chạy npm run db:seed-demo trước)', !!demo.token, login);
const demoLedger = rows(await api.select(demo.token, 'ledgers?kind=eq.personal&select=id'))[0]?.id;
const prev = (() => { const t = new Date(Date.now() + 7 * 3600e3); return new Date(Date.UTC(t.getUTCFullYear(), t.getUTCMonth() - 1, 1)).toISOString().slice(0, 10); })();

// --- Phát hiện bất thường trên dữ liệu demo (F5.1b AC3, PLAN P7.5) ---
// seed-demo.mjs cài sẵn đúng 5 khoản chi bất thường; ghi chú dưới đây là của 5 khoản đó.
const PLANTED = ['Ăn nhà hàng sinh nhật bạn', 'Taxi ra sân bay', 'Liên hoan nhóm', 'Mua giày chạy bộ', 'Lẩu nướng cuối tuần'];
r = await api.rpc(demo.token, 'detect_anomalies', { p_ledger: demoLedger, p_from: '2000-01-01', p_to: '2100-01-01' });
const found = rows(r);
const hits = found.filter((a) => PLANTED.includes(a.note)).length;
const falseByMonth = {};
for (const a of found.filter((x) => !PLANTED.includes(x.note))) falseByMonth[a.occurred_on.slice(0, 7)] = (falseByMonth[a.occurred_on.slice(0, 7)] ?? 0) + 1;
check(`Phát hiện ≥ 4/5 khoản bất thường cài sẵn (thấy ${hits})`, hits >= 4, found);
check('Báo nhầm ≤ 2 khoản mỗi tháng', Object.values(falseByMonth).every((n) => n <= 2), falseByMonth);
check('Mỗi khoản bất thường có lý do dễ hiểu', found.every((a) => /^Cao gấp [\d,]+ lần mức thường chi cho /.test(a.reason)), found.map((a) => a.reason));

// --- Dự báo 3 mốc cuối tháng (UI-UPGRADE-PLAN U3.4) ---
r = await api.rpc(demo.token, 'forecast_months', { p_ledger: demoLedger });
const fm = rows(r);
check('Dự báo 3 mốc: tháng này theo nhịp + 2 tháng sau', fm.length === 3 && fm[0].method === 'pace' && fm.slice(1).every((x) => x.method === 'moving_average'), fm);
check('Mỗi mốc có thấp ≤ giữa ≤ cao', fm.every((x) => x.low <= x.mid && x.mid <= x.high), fm);
check('Càng xa khoảng càng rộng', fm.length === 3 && fm[2].high - fm[2].low >= fm[1].high - fm[1].low, fm);
r = await api.rpc(U.token, 'forecast_months', { p_ledger: demoLedger });
check('Người ngoài không dự báo được sổ khác', rows(r).length === 0, r);

// --- Nhịp chi 7 ngày (UI-UPGRADE-PLAN U4.2) ---
r = await api.rpc(demo.token, 'weekly_rhythm', { p_ledger: demoLedger });
const wr = rows(r);
const wDays = wr.filter((x) => x.kind === 'day');
const wCats = wr.filter((x) => x.kind === 'category');
check('Nhịp chi: đủ 7 ngày, ngày cuối là hôm nay', wDays.length === 7 && wDays[6].day.slice(0, 10) === new Date(Date.now() + 7 * 3600e3).toISOString().slice(0, 10), wDays);
check('Tổng 7 ngày khớp tổng theo danh mục', wDays.reduce((a, x) => a + Number(x.amount), 0) === wCats.reduce((a, x) => a + Number(x.amount), 0), { wDays, wCats });
r = await api.rpc(U.token, 'weekly_rhythm', { p_ledger: demoLedger });
check('Người ngoài chỉ thấy 0, không thấy danh mục', rows(r).every((x) => x.kind === 'day' && Number(x.amount) === 0), r);

r = await fn(demo.token, 'monthly-insight', { ledgerId: demoLedger, month: prev });
const insight = r.data?.insight;
check('Có nhận xét cho tháng trước', r.status === 200 && r.data?.status === 'ok' && insight?.content?.length > 20, r);
check('Đề xuất ngân sách gắn danh mục có thật (F2.2 AC1)', (insight?.suggestions ?? []).every((s) => s.category_id && s.suggested_budget > 0), insight);
r = await fn(demo.token, 'monthly-insight', { ledgerId: demoLedger, month: prev });
check('Gọi lại khi dữ liệu không đổi → dùng cache (F4.4 AC3)', r.data?.cached === true, r.data);
r = await fn(U.token, 'monthly-insight', { ledgerId: demoLedger, month: prev });
check('Người ngoài không lấy được nhận xét sổ khác', r.status === 403, r);

// --- dispatch-notification + cleanup-attachments: chỉ nhận lời gọi nội bộ ---
r = await fn(U.token, 'dispatch-notification', { id: randomUUID() });
check('dispatch-notification từ chối người dùng thường', r.status === 401, r);
const notif = rows(await api.select(demo.token, 'notifications?select=id,kind&kind=eq.budget_100'))[0]
  ?? rows(await api.select(demo.token, 'notifications?select=id,kind'))[0];
r = await fn(undefined, 'dispatch-notification', { id: notif?.id }, { 'x-internal-secret': 'local-dev-internal-secret' });
check('dispatch-notification chạy với secret nội bộ', r.status === 200 && r.data?.ok, r);

const orphanId = randomUUID();
await api.insert(U.token, 'attachments', { id: orphanId, ledger_id: ledger, kind: 'receipt', storage_path: `${ledger}/${orphanId}.jpg` });
await service('PATCH', `/rest/v1/attachments?id=eq.${orphanId}`, { created_at: new Date(Date.now() - 48 * 3600e3).toISOString() });
r = await fn(undefined, 'cleanup-attachments', {}, { 'x-internal-secret': 'local-dev-internal-secret' });
const still = rows(await service('GET', `/rest/v1/attachments?id=eq.${orphanId}`));
check('Dọn ảnh bỏ ngang quá 24 giờ (P3.5)', r.status === 200 && r.data?.removed >= 1 && still.length === 0, r);

// Xoá quỹ chung → ảnh của quỹ trong Storage cũng phải được dọn ở lượt chạy kế tiếp.
const fund = (await api.rpc(U.token, 'create_shared_ledger', { p_name: 'Quỹ tạm' })).data;
const fundPhoto = await uploadAttachment(U, fund.id, 'receipt');
await api.remove(U.token, `ledgers?id=eq.${fund.id}`);
r = await fn(undefined, 'cleanup-attachments', {}, { 'x-internal-secret': 'local-dev-internal-secret' });
const gone = await api.request('GET', `/storage/v1/object/attachments/${fund.id}/${fundPhoto}.jpg`, { token: env.serviceKey, headers: { apikey: env.serviceKey } });
check('Xoá quỹ → ảnh của quỹ trong Storage được dọn', r.data?.removedFromDeletedLedgers >= 1 && gone.status >= 400, { cleanup: r.data, get: gone.status });

const passed = results.filter(Boolean).length;
console.log(`\n${passed}/${results.length} kiểm tra đạt`);
process.exit(passed === results.length ? 0 : 1);
