package vn.hoanglan.qlct.nep.util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class Money {
    private Money() {
    }

    private static DecimalFormat grouping() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(new Locale("vi", "VN"));
        symbols.setGroupingSeparator('.');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat("#,##0", symbols);
    }

    private static DecimalFormat decimal() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(new Locale("vi", "VN"));
        symbols.setGroupingSeparator('.');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat("#,##0.#", symbols);
    }

    /** 72480000 -> "72.480.000 ₫" (negative values use a true minus sign). */
    public static String format(long value) {
        String sign = value < 0 ? "−" : "";
        return sign + grouping().format(Math.abs(value)) + "\u00A0₫";
    }

    public static String formatSigned(long value) {
        return (value < 0 ? "−" : "+") + grouping().format(Math.abs(value)) + "\u00A0₫";
    }

    /** 19934000 -> "19,9 tr"; 486000 -> "486k". */
    public static String compact(long value) {
        long abs = Math.abs(value);
        String sign = value < 0 ? "−" : "";
        if (abs >= 1_000_000_000L) {
            return sign + decimal().format(abs / 1_000_000_000d) + " tỷ";
        }
        if (abs >= 1_000_000L) {
            return sign + decimal().format(abs / 1_000_000d) + " tr";
        }
        if (abs >= 1_000L) {
            return sign + grouping().format(Math.round(abs / 1_000d)) + "k";
        }
        return sign + grouping().format(abs);
    }

    public static String millions(long value) {
        return decimal().format(value / 1_000_000d);
    }

    public static long parseAmount(String raw) {
        if (raw == null) {
            return 0L;
        }
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return 0L;
        }
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException error) {
            return 0L;
        }
    }
}
