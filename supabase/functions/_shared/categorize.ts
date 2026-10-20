// Bộ phân loại danh mục — DESIGN 6.2. Thứ tự: luật cửa hàng của người dùng → luật từ khoá của người dùng
// → từ điển mặc định → gợi ý của AI → danh mục dự phòng. Bản Java ở app: CategoryClassifier.
import keywords from './assets/category_keywords.json' with { type: 'json' };
import { containsPhrase, normalizeText } from './text.ts';

export type TxType = 'income' | 'expense' | 'contribution';

export interface Category {
  id: string;
  name: string;
  type: TxType;
}

export interface CategoryRule {
  match_type: 'merchant' | 'keyword';
  pattern: string;
  category_id: string;
}

export interface ClassifyInput {
  type: TxType;
  merchantName?: string | null;
  note?: string | null;
  itemNames?: string[];
  aiCategoryName?: string | null;
}

export interface ClassifyResult {
  categoryId: string | null;
  source: 'merchant_rule' | 'keyword_rule' | 'dictionary' | 'ai' | 'fallback';
}

type Dictionary = Record<string, string[]>;

export function classify(input: ClassifyInput, categories: Category[], rules: CategoryRule[]): ClassifyResult {
  const ofType = categories.filter((c) => c.type === input.type);
  const byId = new Map(ofType.map((c) => [c.id, c]));
  const byName = new Map(ofType.map((c) => [c.name, c]));

  const merchant = normalizeText(input.merchantName);
  const text = normalizeText([input.merchantName, input.note, ...(input.itemNames ?? [])].filter(Boolean).join(' '));

  if (merchant) {
    const rule = rules.find((r) => r.match_type === 'merchant' && r.pattern === merchant && byId.has(r.category_id));
    if (rule) return { categoryId: rule.category_id, source: 'merchant_rule' };
  }

  const keywordRule = rules
    .filter((r) => r.match_type === 'keyword' && byId.has(r.category_id) && containsPhrase(text, r.pattern))
    .sort((a, b) => b.pattern.length - a.pattern.length)[0];
  if (keywordRule) return { categoryId: keywordRule.category_id, source: 'keyword_rule' };

  const dict = (keywords as Record<string, unknown>)[input.type] as Dictionary | undefined;
  if (dict && text) {
    let best: { name: string; length: number } | null = null;
    for (const [name, words] of Object.entries(dict)) {
      if (!byName.has(name)) continue;
      for (const word of words) {
        if (containsPhrase(text, word) && (!best || word.length > best.length)) best = { name, length: word.length };
      }
    }
    if (best) return { categoryId: byName.get(best.name)!.id, source: 'dictionary' };
  }

  if (input.aiCategoryName && byName.has(input.aiCategoryName)) {
    return { categoryId: byName.get(input.aiCategoryName)!.id, source: 'ai' };
  }

  const fallbackName = (keywords.fallback as Record<string, string>)[input.type];
  return { categoryId: byName.get(fallbackName)?.id ?? ofType[0]?.id ?? null, source: 'fallback' };
}
