package vn.hoanglan.qlct.core;

/**
 * Tiền là số nguyên VND (DESIGN D5, REQUIREMENTS BR-1). Không dùng double / float ở bất kỳ đâu.
 */
public final class Money {
    private Money() {}

    /** 1500000 → "1.500.000 đ". */
    public static String format(long amount) {
        return group(amount) + " đ";
    }

    /** 1500000 → "1.500.000" (không kèm đơn vị, dùng trong ô nhập). */
    public static String group(long amount) {
        String digits = Long.toString(Math.abs(amount));
        StringBuilder sb = new StringBuilder();
        int lead = digits.length() % 3;
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (i - lead) % 3 == 0) sb.append('.');
            sb.append(digits.charAt(i));
        }
        return (amount < 0 ? "-" : "") + sb;
    }

    /** "+1.500.000 đ" / "-35.000 đ" theo loại giao dịch. */
    public static String signed(long amount, boolean incoming) {
        return (incoming ? "+" : "-") + format(amount);
    }

    /** Rút gọn cho trục biểu đồ: 1500000 → "1,5tr", 35000 → "35k". */
    public static String compact(long amount) {
        long abs = Math.abs(amount);
        String sign = amount < 0 ? "-" : "";
        if (abs >= 1_000_000) return sign + trimDecimal(abs / 1_000_000.0) + "tr";
        if (abs >= 1_000) return sign + trimDecimal(abs / 1_000.0) + "k";
        return sign + abs;
    }

    private static String trimDecimal(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        if (rounded == Math.floor(rounded)) return Long.toString((long) rounded);
        return Double.toString(rounded).replace('.', ',');
    }

    /**
     * Đọc số tiền người dùng gõ: chỉ lấy chữ số ("1.500.000", "1500000 đ" → 1500000).
     *
     * @return null nếu không có chữ số nào hoặc vượt giới hạn
     */
    public static Long parse(String input) {
        if (input == null) return null;
        String digits = input.replaceAll("[^0-9]", "");
        if (digits.isEmpty() || digits.length() > 15) return null;
        return Long.parseLong(digits);
    }
}
