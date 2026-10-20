// Spike đọc hóa đơn — PLAN P0.3, P0.4. So độ chính xác + thời gian + chi phí giữa các model OpenAI trên ảnh thật,
// dùng ĐÚNG prompt và JSON schema của Edge Function (supabase/functions/_shared/ai.ts) để kết quả đại diện.
//
// Chuẩn bị:
//   1. Đặt ảnh đã che số tài khoản vào spike/ocr/images/ (thư mục này bị .gitignore).
//   2. Ghi đáp án vào spike/ocr/labels.json (xem labels.example.json).
//   3. OPENAI_API_KEY=... MODELS=model-nho,model-lon npm run spike:ocr
//
// Kết quả: spike/ocr/results/<thời điểm>.md — bảng để chép vào báo cáo và chọn OPENAI_MODEL_VISION.
import { readFileSync, readdirSync, writeFileSync, mkdirSync, existsSync } from 'node:fs';
import { join, extname, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const key = process.env.OPENAI_API_KEY;
// Endpoint tương thích OpenAI khác (router, Gemini…) — giống OPENAI_BASE_URL của Edge Function.
const baseUrl = (process.env.OPENAI_BASE_URL || 'https://api.openai.com/v1').replace(/\/+$/, '');
const models = (process.env.MODELS ?? '').split(',').map((m) => m.trim()).filter(Boolean);
// Giá USD / 1 triệu token (input, output) của từng model — lấy từ trang giá OpenAI lúc chạy, ví dụ:
//   PRICES='{"model-nho":[0.15,0.6],"model-lon":[2.5,10]}'
const prices = JSON.parse(process.env.PRICES ?? '{}');
const today = process.env.TODAY ?? new Date(Date.now() + 7 * 3600e3).toISOString().slice(0, 10);

if (!key || models.length === 0) {
  console.error('Cần OPENAI_API_KEY và MODELS (phân tách bằng dấu phẩy).');
  process.exit(1);
}

const labelsPath = join(here, 'labels.json');
if (!existsSync(labelsPath)) {
  console.error('Thiếu spike/ocr/labels.json — copy từ labels.example.json rồi điền đáp án.');
  process.exit(1);
}
const labels = JSON.parse(readFileSync(labelsPath, 'utf8'));
const imageDir = join(here, 'images');
const images = readdirSync(imageDir).filter((f) => ['.jpg', '.jpeg', '.png'].includes(extname(f).toLowerCase()));

// Dùng lại prompt + schema của Edge Function qua Deno sẽ phức tạp; sao chép tối thiểu ở đây và giữ đồng bộ tay.
const CATEGORY_NAMES = ['Ăn uống', 'Mua sắm', 'Đi lại', 'Sinh hoạt', 'Nhà ở', 'Sức khỏe', 'Học tập', 'Giải trí', 'Hiếu hỉ', 'Khác'];
const { receiptPrompt, receiptSchema, withSchema } = await import('../../supabase/functions/_shared/ai_prompts.mjs');

async function extract(model, file, kind) {
  const b64 = readFileSync(join(imageDir, file)).toString('base64');
  const mime = extname(file).toLowerCase() === '.png' ? 'image/png' : 'image/jpeg';
  const started = Date.now();
  const res = await fetch(`${baseUrl}/chat/completions`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${key}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({
      model,
      messages: [
        { role: 'system', content: withSchema(receiptPrompt(kind, today), receiptSchema(CATEGORY_NAMES)) },
        { role: 'user', content: [{ type: 'text', text: 'Đọc ảnh này.' }, { type: 'image_url', image_url: { url: `data:${mime};base64,${b64}`, detail: 'high' } }] },
      ],
      response_format: { type: 'json_schema', json_schema: { name: 'receipt_extraction', strict: true, schema: receiptSchema(CATEGORY_NAMES) } },
    }),
  });
  const ms = Date.now() - started;
  const body = await res.json();
  if (!res.ok) return { error: body.error?.message ?? res.status, ms };
  const usage = body.usage ?? {};
  const [pin, pout] = prices[model] ?? [0, 0];
  const cost = ((usage.prompt_tokens ?? 0) * pin + (usage.completion_tokens ?? 0) * pout) / 1e6;
  return { data: JSON.parse(body.choices[0].message.content), ms, cost };
}

const norm = (s) => (s ?? '').normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/đ/gi, 'd').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();

const rows = [];
for (const model of models) {
  const stat = { model, n: 0, amount: 0, date: 0, merchant: 0, ms: [], cost: 0, errors: 0 };
  for (const file of images) {
    const label = labels[file];
    if (!label) continue;
    stat.n++;
    const r = await extract(model, file, label.kind ?? null);
    if (r.error) {
      stat.errors++;
      console.log(`${model} ${file}: LỖI ${r.error}`);
      continue;
    }
    stat.ms.push(r.ms);
    stat.cost += r.cost;
    const ok = {
      amount: r.data.amount === label.amount,
      date: r.data.occurred_on === label.occurred_on,
      merchant: !label.merchant || norm(r.data.merchant_name ?? r.data.counterparty).includes(norm(label.merchant)),
    };
    for (const k of Object.keys(ok)) if (ok[k]) stat[k]++;
    console.log(`${model} ${file}: số tiền ${ok.amount ? '✓' : `✗ (${r.data.amount})`} · ngày ${ok.date ? '✓' : `✗ (${r.data.occurred_on})`} · ${r.ms} ms`);
  }
  rows.push(stat);
}

const pct = (a, n) => (n ? `${Math.round((a / n) * 100)}%` : '—');
const p90 = (arr) => (arr.length ? [...arr].sort((a, b) => a - b)[Math.min(arr.length - 1, Math.floor(arr.length * 0.9))] : 0);
const lines = [
  `# Kết quả spike đọc hóa đơn — ${today}`,
  '',
  `${images.length} ảnh. Cổng (REQUIREMENTS F1.2 AC8): số tiền ≥ 90%, ngày ≥ 85%.`,
  '',
  '| Model | Ảnh | Số tiền đúng | Ngày đúng | Cửa hàng / người nhận | p90 thời gian | Chi phí / ảnh (USD) | Lỗi |',
  '|---|---|---|---|---|---|---|---|',
  ...rows.map((s) => `| ${s.model} | ${s.n} | ${pct(s.amount, s.n)} | ${pct(s.date, s.n)} | ${pct(s.merchant, s.n)} | ${p90(s.ms)} ms | ${s.n ? (s.cost / s.n).toFixed(5) : '—'} | ${s.errors} |`),
];
mkdirSync(join(here, 'results'), { recursive: true });
const out = join(here, 'results', `${new Date().toISOString().replace(/[:.]/g, '-')}.md`);
writeFileSync(out, lines.join('\n') + '\n');
console.log(`\n${lines.join('\n')}\n\nĐã ghi ${out}`);
