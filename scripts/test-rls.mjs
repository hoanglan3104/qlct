// Kiểm tra phân quyền và trigger ở database bằng API thật, đúng như app gọi (PLAN P1.6, P5.5; DESIGN mục 9).
// Tạo 3 người dùng mới mỗi lần chạy: A (chủ quỹ), B (thành viên quỹ), C (người ngoài).
// Chạy: npm run test:rls   (cần `supabase start`; hoặc đặt SUPABASE_URL / SUPABASE_ANON_KEY / SUPABASE_SERVICE_ROLE_KEY)
import { randomUUID } from 'node:crypto';
import { loadEnv, createClient } from './lib/supabase-env.mjs';

const env = loadEnv();
const api = createClient(env);
const results = [];

function check(name, condition, detail) {
  results.push({ name, ok: !!condition });
  console.log(`${condition ? 'PASS' : 'FAIL'}  ${name}${condition ? '' : `\n      ${JSON.stringify(detail)}`}`);
}
const isError = (r) => r.status >= 400;
const rows = (r) => (Array.isArray(r.data) ? r.data : []);
const today = new Date(Date.now() + 7 * 3600e3).toISOString().slice(0, 10);

const run = randomUUID().slice(0, 8);
const A = await api.signUp(`a-${run}@qlct.local`, 'matkhau123', 'An');
const B = await api.signUp(`b-${run}@qlct.local`, 'matkhau123', 'Bình');
const C = await api.signUp(`c-${run}@qlct.local`, 'matkhau123', 'Chi');

// --- F0.1 AC1: đăng ký trùng email bị từ chối, không tạo tài khoản mới ---
let dup = await api.request('POST', '/auth/v1/signup', { body: { email: `a-${run}@qlct.local`, password: 'matkhau123' } });
check('Đăng ký lại email đã có → lỗi user_already_exists (F0.1 AC1)', dup.status >= 400 && /already|exists/.test(JSON.stringify(dup.data)), dup);

// --- F0.1 AC2: đăng ký xong có sổ cá nhân + danh mục mặc định ---
const aLedgers = rows(await api.select(A.token, 'ledgers?select=*'));
check('A có đúng 1 sổ cá nhân sau khi đăng ký', aLedgers.length === 1 && aLedgers[0].kind === 'personal', aLedgers);
const aPersonal = aLedgers[0]?.id;
const aMembers = rows(await api.select(A.token, `ledger_members?ledger_id=eq.${aPersonal}`));
check('A là owner của sổ cá nhân', aMembers.length === 1 && aMembers[0].role === 'owner', aMembers);
const cats = rows(await api.select(A.token, 'categories?select=id,name,type&ledger_id=is.null'));
check('Có 15 danh mục mặc định', cats.length === 15, cats.length);
const catId = (name) => cats.find((c) => c.name === name)?.id;

// --- Giao dịch cá nhân ---
let r = await api.insert(A.token, 'transactions', { ledger_id: aPersonal, type: 'expense', amount: 35000, category_id: catId('Ăn uống'), note: 'Cà phê' });
const aTx = rows(r)[0];
check('A thêm khoản chi vào sổ cá nhân', r.status === 201 && aTx?.created_by === A.id && aTx?.version === 1, r);

r = await api.insert(A.token, 'transactions', { ledger_id: aPersonal, type: 'expense', amount: -5, category_id: catId('Ăn uống') });
check('Số tiền ≤ 0 bị từ chối', isError(r), r);

r = await api.insert(A.token, 'transactions', { ledger_id: aPersonal, type: 'income', amount: 1000, category_id: catId('Ăn uống') });
check('Danh mục khác loại giao dịch bị từ chối', isError(r), r);

r = await api.insert(A.token, 'transactions', { ledger_id: aPersonal, type: 'contribution', amount: 1000, category_id: cats.find((c) => c.type === 'contribution').id });
check('Khoản đóng góp trong sổ cá nhân bị từ chối (BR-2)', isError(r), r);

r = await api.select(B.token, `transactions?ledger_id=eq.${aPersonal}`);
check('B không đọc được giao dịch của A', rows(r).length === 0, r);

r = await api.insert(B.token, 'transactions', { ledger_id: aPersonal, type: 'expense', amount: 1000, category_id: catId('Ăn uống') });
check('B không ghi được vào sổ của A', isError(r), r);

r = await api.insert(A.token, 'transactions', { ledger_id: aPersonal, type: 'expense', amount: 1000, category_id: catId('Ăn uống'), created_by: B.id });
check('Không giả mạo được created_by', r.status === 201 && rows(r)[0].created_by === A.id, r);

r = await api.remove(A.token, `transactions?id=eq.${aTx.id}`);
check('Không ai xoá cứng được giao dịch (D8)', isError(r), r);

r = await api.update(A.token, `transactions?id=eq.${aTx.id}&version=eq.1`, { amount: 40000 });
check('Sửa với version đúng → version tăng lên 2', rows(r)[0]?.version === 2 && rows(r)[0]?.updated_by === A.id, r);
r = await api.update(A.token, `transactions?id=eq.${aTx.id}&version=eq.1`, { amount: 45000 });
check('Sửa với version cũ → 0 dòng (phát hiện xung đột)', r.status === 200 && rows(r).length === 0, r);

r = await api.update(A.token, `transactions?id=eq.${aTx.id}`, { deleted_at: new Date().toISOString() });
check('Xoá mềm được', rows(r)[0]?.deleted_at, r);
r = await api.rpc(A.token, 'transaction_history', { p_tx: aTx.id });
check('Lịch sử ghi đủ update + delete', rows(r).map((x) => x.action).join(',') === 'update,delete' && rows(r)[0].changed_by_name === 'An', r);

r = await api.select(A.token, `transactions?ledger_id=eq.${aPersonal}&deleted_at=not.is.null&select=id`);
check('Lọc giao dịch đã xoá bằng deleted_at=not.is.null (cú pháp app dùng)', r.status === 200 && rows(r).some((x) => x.id === aTx.id), r);

r = await api.update(A.token, `transactions?id=eq.${aTx.id}`, { created_by: B.id });
check('Không đổi được người tạo', isError(r), r);

// --- Hồ sơ ---
r = await api.update(A.token, `profiles?id=eq.${A.id}`, { email: 'hack@x.y' });
check('Không sửa được cột email của profile', isError(r), r);
r = await api.update(A.token, `profiles?id=eq.${A.id}`, { display_name: 'An Nguyễn' });
check('Sửa được tên hiển thị', rows(r)[0]?.display_name === 'An Nguyễn', r);
r = await api.select(C.token, `profiles?id=eq.${A.id}`);
check('C không xem được profile của A', rows(r).length === 0, r);

// --- Quỹ chung (F3.1–F3.4) ---
r = await api.insert(A.token, 'ledgers', { kind: 'shared', name: 'Lách luật' });
check('Không tạo sổ trực tiếp qua bảng (phải qua RPC)', isError(r), r);

r = await api.rpc(A.token, 'create_shared_ledger', { p_name: 'Nhà mình', p_description: 'Quỹ chung hai vợ chồng' });
const fund = r.data;
check('A tạo quỹ chung qua RPC', r.status === 200 && fund?.kind === 'shared', r);

r = await api.rpc(A.token, 'create_invite', { p_ledger: fund.id });
const invite = r.data;
check('A (chủ quỹ) tạo được mã mời 8 ký tự', /^[A-Z0-9]{8}$/.test(invite?.code ?? ''), r);

r = await api.rpc(B.token, 'accept_invite', { p_code: 'SAIMAMOI' });
check('Mã mời sai bị từ chối với mã 400 (không phải lỗi máy chủ)', r.status === 400 && /không hợp lệ/.test(r.data?.message ?? ''), r);
r = await api.rpc(B.token, 'accept_invite', { p_code: invite.code.toLowerCase() });
check('B tham gia quỹ bằng mã mời', r.status === 200 && r.data === fund.id, r);

r = await api.rpc(B.token, 'create_invite', { p_ledger: fund.id });
check('B (thành viên) không tạo được mã mời', isError(r), r);
r = await api.select(C.token, `ledgers?id=eq.${fund.id}`);
check('C không thấy quỹ', rows(r).length === 0, r);
r = await api.select(B.token, `profiles?id=eq.${A.id}`);
check('B thấy tên A vì cùng quỹ', rows(r)[0]?.display_name === 'An Nguyễn', r);

r = await api.insert(A.token, 'transactions', { ledger_id: fund.id, type: 'expense', amount: 200000, category_id: catId('Ăn uống'), note: 'Đi chợ' });
const fundTxA = rows(r)[0];
r = await api.insert(B.token, 'transactions', { ledger_id: fund.id, type: 'contribution', amount: 2000000, category_id: cats.find((c) => c.type === 'contribution').id });
const fundTxB = rows(r)[0];
check('B đóng góp vào quỹ', r.status === 201 && fundTxB?.created_by === B.id, r);

r = await api.update(B.token, `transactions?id=eq.${fundTxA.id}`, { amount: 1 });
check('B không sửa được giao dịch của A (F3.4 AC1)', r.status === 200 && rows(r).length === 0, r);
r = await api.update(A.token, `transactions?id=eq.${fundTxB.id}`, { note: 'Tháng 11' });
check('A (chủ quỹ) sửa được giao dịch của B', rows(r)[0]?.note === 'Tháng 11', r);
r = await api.rpc(B.token, 'transaction_history', { p_tx: fundTxB.id });
check('B xem được lịch sử: A đã sửa', rows(r)[0]?.changed_by === A.id, r);
r = await api.rpc(C.token, 'transaction_history', { p_tx: fundTxB.id });
check('C không xem được lịch sử', rows(r).length === 0, r);

r = await api.rpc(A.token, 'ledger_balance', { p_ledger: fund.id });
check('Số dư quỹ = đóng góp − chi (BR-4)', rows(r)[0]?.balance === 1800000, r);
r = await api.rpc(C.token, 'ledger_balance', { p_ledger: fund.id });
check('C đọc số dư quỹ ra 0', rows(r)[0]?.balance === 0, r);

r = await api.rpc(A.token, 'member_summary', { p_ledger: fund.id, p_from: '2000-01-01', p_to: '2100-01-01' });
const bSummary = rows(r).find((m) => m.user_id === B.id);
check('Tổng hợp theo thành viên: B đóng góp 2.000.000', bSummary?.contribution === 2000000 && rows(r).length === 2, r);

r = await api.select(A.token, `notifications?kind=eq.fund_tx`);
check('A nhận thông báo khi B thêm giao dịch vào quỹ (F5.2 AC4)', rows(r).length === 1, r);
r = await api.select(B.token, `notifications?user_id=eq.${A.id}`);
check('B không đọc được thông báo của A', rows(r).length === 0, r);

r = await api.rpc(B.token, 'remove_member', { p_ledger: fund.id, p_user: A.id });
check('B không xoá được A', isError(r), r);
r = await api.rpc(A.token, 'leave_ledger', { p_ledger: fund.id });
check('Chủ quỹ duy nhất không rời được khi còn thành viên', isError(r), r);
r = await api.rpc(A.token, 'set_member_role', { p_ledger: fund.id, p_user: A.id, p_role: 'member' });
check('Không hạ quyền chủ quỹ cuối cùng', isError(r), r);

// --- Ngân sách + cảnh báo (F5.1a) ---
r = await api.insert(B.token, 'budgets', { ledger_id: fund.id, amount: 100000 });
check('Thành viên không đặt được ngân sách quỹ', isError(r), r);
r = await api.insert(A.token, 'budgets', { ledger_id: aPersonal, category_id: catId('Đi lại'), amount: 100000 });
check('A đặt ngân sách Đi lại 100.000', r.status === 201, r);
await api.insert(A.token, 'transactions', { ledger_id: aPersonal, type: 'expense', amount: 85000, category_id: catId('Đi lại'), occurred_on: today });
r = await api.select(A.token, 'notifications?kind=like.budget*&select=kind,body');
check('Chạm 80% ngân sách → 1 thông báo budget_80', rows(r).length === 1 && rows(r)[0].kind === 'budget_80', r);
await api.insert(A.token, 'transactions', { ledger_id: aPersonal, type: 'expense', amount: 1000, category_id: catId('Đi lại'), occurred_on: today });
r = await api.select(A.token, 'notifications?kind=like.budget*');
check('Thêm giao dịch vẫn trên 80% → không báo trùng', rows(r).length === 1, r);
await api.insert(A.token, 'transactions', { ledger_id: aPersonal, type: 'expense', amount: 20000, category_id: catId('Đi lại'), occurred_on: today });
r = await api.select(A.token, 'notifications?kind=eq.budget_100');
check('Vượt 100% → thêm thông báo budget_100', rows(r).length === 1, r);
r = await api.rpc(A.token, 'budget_status', { p_ledger: aPersonal, p_month: today });
check('budget_status: đã chi 106.000 / 100.000', rows(r)[0]?.spent === 106000, r);

// --- Mục tiêu quỹ + ngưỡng cảnh báo riêng (UI-UPGRADE-PLAN U5.1, U5.5) ---
r = await api.update(A.token, `ledgers?id=eq.${fund.id}`, { monthly_goal: 30000000 });
check('Chủ quỹ đặt được mục tiêu tháng', rows(r)[0]?.monthly_goal === 30000000, r);
r = await api.update(B.token, `ledgers?id=eq.${fund.id}`, { monthly_goal: 1000 });
check('Thành viên không đổi được mục tiêu quỹ', isError(r) || rows(r).length === 0, r);
r = await api.update(A.token, `profiles?id=eq.${A.id}`, { budget_alert_pct: 40 });
check('Ngưỡng cảnh báo ngoài 50–95% bị từ chối', isError(r), r);
r = await api.update(A.token, `profiles?id=eq.${A.id}`, { budget_alert_pct: 60 });
check('A đặt ngưỡng cảnh báo 60%', rows(r)[0]?.budget_alert_pct === 60, r);
r = await api.update(B.token, `profiles?id=eq.${A.id}`, { budget_alert_pct: 90 });
check('B không đổi được ngưỡng của A', isError(r) || rows(r).length === 0, r);
r = await api.insert(A.token, 'budgets', { ledger_id: aPersonal, category_id: catId('Mua sắm'), amount: 100000 });
await api.insert(A.token, 'transactions', { ledger_id: aPersonal, type: 'expense', amount: 65000, category_id: catId('Mua sắm'), occurred_on: today });
r = await api.select(A.token, `notifications?kind=eq.budget_80&payload->>budget_id=eq.${rows(await api.select(A.token, `budgets?ledger_id=eq.${aPersonal}&category_id=eq.${catId('Mua sắm')}&select=id`))[0]?.id}`);
check('Chi 65% với ngưỡng 60% → báo "sắp chạm"', rows(r).length === 1, r);

// --- Duyệt chi, quyền mời, email nhận, tóm tắt tuần (NEW-DESIGN-PLAN N4) ---
r = await api.update(B.token, `ledgers?id=eq.${fund.id}`, { approval_threshold: 1 });
check('Thành viên không bật được duyệt chi', isError(r) || rows(r).length === 0, r);
r = await api.update(A.token, `ledgers?id=eq.${fund.id}`, { approval_threshold: 500000 });
check('Chủ quỹ đặt ngưỡng duyệt chi 500.000', rows(r)[0]?.approval_threshold === 500000, r);
const balanceOf = async (id) => rows(await api.rpc(A.token, 'ledger_balance', { p_ledger: id }))[0]?.balance;
const fundBefore = await balanceOf(fund.id);
r = await api.insert(B.token, 'transactions', { ledger_id: fund.id, type: 'expense', amount: 600000, category_id: catId('Ăn uống') });
check('Thành viên không ghi thẳng khoản chi từ ngưỡng trở lên', isError(r) && r.data?.hint === 'approval_required', r);
r = await api.insert(B.token, 'transactions', { ledger_id: fund.id, type: 'expense', amount: 100000, category_id: catId('Ăn uống'), note: 'Rau' });
check('Khoản chi dưới ngưỡng vẫn ghi thẳng', r.status === 201, r);
const smallTxB = rows(r)[0];
r = await api.insert(A.token, 'transactions', { ledger_id: fund.id, type: 'expense', amount: 900000, category_id: catId('Ăn uống'), note: 'Chủ quỹ chi' });
check('Chủ quỹ không cần duyệt', r.status === 201, r);
r = await api.insert(B.token, 'expense_requests', { ledger_id: fund.id, amount: 600000, category_id: catId('Ăn uống'), occurred_on: today,
  merchant_name: 'Siêu thị', items: [{ name: 'Gạo', quantity: 2, unit_price: 300000 }] });
const req1 = rows(r)[0];
check('Thành viên gửi yêu cầu duyệt chi', r.status === 201 && req1?.status === 'pending' && req1?.requested_by === B.id, r);
r = await api.insert(B.token, 'expense_requests', { ledger_id: aPersonal, amount: 600000, category_id: catId('Ăn uống'), occurred_on: today });
check('Không gửi yêu cầu vào sổ không phải thành viên', isError(r), r);
r = await api.select(C.token, `expense_requests?id=eq.${req1?.id}`);
check('Người ngoài quỹ không thấy yêu cầu', rows(r).length === 0, r);
r = await api.select(A.token, `notifications?kind=eq.approval_request&payload->>request_id=eq.${req1?.id}`);
check('Chủ quỹ nhận thông báo chờ duyệt', rows(r).length === 1, r);
check('Khoản chờ duyệt chưa trừ vào số dư quỹ', (await balanceOf(fund.id)) === fundBefore - 100000 - 900000, await balanceOf(fund.id));
r = await api.update(B.token, `expense_requests?id=eq.${req1?.id}`, { status: 'approved' });
check('Thành viên không tự đổi trạng thái yêu cầu', isError(r) || rows(r).length === 0, r);
r = await api.rpc(B.token, 'review_expense_request', { p_id: req1?.id, p_approve: true });
check('Thành viên không tự duyệt được', isError(r), r);
r = await api.rpc(A.token, 'review_expense_request', { p_id: req1?.id, p_approve: true, p_note: 'OK' });
check('Chủ quỹ duyệt → trạng thái approved, có giao dịch', r.data?.status === 'approved' && r.data?.transaction_id, r);
const approvedTx = rows(await api.select(A.token, `transactions?id=eq.${r.data?.transaction_id}&select=*,transaction_items(name,quantity,unit_price)`))[0];
check('Giao dịch được duyệt đứng tên người gửi, đủ món', approvedTx?.created_by === B.id && approvedTx?.amount === 600000 && approvedTx?.transaction_items?.length === 1, approvedTx);
check('Duyệt xong mới trừ vào số dư', (await balanceOf(fund.id)) === fundBefore - 100000 - 900000 - 600000, await balanceOf(fund.id));
r = await api.select(B.token, `notifications?kind=eq.approval_result&payload->>request_id=eq.${req1?.id}`);
check('Người gửi nhận kết quả duyệt', rows(r).length === 1 && /được duyệt/.test(rows(r)[0].title), r);
r = await api.rpc(A.token, 'review_expense_request', { p_id: req1?.id, p_approve: true });
check('Không duyệt lại yêu cầu đã xử lý', isError(r), r);
r = await api.insert(B.token, 'expense_requests', { ledger_id: fund.id, amount: 700000, category_id: catId('Ăn uống'), occurred_on: today });
const req2 = rows(r)[0];
r = await api.rpc(A.token, 'review_expense_request', { p_id: req2?.id, p_approve: false, p_note: 'Để tháng sau' });
check('Chủ quỹ từ chối → không có giao dịch', r.data?.status === 'rejected' && !r.data?.transaction_id, r);
r = await api.update(B.token, `transactions?id=eq.${smallTxB?.id}&version=eq.${smallTxB?.version}`, { amount: 950000 });
check('Thành viên không sửa khoản chi của mình lên quá ngưỡng', isError(r) && r.data?.hint === 'approval_required', r);
r = await api.update(B.token, `transactions?id=eq.${smallTxB?.id}&version=eq.${smallTxB?.version}`, { amount: 120000 });
check('Sửa trong ngưỡng vẫn được', rows(r)[0]?.amount === 120000, r);
await api.update(A.token, `ledgers?id=eq.${fund.id}`, { approval_threshold: null });

r = await api.rpc(B.token, 'create_invite', { p_ledger: fund.id });
check('Mặc định thành viên không tạo được mã mời', isError(r), r);
r = await api.update(A.token, `ledgers?id=eq.${fund.id}`, { members_can_invite: true });
r = await api.rpc(B.token, 'create_invite', { p_ledger: fund.id });
check('Chủ quỹ cho phép → thành viên tạo được mã mời', /^[A-Z0-9]{8}$/.test(r.data?.code ?? ''), r);
await api.update(A.token, `ledgers?id=eq.${fund.id}`, { members_can_invite: false });

r = await api.update(A.token, `profiles?id=eq.${A.id}`, { notify_email: 'khong-phai-email' });
check('Email nhận thông báo sai định dạng bị từ chối', isError(r), r);
r = await api.update(A.token, `profiles?id=eq.${A.id}`, { notify_email: `nhan-${run}@example.com` });
check('A đặt email nhận thông báo', rows(r)[0]?.notify_email === `nhan-${run}@example.com`, r);
r = await api.update(B.token, `profiles?id=eq.${A.id}`, { notify_email: 'b@example.com' });
check('B không đổi được email nhận của A', isError(r) || rows(r).length === 0, r);

r = await api.rpc(A.token, 'generate_weekly_digest', { p_week_start: today });
check('Người dùng không tự chạy được tóm tắt tuần', isError(r), r);
r = await api.rpc(env.serviceKey, 'generate_weekly_digest', { p_week_start: today });
check('Tóm tắt tuần tạo thông báo cho người có giao dịch trong tuần', typeof r.data === 'number' && r.data >= 1, r);
r = await api.select(A.token, 'notifications?kind=eq.weekly_digest');
check('A nhận tóm tắt tuần', rows(r).length === 1 && /^Tóm tắt tuần/.test(rows(r)[0].title), r);

// --- Ảnh đính kèm + Storage (NFR-6) ---
const attId = randomUUID();
const path = `${aPersonal}/${attId}.jpg`;
r = await api.insert(A.token, 'attachments', { id: attId, ledger_id: aPersonal, kind: 'receipt', storage_path: path });
check('A tạo bản ghi ảnh đính kèm', r.status === 201, r);
r = await api.insert(A.token, 'attachments', { ledger_id: aPersonal, kind: 'receipt', storage_path: `${aPersonal}/khac.jpg` });
check('Đường dẫn ảnh sai quy ước bị từ chối', isError(r), r);
const jpeg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 0x10, 0x4a, 0x46, 0x49, 0x46, 0, 1, 0xff, 0xd9]);
r = await api.request('POST', `/storage/v1/object/attachments/${path}`, { token: A.token, body: jpeg, headers: { 'Content-Type': 'image/jpeg' } });
check('A upload ảnh vào thư mục sổ của mình', r.status === 200, r);
r = await api.request('GET', `/storage/v1/object/authenticated/attachments/${path}`, { token: B.token });
check('B không tải được ảnh của A', isError(r), r.status);
r = await api.request('POST', `/storage/v1/object/attachments/${aPersonal}/${randomUUID()}.jpg`, { token: C.token, body: jpeg, headers: { 'Content-Type': 'image/jpeg' } });
check('C không upload được vào thư mục sổ của A', isError(r), r.status);
r = await api.request('POST', `/storage/v1/object/sign/attachments/${path}`, { token: A.token, body: { expiresIn: 300 } });
check('A lấy được signed URL', r.status === 200 && r.data?.signedURL, r);

// --- Thống kê (F4.1, F4.2) ---
r = await api.rpc(A.token, 'stats_by_category', { p_ledger: aPersonal, p_from: today, p_to: today, p_type: 'expense' });
check('stats_by_category: Đi lại 106.000 hôm nay', rows(r).find((x) => x.category_name === 'Đi lại')?.amount === 106000, r);
r = await api.rpc(A.token, 'stats_by_period', { p_ledger: aPersonal, p_granularity: 'day', p_from: today, p_to: today });
// 107.000 (Đi lại + giao dịch đầu bài) + 65.000 (Mua sắm của phần ngưỡng cảnh báo).
check('stats_by_period trả 1 mốc cho 1 ngày', rows(r).length === 1 && rows(r)[0].expense === 172000, r);

// --- Giá mẫu (F2.3) ---
r = await api.rpc(C.token, 'search_prices', { p_query: 'sua tuoi' });
check('Ai cũng tìm được giá mẫu (bỏ dấu vẫn khớp)', rows(r).length >= 3 && rows(r).every((x) => x.is_sample), r);
r = await api.rpc(C.token, 'prices_for_items', { p_items: ['trung', 'sua tuoi'] });
check('"trung" chỉ khớp Trứng, không khớp "tiệt trùng" ở cửa hàng không bán trứng',
  rows(r).filter((x) => x.item === 'trung').every((x) => /^Trứng/.test(x.product_name)) && rows(r).some((x) => x.item === 'trung'), rows(r).filter((x) => x.item === 'trung'));
r = await api.insert(A.token, 'stores', { name: 'Hack', is_sample: true });
check('Không tạo được cửa hàng mẫu giả', isError(r), r);

// --- Xoá tài khoản: giao dịch trong quỹ chung vẫn còn (F3.4 AC3) ---
r = await api.request('DELETE', `/auth/v1/admin/users/${B.id}`, { token: env.serviceKey, headers: { apikey: env.serviceKey } });
check('Xoá được tài khoản B', r.status === 200, r);
r = await api.select(A.token, `transactions?id=eq.${fundTxB.id}&select=id,amount,created_by`);
check('Khoản đóng góp của B vẫn còn trong quỹ, người tạo = null', rows(r)[0]?.amount === 2000000 && rows(r)[0]?.created_by === null, r);
r = await api.select(env.serviceKey, `ledgers?created_by=eq.${B.id}&kind=eq.personal`);
check('Sổ cá nhân của B bị xoá theo', rows(r).length === 0, r);

const failed = results.filter((x) => !x.ok);
console.log(`\n${results.length - failed.length}/${results.length} kiểm tra đạt`);
process.exit(failed.length ? 1 : 0);
