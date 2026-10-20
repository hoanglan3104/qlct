// Logic nhận xét AI tách khỏi HTTP để test được — DESIGN 6.4.
import { fmt, type AiClient, type InsightResult } from './ai.ts';
import { findUnsupportedNumbers } from './numbers.ts';

export const MIN_TX_FOR_INSIGHT = 10;

/** Hash ổn định của số liệu: key sắp xếp, để cache không bị lệch vì thứ tự field (F4.4 AC3). */
export async function statsHash(stats: unknown): Promise<string> {
  const stable = (v: unknown): unknown =>
    Array.isArray(v) ? v.map(stable)
    : v && typeof v === 'object' ? Object.fromEntries(Object.keys(v as object).sort().map((k) => [k, stable((v as any)[k])]))
    : v;
  const bytes = new TextEncoder().encode(JSON.stringify(stable(stats)));
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/** Văn bản dựng thẳng từ số liệu — dùng khi AI viết sai số hai lần (DESIGN 6.4 bước 5). */
export function templateInsight(stats: any): InsightResult {
  const parts: string[] = [`Tháng ${stats.month} bạn đã chi ${fmt(stats.expense)} và thu ${fmt(stats.income)}.`];
  if (stats.expense_change_pct != null) {
    parts.push(stats.expense_change_pct >= 0
      ? `Chi tiêu tăng ${stats.expense_change_pct}% so với tháng ${stats.prev_month}.`
      : `Chi tiêu giảm ${Math.abs(stats.expense_change_pct)}% so với tháng ${stats.prev_month}.`);
  }
  const cats = [...(stats.categories ?? [])].filter((c: any) => c.prev_amount > 0 || c.amount > 0);
  const up = cats.sort((a: any, b: any) => b.diff - a.diff)[0];
  if (up && up.diff > 0) parts.push(`${up.name} tăng nhiều nhất, từ ${fmt(up.prev_amount)} lên ${fmt(up.amount)}.`);
  const anomaly = (stats.anomalies ?? [])[0];
  if (anomaly) parts.push(`Khoản ${fmt(anomaly.amount)} cho ${anomaly.category} ngày ${anomaly.date} cao hơn hẳn mức thường chi (${fmt(anomaly.usual)}).`);
  const total = (stats.forecast ?? []).find((f: any) => f.category_id == null);
  if (total) parts.push(`Dự báo tháng tới bạn sẽ chi khoảng ${fmt(total.mid)} (từ ${fmt(total.low)} đến ${fmt(total.high)}).`);

  const top = (stats.categories ?? []).filter((c: any) => c.amount > 0).sort((a: any, b: any) => b.amount - a.amount)[0];
  return {
    content: parts.join(' '),
    suggestions: top ? [{ category_name: top.name, suggested_budget: Math.round((top.amount * 0.9) / 10000) * 10000, reason: 'Thử giảm 10% so với tháng này' }] : [],
  };
}

/** Chỉ giữ đề xuất hợp lệ: danh mục có trong số liệu, ngân sách > 0 (F2.2 AC1). */
export function sanitizeSuggestions(result: InsightResult, stats: any) {
  const byName = new Map((stats.categories ?? []).map((c: any) => [c.name, c]));
  return (result.suggestions ?? [])
    .filter((s) => byName.has(s.category_name) && Number.isInteger(s.suggested_budget) && s.suggested_budget > 0)
    .slice(0, 3)
    .map((s) => ({ category_id: (byName.get(s.category_name) as any).category_id, category_name: s.category_name, suggested_budget: s.suggested_budget, reason: s.reason }));
}

/** Gọi AI, kiểm số, thử lại 1 lần, cuối cùng dùng văn bản mẫu. */
export async function buildInsight(ai: AiClient, stats: any): Promise<{ content: string; suggestions: ReturnType<typeof sanitizeSuggestions>; source: 'ai' | 'template' }> {
  const names = (stats.categories ?? []).map((c: any) => c.name);
  let feedback: string | undefined;
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      const result = await ai.writeInsight(stats, names, feedback);
      const bad = findUnsupportedNumbers(result.content ?? '', stats);
      const words = (result.content ?? '').trim().split(/\s+/).length;
      if (bad.length === 0 && words <= 170 && result.content.trim()) {
        return { content: result.content.trim(), suggestions: sanitizeSuggestions(result, stats), source: 'ai' };
      }
      feedback = bad.length ? bad.map((b) => b.raw).join(', ') : 'quá 150 từ';
    } catch (e) {
      console.warn('writeInsight lỗi', e);
      break;
    }
  }
  const fallback = templateInsight(stats);
  return { content: fallback.content, suggestions: sanitizeSuggestions(fallback, stats), source: 'template' };
}
