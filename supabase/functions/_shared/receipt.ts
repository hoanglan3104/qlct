// Kiểm tra kết quả AI đọc ảnh trước khi trả cho app — DESIGN 6.1, REQUIREMENTS F1.2.
// Hàm thuần, không gọi mạng, để test được bằng `deno test`.

export type ReceiptKind = 'receipt' | 'transfer_slip';

/** Kết quả thô từ LLM, đúng JSON schema trong ai.ts. */
export interface RawExtraction {
  readable: boolean;
  kind: ReceiptKind;
  transaction_type?: 'expense' | 'income';
  amount: number | null;
  occurred_on: string | null;
  occurred_time: string | null;
  merchant_name: string | null;
  address?: string | null;
  counterparty: string | null;
  account_number: string | null;
  note: string | null;
  category: string | null;
  items: { name: string; quantity: number; unit_price: number }[];
  uncertain_fields: string[];
}

export interface DraftItem {
  name: string;
  quantity: number;
  unitPrice: number;
}

/** Bản nháp giao dịch trả về app — contract ở DESIGN 5.3. */
export interface Draft {
  type?: 'expense' | 'income';
  amount: number | null;
  occurredOn: string | null;
  occurredAt: string | null;
  merchantName: string | null;
  address: string | null;
  counterparty: string | null;
  accountLast4: string | null;
  note: string | null;
  suggestedCategoryId: string | null;
  items: DraftItem[];
}

export const DRAFT_FIELDS = ['amount', 'occurredOn', 'occurredAt', 'merchantName', 'counterparty', 'note', 'items'] as const;

const RAW_TO_DRAFT_FIELD: Record<string, string> = {
  amount: 'amount',
  occurred_on: 'occurredOn',
  occurred_time: 'occurredAt',
  merchant_name: 'merchantName',
  counterparty: 'counterparty',
  note: 'note',
  items: 'items',
  category: 'suggestedCategoryId',
};

/** Thay mọi dãy ≥ 6 chữ số (số tài khoản, số thẻ) bằng `••••` + 4 số cuối (F1.2 AC4). */
export function maskAccountNumbers(text: string | null): string | null {
  if (text == null) return null;
  return text.replace(/\d[\d\s.-]{4,}\d/g, (match) => {
    const digits = match.replace(/\D/g, '');
    return digits.length >= 6 ? `••••${digits.slice(-4)}` : match;
  });
}

export function last4(accountNumber: string | null): string | null {
  const digits = (accountNumber ?? '').replace(/\D/g, '');
  return digits.length >= 4 ? digits.slice(-4) : null;
}

function cleanText(value: string | null, max: number): string | null {
  const s = (value ?? '').replace(/\s+/g, ' ').trim();
  return s ? s.slice(0, max) : null;
}

function isIsoDate(s: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(s)) return false;
  const d = new Date(`${s}T00:00:00Z`);
  return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === s;
}

function daysBetween(a: string, b: string): number {
  return Math.round((Date.parse(`${a}T00:00:00Z`) - Date.parse(`${b}T00:00:00Z`)) / 86400e3);
}

/**
 * @param today ngày hiện tại giờ Việt Nam, dạng YYYY-MM-DD
 * @returns bản nháp đã làm sạch và danh sách trường app cần làm nổi để người dùng kiểm (F1.2 AC5)
 */
export function validateExtraction(raw: RawExtraction, today: string): { draft: Draft; lowConfidence: string[] } {
  const low = new Set<string>();
  for (const f of raw.uncertain_fields ?? []) {
    const mapped = RAW_TO_DRAFT_FIELD[f];
    if (mapped) low.add(mapped);
  }

  let amount: number | null = Number.isFinite(raw.amount) ? Math.round(raw.amount as number) : null;
  if (amount == null || amount <= 0) {
    amount = null;
    low.add('amount');
  }

  const items: DraftItem[] = (raw.items ?? [])
    .map((it) => ({
      name: cleanText(it.name, 200) ?? '',
      quantity: Number.isFinite(it.quantity) && it.quantity > 0 ? Math.round(it.quantity * 1000) / 1000 : 1,
      unitPrice: Number.isFinite(it.unit_price) && it.unit_price >= 0 ? Math.round(it.unit_price) : -1,
    }))
    .filter((it) => it.name && it.unitPrice >= 0);

  if (amount != null && items.length > 0) {
    const sum = items.reduce((s, it) => s + it.quantity * it.unitPrice, 0);
    if (Math.abs(sum - amount) / amount > 0.05) low.add('amount');
  }

  let occurredOn: string | null = raw.occurred_on && isIsoDate(raw.occurred_on) ? raw.occurred_on : null;
  if (!occurredOn) {
    low.add('occurredOn');
  } else {
    const diff = daysBetween(occurredOn, today);
    if (diff > 0 || diff < -366) low.add('occurredOn');
  }

  let occurredAt: string | null = null;
  if (occurredOn && raw.occurred_time && /^([01]\d|2[0-3]):[0-5]\d$/.test(raw.occurred_time)) {
    occurredAt = `${occurredOn}T${raw.occurred_time}:00+07:00`;
  }

  const type: 'expense' | 'income' = raw.transaction_type === 'income' ? 'income' : 'expense';
  const draft: Draft = {
    type,
    amount,
    occurredOn,
    occurredAt,
    merchantName: cleanText(raw.merchant_name, 200),
    address: cleanText(raw.address ?? null, 300),
    counterparty: maskAccountNumbers(cleanText(raw.counterparty, 200)),
    accountLast4: raw.kind === 'transfer_slip' ? last4(raw.account_number) : null,
    note: maskAccountNumbers(cleanText(raw.note, 500)),
    suggestedCategoryId: null,
    items: raw.kind === 'receipt' ? items : [],
  };
  if (raw.kind === 'transfer_slip' && !draft.counterparty) low.add('counterparty');
  if (raw.kind === 'receipt' && !draft.merchantName) low.add('merchantName');

  return { draft, lowConfidence: [...low] };
}
