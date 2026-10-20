/**
 * Chuẩn hoá chữ tiếng Việt để so khớp: chữ thường, bỏ dấu, `đ` → `d`, bỏ ký tự đặc biệt, gộp khoảng trắng.
 * Phải cho cùng kết quả với `TextNormalizer.normalize()` bên app Android.
 */
export function normalizeText(input: string | null | undefined): string {
  return (input ?? '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/[đĐ]/g, 'd')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, ' ')
    .trim()
    .replace(/\s+/g, ' ');
}

/** `needle` xuất hiện trong `haystack` như một cụm từ trọn vẹn (cả hai đã chuẩn hoá). */
export function containsPhrase(haystack: string, needle: string): boolean {
  if (!needle) return false;
  return ` ${haystack} `.includes(` ${needle} `);
}
