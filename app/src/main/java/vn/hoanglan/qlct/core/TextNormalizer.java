package vn.hoanglan.qlct.core;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Chuẩn hoá chữ tiếng Việt để so khớp: chữ thường, bỏ dấu, "đ" → "d", bỏ ký tự đặc biệt, gộp khoảng trắng.
 * Phải cho cùng kết quả với {@code normalizeText()} trong supabase/functions/_shared/text.ts.
 */
public final class TextNormalizer {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

    private TextNormalizer() {}

    public static String normalize(String input) {
        if (input == null) return "";
        String s = Normalizer.normalize(input, Normalizer.Form.NFD);
        s = MARKS.matcher(s).replaceAll("");
        s = s.replace('đ', 'd').replace('Đ', 'd').toLowerCase(Locale.ROOT);
        s = NON_ALNUM.matcher(s).replaceAll(" ").trim();
        return s.replaceAll("\\s+", " ");
    }

    /** {@code needle} xuất hiện trong {@code haystack} như một cụm từ trọn vẹn (cả hai đã chuẩn hoá). */
    public static boolean containsPhrase(String haystack, String needle) {
        if (needle == null || needle.isEmpty()) return false;
        return (" " + haystack + " ").contains(" " + needle + " ");
    }
}
