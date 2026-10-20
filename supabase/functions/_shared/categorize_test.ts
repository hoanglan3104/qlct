import { assertEquals } from 'jsr:@std/assert@1';
import { classify, type Category, type CategoryRule } from './categorize.ts';
import { normalizeText } from './text.ts';

const categories: Category[] = [
  { id: 'an', name: 'Ăn uống', type: 'expense' },
  { id: 'mua', name: 'Mua sắm', type: 'expense' },
  { id: 'di', name: 'Đi lại', type: 'expense' },
  { id: 'sinh', name: 'Sinh hoạt', type: 'expense' },
  { id: 'khac', name: 'Khác', type: 'expense' },
  { id: 'luong', name: 'Lương', type: 'income' },
  { id: 'thukhac', name: 'Thu khác', type: 'income' },
];

Deno.test('normalizeText bỏ dấu, đ → d, bỏ ký tự đặc biệt', () => {
  assertEquals(normalizeText('  Đường   Trắng, 1KG! '), 'duong trang 1kg');
  assertEquals(normalizeText('Cà phê sữa đá'), 'ca phe sua da');
});

Deno.test('từ điển mặc định: "Cà phê" → Ăn uống (kịch bản demo 1)', () => {
  assertEquals(classify({ type: 'expense', note: 'Cà phê' }, categories, []), { categoryId: 'an', source: 'dictionary' });
});

Deno.test('cụm từ dài thắng: "nước mía" là Ăn uống, không phải "nước" (Sinh hoạt)', () => {
  assertEquals(classify({ type: 'expense', note: 'Nước mía' }, categories, []).categoryId, 'an');
  assertEquals(classify({ type: 'expense', note: 'Tiền nước tháng 11' }, categories, []).categoryId, 'sinh');
});

Deno.test('khớp trọn từ: "be" không khớp trong "beo"', () => {
  assertEquals(classify({ type: 'expense', note: 'Đi Be về nhà' }, categories, []).categoryId, 'di');
  assertEquals(classify({ type: 'expense', note: 'Mua beo' }, categories, []).categoryId, 'khac');
});

Deno.test('luật cửa hàng của người dùng thắng từ điển (F1.4 AC2)', () => {
  const rules: CategoryRule[] = [{ match_type: 'merchant', pattern: 'circle k', category_id: 'an' }];
  assertEquals(classify({ type: 'expense', merchantName: 'Circle K' }, categories, rules), { categoryId: 'an', source: 'merchant_rule' });
});

Deno.test('luật từ khoá của người dùng thắng từ điển', () => {
  const rules: CategoryRule[] = [{ match_type: 'keyword', pattern: 'tra sua', category_id: 'mua' }];
  assertEquals(classify({ type: 'expense', note: 'Trà sữa' }, categories, rules).source, 'keyword_rule');
});

Deno.test('không khớp gì → dùng gợi ý AI, rồi tới danh mục dự phòng', () => {
  assertEquals(classify({ type: 'expense', note: 'xyz', aiCategoryName: 'Mua sắm' }, categories, []), { categoryId: 'mua', source: 'ai' });
  assertEquals(classify({ type: 'expense', note: 'xyz' }, categories, []), { categoryId: 'khac', source: 'fallback' });
  assertEquals(classify({ type: 'income', note: 'xyz' }, categories, []), { categoryId: 'thukhac', source: 'fallback' });
});

Deno.test('chỉ chọn danh mục cùng loại giao dịch', () => {
  assertEquals(classify({ type: 'income', note: 'Lương tháng 11' }, categories, []).categoryId, 'luong');
});
