// Đưa backend lên Supabase thật bằng một lệnh (README "Đưa backend lên Supabase thật", PLAN P1.1, P9.4).
// Chạy lại được: bước nào đã xong thì lần sau làm lại cũng không hỏng gì.
//
// Trước khi chạy (người làm): có tài khoản supabase.com, đã `npx supabase login`, đã điền key thật vào
// supabase/functions/.env.production (lần chạy đầu script tự tạo file này rồi dừng lại để bạn điền).
//
//   node scripts/deploy-supabase.mjs [--ref <project-ref>] [--name qlct] [--region ap-southeast-1] [--org <org-id>]
//                                    [--app] [--seed-demo] [--dry-run]
//
//   --ref        dùng project đã có thay vì tạo mới
//   --app        ghi URL + anon key của project vào local.properties (giá trị cũ giữ lại dạng comment)
//   --seed-demo  nạp tài khoản demo; cần biến DEMO_PASSWORD (không dùng mật khẩu mặc định trên project thật)
//   --dry-run    chỉ in các bước, không gọi Supabase
import { spawnSync } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const ROOT = new URL('..', import.meta.url).pathname;
const ENV_PROD = join(ROOT, 'supabase/functions/.env.production');
const ENV_EXAMPLE = join(ROOT, 'supabase/functions/.env.example');
const STATE = join(ROOT, 'supabase/.deploy.local.json');
const LOCAL_PROPS = join(ROOT, 'local.properties');

const args = parseArgs(process.argv.slice(2));
const DRY = Boolean(args['dry-run']);
const state = existsSync(STATE) ? JSON.parse(readFileSync(STATE, 'utf8')) : {};

// ---------- 1. Secret cho Edge Function ----------
step('Kiểm tra supabase/functions/.env.production');
const env = loadEnvProduction();

// ---------- 2. Đăng nhập + project ----------
step('Kiểm tra đã đăng nhập Supabase CLI');
const projects = DRY ? [] : cliJson(['projects', 'list'], 'Chưa đăng nhập. Chạy `npx supabase login` rồi chạy lại script.');

let ref = args.ref ?? state.ref;
if (!ref) {
  const name = args.name ?? 'qlct';
  const existing = projects.find((p) => p.name === name);
  if (existing) {
    ref = projectRef(existing);
    console.log(`  Dùng project "${name}" đã có: ${ref}`);
  } else {
    ref = createProject(name);
  }
}
saveState({ ref });
if (!DRY) waitHealthy(ref);
const url = `https://${ref}.supabase.co`;
const cliEnv = state.dbPassword ? { SUPABASE_DB_PASSWORD: state.dbPassword } : {};

// ---------- 3. Schema + cấu hình ----------
step(`Liên kết repo với project ${ref}`);
cli(['link', '--project-ref', ref], cliEnv);

step('Đẩy migration (không kèm seed.sql — file đó có secret Vault của máy local)');
cli(['db', 'push', '--linked', '--yes'], cliEnv);

step('Đẩy cấu hình auth/API trong supabase/config.toml (tắt xác nhận email, mật khẩu tối thiểu 6 ký tự…)');
cli(['config', 'push', '--project-ref', ref, '--yes']);

step('Nạp cửa hàng + bảng giá mẫu');
cli(['db', 'query', '--linked', '-f', 'supabase/seed_sample_prices.sql']);

step('Tạo / cập nhật secret Vault project_url, internal_secret');
withTempFile('vault.sql', vaultSql({ project_url: url, internal_secret: env.INTERNAL_SECRET }), (file) =>
  cli(['db', 'query', '--linked', '-f', file]));

// ---------- 4. Edge Function ----------
step('Đặt secret cho Edge Function');
const secretLines = Object.entries(env)
  .filter(([k, v]) => v !== '' && !k.startsWith('SUPABASE_'))
  .map(([k, v]) => `${k}=${v}`);
console.log(`  ${secretLines.map((l) => l.split('=')[0]).join(', ')}`);
withTempFile('secrets.env', secretLines.join('\n') + '\n', (file) =>
  cli(['secrets', 'set', '--project-ref', ref, '--env-file', file]));

step('Deploy Edge Function');
cli(['functions', 'deploy', '--project-ref', ref, '--use-api']); // đóng gói trên server, không cần Docker

// ---------- 5. Key cho app ----------
step('Lấy API key');
const keys = DRY ? [] : cliJson(['projects', 'api-keys', '--project-ref', ref, '--reveal']);
const anonKey = pickKey(keys, 'anon', 'publishable');
const serviceKey = pickKey(keys, 'service_role', 'secret');

if (!DRY) {
  step('Kiểm tra nhanh');
  await smokeTest(url, anonKey);
}

if (args.app) {
  step('Ghi URL + anon key vào local.properties');
  if (!DRY) writeLocalProperties(url, anonKey);
}

if (args['seed-demo']) {
  step('Nạp dữ liệu demo');
  if (!process.env.DEMO_PASSWORD) fail('Đặt DEMO_PASSWORD=<mật khẩu riêng> khi dùng --seed-demo trên project thật.');
  run('node', ['scripts/seed-demo.mjs'], { SUPABASE_URL: url, SUPABASE_ANON_KEY: anonKey, SUPABASE_SERVICE_ROLE_KEY: serviceKey });
}

console.log(`
Xong. Project: https://supabase.com/dashboard/project/${ref}
  SUPABASE_URL=${url}
  SUPABASE_ANON_KEY=${DRY ? '<anon key>' : anonKey}
${args.app ? 'local.properties đã trỏ sang project thật — build lại app.' : 'Chạy lại với --app để ghi hai dòng trên vào local.properties, rồi build lại app.'}
Nhớ đặt budget limit trong OpenAI dashboard (PLAN R2).`);

// ====================================================================================

function loadEnvProduction() {
  if (!existsSync(ENV_PROD)) {
    const text = readFileSync(ENV_EXAMPLE, 'utf8')
      .replace(/^INTERNAL_SECRET=.*$/m, `INTERNAL_SECRET=${randomBytes(32).toString('hex')}`)
      .replace(/^AI_PROVIDER=.*$/m, 'AI_PROVIDER=openai')
      // Bản cloud gửi email thật qua Brevo khi điền BREVO_API_KEY + EMAIL_FROM; "log" chỉ dùng khi dev local.
      .replace(/^EMAIL_PROVIDER=.*$/m, 'EMAIL_PROVIDER=brevo');
    if (!DRY) writeFileSync(ENV_PROD, text, { mode: 0o600 });
    fail(`${DRY ? 'Sẽ tạo' : 'Đã tạo'} ${rel(ENV_PROD)} (INTERNAL_SECRET đã sinh sẵn). Điền OPENAI_API_KEY (và FCM / Brevo nếu có) rồi chạy lại.`);
  }
  const vars = parseEnv(readFileSync(ENV_PROD, 'utf8'));
  if (!vars.INTERNAL_SECRET || vars.INTERNAL_SECRET === 'local-dev-internal-secret') {
    vars.INTERNAL_SECRET = randomBytes(32).toString('hex');
    const text = readFileSync(ENV_PROD, 'utf8');
    const next = /^INTERNAL_SECRET=.*$/m.test(text)
      ? text.replace(/^INTERNAL_SECRET=.*$/m, `INTERNAL_SECRET=${vars.INTERNAL_SECRET}`)
      : `${text.trimEnd()}\nINTERNAL_SECRET=${vars.INTERNAL_SECRET}\n`;
    if (!DRY) writeFileSync(ENV_PROD, next, { mode: 0o600 });
    console.log('  Đã sinh INTERNAL_SECRET mới và ghi vào file.');
  }
  const provider = vars.AI_PROVIDER || 'openai';
  if (provider === 'openai' && !vars.OPENAI_API_KEY) fail(`Thiếu OPENAI_API_KEY trong ${rel(ENV_PROD)} (hoặc đặt AI_PROVIDER=fake để chạy không có AI thật).`);
  if (provider === 'openai' && (!vars.OPENAI_MODEL_VISION || !vars.OPENAI_MODEL_TEXT)) {
    fail(`Thiếu OPENAI_MODEL_VISION / OPENAI_MODEL_TEXT trong ${rel(ENV_PROD)} — code không đặt model mặc định (DESIGN D6); chọn theo spike PLAN P0.4.`);
  }
  if (provider === 'fake') console.log('  ⚠ AI_PROVIDER=fake: quét hoá đơn và nhận xét dùng AI giả.');
  if (!vars.FIREBASE_SERVICE_ACCOUNT) console.log('  ⚠ Chưa có FIREBASE_SERVICE_ACCOUNT: không gửi push, thông báo vẫn có trong app.');
  if (vars.EMAIL_PROVIDER === 'log') {
    console.log(`  ⚠ EMAIL_PROVIDER=log: email chỉ ghi vào log${vars.BREVO_API_KEY ? ' (đã có BREVO_API_KEY — đổi thành EMAIL_PROVIDER=brevo để gửi thật)' : ''}.`);
  } else if (!vars.BREVO_API_KEY || !vars.EMAIL_FROM) {
    console.log('  ⚠ Chưa có BREVO_API_KEY / EMAIL_FROM: không gửi email, thông báo vẫn có trong app.');
  }
  return vars;
}

function createProject(name) {
  let org = args.org;
  if (!org) {
    const orgs = DRY ? [{ id: '<org-id>' }] : cliJson(['orgs', 'list']);
    if (orgs.length !== 1) fail(`Tài khoản có ${orgs.length} organization, chọn một bằng --org: ${orgs.map((o) => `${o.id} (${o.name})`).join(', ')}`);
    org = orgs[0].id;
  }
  const dbPassword = randomBytes(18).toString('base64url');
  saveState({ dbPassword });
  state.dbPassword = dbPassword;
  const region = args.region ?? 'ap-southeast-1';
  step(`Tạo project "${name}" ở ${region} (mật khẩu database lưu trong ${rel(STATE)})`);
  cli(['projects', 'create', name, '--org-id', org, '--db-password', dbPassword, '--region', region]);
  if (DRY) return '<project-ref>';
  const created = cliJson(['projects', 'list']).find((p) => p.name === name);
  if (!created) fail(`Đã gọi tạo project "${name}" nhưng không thấy trong danh sách — xem dashboard.`);
  return projectRef(created);
}

function waitHealthy(ref) {
  for (let i = 0; i < 60; i++) {
    const p = cliJson(['projects', 'list']).find((x) => projectRef(x) === ref);
    if (!p) fail(`Không thấy project ${ref} trong tài khoản đang đăng nhập.`);
    if (p.status === 'ACTIVE_HEALTHY') return;
    if (p.status === 'INACTIVE' || p.status === 'PAUSED') fail(`Project ${ref} đang tạm dừng — mở dashboard bấm Restore rồi chạy lại.`);
    if (i === 0) process.stdout.write(`  Chờ project sẵn sàng (${p.status})`);
    process.stdout.write('.');
    sleep(10_000);
  }
  fail('Project chưa sẵn sàng sau 10 phút — xem dashboard rồi chạy lại.');
}

function vaultSql(secrets) {
  const q = (s) => `'${String(s).replaceAll("'", "''")}'`;
  return Object.entries(secrets).map(([name, value]) => `
do $$ begin
  if exists (select 1 from vault.secrets where name = ${q(name)}) then
    perform vault.update_secret((select id from vault.secrets where name = ${q(name)}), ${q(value)});
  else
    perform vault.create_secret(${q(value)}, ${q(name)});
  end if;
end $$;`).join('\n');
}

async function smokeTest(url, anonKey) {
  const rest = await fetch(`${url}/rest/v1/categories?select=id&limit=1`, { headers: { apikey: anonKey, Authorization: `Bearer ${anonKey}` } });
  console.log(`  REST /categories → ${rest.status} ${rest.ok ? '✓' : '✗'}`);
  const fn = await fetch(`${url}/functions/v1/monthly-insight`, { method: 'POST', headers: { apikey: anonKey, 'Content-Type': 'application/json' }, body: '{}' });
  console.log(`  Edge Function monthly-insight (không đăng nhập) → ${fn.status} ${fn.status === 401 ? '✓' : '(mong đợi 401)'}`);
  if (!rest.ok) fail('REST chưa trả lời đúng — xem log trên dashboard.');
}

function writeLocalProperties(url, anonKey) {
  const lines = existsSync(LOCAL_PROPS) ? readFileSync(LOCAL_PROPS, 'utf8').split('\n') : [];
  const out = [];
  for (const line of lines) {
    if (/^SUPABASE_(URL|ANON_KEY)=/.test(line)) out.push(`# local: ${line}`);
    else out.push(line);
  }
  while (out.length && out.at(-1) === '') out.pop();
  out.push(`SUPABASE_URL=${url}`, `SUPABASE_ANON_KEY=${anonKey}`, '');
  writeFileSync(LOCAL_PROPS, out.join('\n'));
}

// ---------- tiện ích ----------

function cli(cliArgs, extraEnv = {}) {
  run('npx', ['--no-install', 'supabase', ...cliArgs], extraEnv);
}

function cliJson(cliArgs, failMessage) {
  const r = spawnSync('npx', ['--no-install', 'supabase', ...cliArgs, '-o', 'json'], { cwd: ROOT, encoding: 'utf8' });
  if (r.status !== 0) fail(failMessage ?? `supabase ${cliArgs.join(' ')} lỗi:\n${r.stderr || r.stdout}`);
  return JSON.parse(r.stdout);
}

function run(cmd, cmdArgs, extraEnv = {}) {
  const shown = cmdArgs.map((a) => (a === state.dbPassword ? '***' : a)).join(' ');
  console.log(`  $ ${cmd} ${shown}`);
  if (DRY) return;
  const r = spawnSync(cmd, cmdArgs, { cwd: ROOT, stdio: 'inherit', env: { ...process.env, ...extraEnv } });
  if (r.status !== 0) fail(`Lệnh trên lỗi (mã ${r.status}). Sửa rồi chạy lại script — các bước đã xong làm lại không sao.`);
}

function withTempFile(name, content, fn) {
  const dir = mkdtempSync(join(tmpdir(), 'qlct-deploy-'));
  const file = join(dir, name);
  try {
    writeFileSync(file, content, { mode: 0o600 });
    fn(file);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}

function pickKey(keys, legacyName, type) {
  if (DRY) return `<${legacyName} key>`;
  const k = keys.find((x) => x.name === legacyName) ?? keys.find((x) => x.type === type);
  if (!k?.api_key) fail(`Không lấy được ${legacyName} key từ \`supabase projects api-keys\`.`);
  return k.api_key;
}

function projectRef(p) {
  return p.ref ?? p.id;
}

function saveState(patch) {
  Object.assign(state, patch);
  if (!DRY) writeFileSync(STATE, JSON.stringify(state, null, 2) + '\n', { mode: 0o600 });
}

function parseEnv(text) {
  const out = {};
  for (const line of text.split('\n')) {
    const m = line.match(/^\s*([A-Z0-9_]+)\s*=\s*(.*)$/);
    if (m) out[m[1]] = m[2].trim().replace(/^(['"])(.*)\1$/, '$2');
  }
  return out;
}

function parseArgs(argv) {
  const out = {};
  for (let i = 0; i < argv.length; i++) {
    const m = argv[i].match(/^--([a-z-]+)(?:=(.*))?$/);
    if (!m) fail(`Không hiểu tham số: ${argv[i]}`);
    const flag = ['app', 'seed-demo', 'dry-run'].includes(m[1]);
    out[m[1]] = flag ? true : (m[2] ?? argv[++i]);
  }
  return out;
}

function step(title) {
  console.log(`\n▸ ${title}`);
}

function fail(message) {
  console.error(`\n✗ ${message}`);
  process.exit(1);
}

function sleep(ms) {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
}

function rel(p) {
  return p.replace(ROOT, '');
}
