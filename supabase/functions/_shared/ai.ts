// Mọi lời gọi AI đi qua module này — DESIGN D6. Edge Function không gọi OpenAI trực tiếp, để test được
// bằng bản giả (AI_PROVIDER=fake) mà không tốn tiền và không cần mạng.
//
// Secret:
//   OPENAI_API_KEY        key OpenAI
//   OPENAI_MODEL_VISION   model đọc ảnh (chọn theo spike — PLAN P0.4)
//   OPENAI_MODEL_TEXT     model viết nhận xét
//   OPENAI_BASE_URL       endpoint tương thích OpenAI (mặc định https://api.openai.com/v1), ví dụ router / Gemini
//   AI_PROVIDER           "openai" (mặc định) | "fake"
import type { RawExtraction, ReceiptKind } from './receipt.ts';

export interface InsightResult {
  content: string;
  suggestions: { category_name: string; suggested_budget: number; reason: string }[];
}

export interface AiClient {
  provider: string;
  model(kind: 'vision' | 'text'): string;
  extractReceipt(imageBase64: string, kindHint: ReceiptKind | null, categoryNames: string[], today: string): Promise<RawExtraction>;
  writeInsight(stats: unknown, categoryNames: string[], feedback?: string): Promise<InsightResult>;
}

/**
 * Lỗi khi gọi AI. status: 422 = AI không đọc được (JSON hỏng, model từ chối) → app chuyển sang nhập tay;
 * 503 = nhà cung cấp hết hạn mức; 502 = lỗi mạng / lỗi phía OpenAI. retryable = đáng thử lại một lần.
 */
export class AiError extends Error {
  constructor(message: string, readonly status = 502, readonly retryable = false) {
    super(message);
  }
}

// Prompt + schema dùng chung với spike/ocr/run.mjs.
export { insightPrompt, insightSchema, receiptPrompt, receiptSchema } from './ai_prompts.mjs';
import { insightPrompt, insightSchema, missingKeys, receiptPrompt, receiptSchema, withSchema } from './ai_prompts.mjs';

// ---------------------------------------------------------------------------
// OpenAI
// ---------------------------------------------------------------------------

export const DEFAULT_BASE_URL = 'https://api.openai.com/v1';

export class OpenAiClient implements AiClient {
  provider = 'openai';

  constructor(
    private readonly apiKey: string,
    private readonly visionModel: string,
    private readonly textModel: string,
    private readonly fetchImpl: typeof fetch = fetch,
    private readonly baseUrl = DEFAULT_BASE_URL,
  ) {}

  model(kind: 'vision' | 'text') {
    return kind === 'vision' ? this.visionModel : this.textModel;
  }

  private async chat(model: string, messages: { role: string; content: unknown }[], schemaName: string, schema: { required?: string[] }): Promise<unknown> {
    const sent = messages.map((m) => (m.role === 'system' ? { ...m, content: withSchema(m.content as string, schema) } : m));
    // JSON hỏng hoặc lỗi tạm thời → thử lại 1 lần (DESIGN 6.1).
    let lastError: unknown;
    for (let attempt = 0; attempt < 2; attempt++) {
      try {
        const res = await this.fetchImpl(`${this.baseUrl.replace(/\/+$/, '')}/chat/completions`, {
          method: 'POST',
          headers: { Authorization: `Bearer ${this.apiKey}`, 'Content-Type': 'application/json' },
          body: JSON.stringify({
            model,
            messages: sent,
            response_format: { type: 'json_schema', json_schema: { name: schemaName, strict: true, schema } },
          }),
          signal: AbortSignal.timeout(45_000),
        });
        if (res.status === 429) throw new AiError('OpenAI đang giới hạn lượt gọi hoặc hết số dư', 503);
        if (!res.ok) throw new AiError(`OpenAI trả lỗi ${res.status}: ${(await res.text()).slice(0, 300)}`, 502, res.status >= 500);
        const body = await res.json();
        if (body.choices?.[0]?.message?.refusal) throw new AiError('Model từ chối xử lý ảnh này', 422);
        let parsed: unknown;
        try {
          parsed = JSON.parse(body.choices?.[0]?.message?.content);
        } catch {
          // JSON hỏng: thử lại; hỏng lần nữa thì coi như AI không đọc được ảnh (DESIGN 6.1 → 422).
          throw new AiError('Phản hồi AI không phải JSON hợp lệ', 422, true);
        }
        // Endpoint bỏ qua response_format thì model có thể đặt tên khoá khác — xử lý như JSON hỏng.
        const missing = missingKeys(parsed, schema);
        if (missing.length > 0) throw new AiError(`Phản hồi AI thiếu trường: ${missing.join(', ')}`, 422, true);
        return parsed;
      } catch (e) {
        lastError = e;
        if (e instanceof AiError && !e.retryable) break;
      }
    }
    throw lastError instanceof AiError ? lastError : new AiError(`Không gọi được dịch vụ AI: ${lastError}`, 502);
  }

  async extractReceipt(imageBase64: string, kindHint: ReceiptKind | null, categoryNames: string[], today: string) {
    return await this.chat(
      this.visionModel,
      [
        { role: 'system', content: receiptPrompt(kindHint, today) },
        {
          role: 'user',
          content: [
            { type: 'text', text: 'Đọc ảnh này.' },
            { type: 'image_url', image_url: { url: `data:image/jpeg;base64,${imageBase64}`, detail: 'high' } },
          ],
        },
      ],
      'receipt_extraction',
      receiptSchema(categoryNames),
    ) as RawExtraction;
  }

  async writeInsight(stats: unknown, categoryNames: string[], feedback?: string) {
    return await this.chat(
      this.textModel,
      [
        { role: 'system', content: insightPrompt(feedback) },
        { role: 'user', content: JSON.stringify(stats) },
      ],
      'monthly_insight',
      insightSchema(categoryNames),
    ) as InsightResult;
  }
}

// ---------------------------------------------------------------------------
// Bản giả: dùng khi dev local / test, trả kết quả cố định.
// ---------------------------------------------------------------------------

export class FakeAiClient implements AiClient {
  provider = 'fake';
  constructor(
    private readonly extraction?: Partial<RawExtraction>,
    private readonly insight?: (stats: any, feedback?: string) => InsightResult,
  ) {}

  model() {
    return 'fake';
  }

  extractReceipt(image: string, kindHint: ReceiptKind | null, _names: string[], today: string): Promise<RawExtraction> {
    // Ảnh test có chứa chữ "UNREADABLE" → giả lập ảnh mờ không đọc được (kiểm nhánh 422).
    if (atob(image).includes('UNREADABLE')) {
      return Promise.resolve({
        readable: false, kind: kindHint ?? 'receipt', amount: null, occurred_on: null, occurred_time: null, merchant_name: null,
        counterparty: null, account_number: null, note: null, category: null, items: [], uncertain_fields: [],
      });
    }
    const kind = kindHint ?? 'receipt';
    const base: RawExtraction = kind === 'receipt'
      ? {
        readable: true, kind, amount: 152000, occurred_on: today, occurred_time: '18:42',
        merchant_name: 'Siêu thị Mi Mi Xuân Thủy', counterparty: null, account_number: null, note: null,
        category: 'Mua sắm', uncertain_fields: ['occurred_time'],
        items: [
          { name: 'Sữa tươi tiệt trùng 1L', quantity: 2, unit_price: 32000 },
          { name: 'Trứng gà vỉ 10 quả', quantity: 1, unit_price: 35000 },
          { name: 'Bánh mì sandwich', quantity: 1, unit_price: 25000 },
          { name: 'Nước suối 500ml', quantity: 4, unit_price: 7000 },
        ],
      }
      : {
        readable: true, kind, amount: 2500000, occurred_on: today, occurred_time: '09:15',
        merchant_name: null, counterparty: 'NGUYEN VAN A', account_number: '0123456789123', note: 'Tien nha thang 11 STK 0123456789123',
        category: 'Nhà ở', uncertain_fields: [], items: [],
      };
    return Promise.resolve({ ...base, ...this.extraction });
  }

  writeInsight(stats: any, _names: string[], feedback?: string): Promise<InsightResult> {
    if (this.insight) return Promise.resolve(this.insight(stats, feedback));
    const top = (stats?.categories ?? [])[0];
    return Promise.resolve({
      content: top
        ? `Tháng ${stats.month} bạn chi ${fmt(stats.expense)}, nhiều nhất cho ${top.name} (${fmt(top.amount)}).`
        : `Tháng ${stats?.month} bạn chi ${fmt(stats?.expense ?? 0)}.`,
      suggestions: top ? [{ category_name: top.name, suggested_budget: Math.round(top.amount * 0.9 / 1000) * 1000, reason: 'Giảm 10% so với tháng này' }] : [],
    });
  }
}

export function fmt(amount: number): string {
  return `${Math.round(amount).toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.')} đ`;
}

export function createAiClient(env: { get(name: string): string | undefined } = Deno.env): AiClient {
  const provider = env.get('AI_PROVIDER') ?? 'openai';
  if (provider === 'fake') return new FakeAiClient();
  const key = env.get('OPENAI_API_KEY');
  if (!key) throw new AiError('Chưa cấu hình OPENAI_API_KEY', 500);
  // Không đặt model mặc định trong code: tên model OpenAI đổi theo thời gian, chọn bằng spike (PLAN P0.4).
  const vision = env.get('OPENAI_MODEL_VISION');
  if (!vision) throw new AiError('Chưa cấu hình OPENAI_MODEL_VISION', 500);
  return new OpenAiClient(key, vision, env.get('OPENAI_MODEL_TEXT') || vision, fetch, env.get('OPENAI_BASE_URL') || DEFAULT_BASE_URL);
}
