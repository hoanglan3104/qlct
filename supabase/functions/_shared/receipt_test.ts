import { assert, assertEquals } from 'jsr:@std/assert@1';
import { last4, maskAccountNumbers, validateExtraction, type RawExtraction } from './receipt.ts';

const today = '2026-11-24';

function raw(over: Partial<RawExtraction> = {}): RawExtraction {
  return {
    readable: true, kind: 'receipt', amount: 152000, occurred_on: '2026-11-24', occurred_time: '18:42',
    merchant_name: 'WinMart', counterparty: null, account_number: null, note: null, category: 'Mua sắm',
    items: [{ name: 'Sữa', quantity: 2, unit_price: 32000 }, { name: 'Trứng', quantity: 1, unit_price: 88000 }],
    uncertain_fields: [], ...over,
  };
}

Deno.test('hóa đơn hợp lệ: không có trường cần chú ý', () => {
  const { draft, lowConfidence } = validateExtraction(raw(), today);
  assertEquals(draft.amount, 152000);
  assertEquals(draft.occurredAt, '2026-11-24T18:42:00+07:00');
  assertEquals(draft.items.length, 2);
  assertEquals(lowConfidence, []);
});

Deno.test('tổng các món lệch > 5% so với tổng tiền → đánh dấu amount', () => {
  const { lowConfidence } = validateExtraction(raw({ amount: 100000 }), today);
  assert(lowConfidence.includes('amount'));
});

Deno.test('số tiền âm / thiếu → null + đánh dấu', () => {
  const { draft, lowConfidence } = validateExtraction(raw({ amount: -5, items: [] }), today);
  assertEquals(draft.amount, null);
  assert(lowConfidence.includes('amount'));
});

Deno.test('ngày ở tương lai hoặc quá 1 năm → đánh dấu; ngày sai định dạng → null', () => {
  assert(validateExtraction(raw({ occurred_on: '2026-12-30' }), today).lowConfidence.includes('occurredOn'));
  assert(validateExtraction(raw({ occurred_on: '2024-01-01' }), today).lowConfidence.includes('occurredOn'));
  const bad = validateExtraction(raw({ occurred_on: '24/11/2026' }), today);
  assertEquals(bad.draft.occurredOn, null);
  assertEquals(bad.draft.occurredAt, null);
});

Deno.test('trường AI tự báo không chắc được chuyển sang tên trường của draft', () => {
  const { lowConfidence } = validateExtraction(raw({ uncertain_fields: ['occurred_time', 'merchant_name'] }), today);
  assert(lowConfidence.includes('occurredAt'));
  assert(lowConfidence.includes('merchantName'));
});

Deno.test('bill chuyển khoản: chỉ giữ 4 số cuối, che số tài khoản trong nội dung (F1.2 AC4)', () => {
  const { draft } = validateExtraction(raw({
    kind: 'transfer_slip', merchant_name: null, counterparty: 'NGUYEN VAN A', account_number: '0123 4567 89123',
    note: 'Tien nha STK 0123456789123 thang 11', items: [{ name: 'x', quantity: 1, unit_price: 1 }],
  }), today);
  assertEquals(draft.accountLast4, '9123');
  assertEquals(draft.note, 'Tien nha STK ••••9123 thang 11');
  assertEquals(draft.items, []);
  assert(!JSON.stringify(draft).includes('0123456789123'));
});

Deno.test('maskAccountNumbers giữ nguyên số ngắn và số tiền có dấu chấm ngắn', () => {
  assertEquals(maskAccountNumbers('Mua 2 ly 35.000'), 'Mua 2 ly 35.000');
  assertEquals(maskAccountNumbers('STK 1903-5555-8888'), 'STK ••••8888');
  assertEquals(maskAccountNumbers(null), null);
  assertEquals(last4('12'), null);
});
