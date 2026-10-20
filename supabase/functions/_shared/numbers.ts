// Kiểm số trong nhận xét AI — DESIGN 6.4 bước 5, REQUIREMENTS F4.4 AC2.
// Mọi con số AI viết ra phải khớp một giá trị có trong số liệu thống kê đã gửi cho nó.

export interface NumberMention {
  raw: string;
  value: number;
  kind: 'money' | 'percent' | 'plain';
  /** Sai số chấp nhận được khi AI làm tròn ("1,8 triệu" cho 1.834.000). */
  tolerance: number;
}

const UNIT: Record<string, number> = {
  'tỷ': 1e9, 'ty': 1e9,
  'triệu': 1e6, 'trieu': 1e6, 'tr': 1e6,
  'nghìn': 1e3, 'nghin': 1e3, 'ngàn': 1e3, 'ngan': 1e3, 'k': 1e3,
};

/** Đọc số kiểu Việt Nam: "1.800.000", "1,8", "35". Trả NaN nếu không đọc được. */
function parseVietnameseNumber(s: string): number {
  if (/^\d{1,3}(\.\d{3})+$/.test(s)) return Number(s.replace(/\./g, ''));
  if (/^\d+(,\d+)?$/.test(s)) return Number(s.replace(',', '.'));
  if (/^\d+(\.\d+)?$/.test(s)) return Number(s);
  return Number.NaN;
}

export function extractNumbers(text: string): NumberMention[] {
  const out: NumberMention[] = [];
  const re = /(\d[\d.,]*)\s*(tỷ|ty|triệu|trieu|tr|nghìn|nghin|ngàn|ngan|k|%|đ|vnd|vnđ|đồng)?(?![\p{L}\d])/giu;
  for (const m of text.matchAll(re)) {
    const numStr = m[1].replace(/[.,]$/, '');
    const unit = (m[2] ?? '').toLowerCase();
    const base = parseVietnameseNumber(numStr);
    if (Number.isNaN(base)) continue;

    // Bỏ qua tháng/năm ("11/2026"), ngày ("12/11") và số đếm nhỏ ("3 tháng", "2 giao dịch").
    const before = text.slice(Math.max(0, (m.index ?? 0) - 1), m.index ?? 0);
    const after = text.slice((m.index ?? 0) + m[0].length, (m.index ?? 0) + m[0].length + 1);
    if (before === '/' || after === '/') continue;

    if (unit === '%') {
      out.push({ raw: m[0], value: base, kind: 'percent', tolerance: 1 });
    } else if (UNIT[unit]) {
      const decimals = (numStr.split(/[,.]/)[1] ?? '').length;
      // "1,8 triệu" → làm tròn tới 100.000 → chấp nhận lệch nửa đơn vị làm tròn, tối thiểu 5%.
      const step = UNIT[unit] / 10 ** decimals;
      const value = base * UNIT[unit];
      out.push({ raw: m[0], value, kind: 'money', tolerance: Math.max(step / 2, value * 0.05) });
    } else if (unit) {
      out.push({ raw: m[0], value: base, kind: 'money', tolerance: 500 });
    } else {
      if (base < 100 || (base >= 1900 && base <= 2100 && Number.isInteger(base))) continue;
      out.push({ raw: m[0], value: base, kind: 'plain', tolerance: base >= 1000 ? 500 : 0.5 });
    }
  }
  return out;
}

/** Mọi giá trị số trong object thống kê (đệ quy). */
export function collectNumbers(value: unknown, acc: number[] = []): number[] {
  if (typeof value === 'number' && Number.isFinite(value)) {
    acc.push(value, Math.abs(value));
  } else if (Array.isArray(value)) {
    for (const v of value) collectNumbers(v, acc);
  } else if (value && typeof value === 'object') {
    for (const v of Object.values(value)) collectNumbers(v, acc);
  }
  return acc;
}

/** Các con số trong `text` không khớp giá trị nào trong `stats`. Rỗng = đạt. */
export function findUnsupportedNumbers(text: string, stats: unknown): NumberMention[] {
  const allowed = collectNumbers(stats);
  return extractNumbers(text).filter((n) => !allowed.some((v) => Math.abs(v - n.value) <= n.tolerance));
}
