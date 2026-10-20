import { assert, assertEquals } from 'jsr:@std/assert@1';
import { FakeAiClient } from './ai.ts';
import { buildInsight, statsHash, templateInsight } from './insight.ts';
import { extractNumbers, findUnsupportedNumbers } from './numbers.ts';

const stats = {
  month: '11/2026', tx_count: 42, income: 12000000, expense: 8340000, balance: 3660000,
  prev_month: '10/2026', prev_income: 12000000, prev_expense: 7200000, expense_change_pct: 16,
  categories: [
    { category_id: 'an', name: 'Ăn uống', amount: 3200000, prev_amount: 2400000, diff: 800000, change_pct: 33 },
    { category_id: 'di', name: 'Đi lại', amount: 900000, prev_amount: 1100000, diff: -200000, change_pct: -18 },
  ],
  anomalies: [{ date: '12/11', category: 'Ăn uống', amount: 650000, usual: 45000, ratio: 14.4 }],
  forecast: [{ category_id: null, name: 'Tổng chi tiêu', low: 7100000, mid: 7900000, high: 8700000 }],
  budgets: [], habits: { months: 3 },
};

Deno.test('đọc số kiểu Việt Nam', () => {
  const values = extractNumbers('Chi 1.800.000 đ, tăng 16%, khoảng 1,8 triệu, ly 35k, 3 tháng, tháng 11/2026').map((n) => n.value);
  assertEquals(values, [1800000, 16, 1800000, 35000]);
});

Deno.test('số có trong dữ liệu (kể cả làm tròn "8,3 triệu") → hợp lệ', () => {
  const text = 'Tháng 11/2026 bạn chi 8,3 triệu, tăng 16% so với 7.200.000 đ. Ăn uống tăng 800.000 đ.';
  assertEquals(findUnsupportedNumbers(text, stats).map((n) => n.raw), []);
});

Deno.test('số AI tự bịa → bị bắt', () => {
  const bad = findUnsupportedNumbers('Bạn chi 9.999.000 đ, tăng 40%.', stats).map((n) => n.raw.trim());
  assertEquals(bad, ['9.999.000 đ', '40%']);
});

Deno.test('AI bịa số 2 lần → dùng văn bản mẫu (F4.4 AC2)', async () => {
  let calls = 0;
  const ai = new FakeAiClient(undefined, () => {
    calls++;
    return { content: 'Bạn chi 123.456.789 đ.', suggestions: [] };
  });
  const result = await buildInsight(ai, stats);
  assertEquals(calls, 2);
  assertEquals(result.source, 'template');
  assertEquals(findUnsupportedNumbers(result.content, stats), []);
});

Deno.test('AI sửa đúng ở lần 2 → dùng kết quả AI, nhận được phản hồi về số sai', async () => {
  const feedbacks: (string | undefined)[] = [];
  const ai = new FakeAiClient(undefined, (_s, feedback) => {
    feedbacks.push(feedback);
    return feedback
      ? { content: 'Ăn uống tăng 33%, lên 3.200.000 đ.', suggestions: [{ category_name: 'Ăn uống', suggested_budget: 2800000, reason: 'Giảm dần' }, { category_name: 'Không có', suggested_budget: 1, reason: '' }] }
      : { content: 'Ăn uống tăng 50%.', suggestions: [] };
  });
  const result = await buildInsight(ai, stats);
  assertEquals(result.source, 'ai');
  assert(feedbacks[1]?.includes('50%'));
  assertEquals(result.suggestions, [{ category_id: 'an', category_name: 'Ăn uống', suggested_budget: 2800000, reason: 'Giảm dần' }]);
});

Deno.test('văn bản mẫu chỉ dùng số trong dữ liệu', () => {
  const t = templateInsight(stats);
  assertEquals(findUnsupportedNumbers(t.content, stats), []);
  assert(t.content.includes('Ăn uống tăng nhiều nhất'));
});

Deno.test('hash không phụ thuộc thứ tự key', async () => {
  assertEquals(await statsHash({ a: 1, b: [1, { c: 2, d: 3 }] }), await statsHash({ b: [1, { d: 3, c: 2 }], a: 1 }));
});
