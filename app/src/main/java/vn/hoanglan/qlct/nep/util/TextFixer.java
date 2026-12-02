package vn.hoanglan.qlct.nep.util;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Xử lý chuỗi UTF-8 bị giải mã sai mã hoá (Windows-1252/latin1 mojibake) từ database.
 */
public final class TextFixer {

    private static final Map<String, String> ICON_NAME_MAP = new HashMap<>();
    static {
        ICON_NAME_MAP.put("restaurant", "Ăn uống");
        ICON_NAME_MAP.put("shopping_bag", "Mua sắm");
        ICON_NAME_MAP.put("directions_car", "Đi lại");
        ICON_NAME_MAP.put("bolt", "Sinh hoạt");
        ICON_NAME_MAP.put("home", "Nhà ở");
        ICON_NAME_MAP.put("favorite", "Sức khỏe");
        ICON_NAME_MAP.put("school", "Học tập");
        ICON_NAME_MAP.put("sports_esports", "Giải trí");
        ICON_NAME_MAP.put("redeem", "Hiếu hỉ");
        ICON_NAME_MAP.put("more_horiz", "Khác");
        ICON_NAME_MAP.put("payments", "Lương");
        ICON_NAME_MAP.put("emoji_events", "Thưởng");
        ICON_NAME_MAP.put("card_giftcard", "Được cho / tặng");
        ICON_NAME_MAP.put("savings", "Đóng góp quỹ");
    }

    private static final Map<String, String> KNOWN_MOJIBAKE = new HashMap<>();
    static {
        KNOWN_MOJIBAKE.put("Ä‚n uá»‘ng", "Ăn uống");
        KNOWN_MOJIBAKE.put("Mua sáº¯m", "Mua sắm");
        KNOWN_MOJIBAKE.put("Ä\u0090i láº¡i", "Đi lại");
        KNOWN_MOJIBAKE.put("Sinh hoáº¡t", "Sinh hoạt");
        KNOWN_MOJIBAKE.put("NhÃ\u00A0 á»Ÿ", "Nhà ở");
        KNOWN_MOJIBAKE.put("Sá»©c khá»\u008Fe", "Sức khỏe");
        KNOWN_MOJIBAKE.put("Há»\u008Dc táº­p", "Học tập");
        KNOWN_MOJIBAKE.put("Giáº£i trÃ­", "Giải trí");
        KNOWN_MOJIBAKE.put("Hiáº¿u há»‰", "Hiếu hỉ");
        KNOWN_MOJIBAKE.put("KhÃ¡c", "Khác");
        KNOWN_MOJIBAKE.put("LÆ°Æ¡ng", "Lương");
        KNOWN_MOJIBAKE.put("ThÆ°á»Ÿng", "Thưởng");
        KNOWN_MOJIBAKE.put("Ä\u0090Æ°á»£c cho / táº·ng", "Được cho / tặng");
        KNOWN_MOJIBAKE.put("Thu khÃ¡c", "Thu khác");
        KNOWN_MOJIBAKE.put("Ä\u0090Ã³ng gÃ³p quá»¹", "Đóng góp quỹ");
        KNOWN_MOJIBAKE.put("Sá»• cÃ¡ nhÃ¢n", "Sổ cá nhân");
        KNOWN_MOJIBAKE.put("SÁ»• CÃ¡ NHÃ¢N", "Sổ cá nhân");
        KNOWN_MOJIBAKE.put("Sá»• c\u00C3\u00A1 nh\u00C3\u00A2n", "Sổ cá nhân");
    }

    private TextFixer() {}

    public static String fixCategory(String name, String icon) {
        if (icon != null && ICON_NAME_MAP.containsKey(icon)) {
            if (name == null || isMojibake(name)) {
                return ICON_NAME_MAP.get(icon);
            }
        }
        return fixText(name);
    }

    public static String fixText(String s) {
        if (s == null) return "";
        if (KNOWN_MOJIBAKE.containsKey(s)) {
            return KNOWN_MOJIBAKE.get(s);
        }
        if (isMojibake(s)) {
            for (Map.Entry<String, String> e : KNOWN_MOJIBAKE.entrySet()) {
                if (s.contains(e.getKey())) {
                    s = s.replace(e.getKey(), e.getValue());
                }
            }
            try {
                byte[] bytes = s.getBytes(Charset.forName("Windows-1252"));
                String fixed = new String(bytes, StandardCharsets.UTF_8);
                if (!fixed.contains("\uFFFD")) return fixed;
            } catch (Exception ignored) {}
        }
        return s;
    }

    public static boolean isMojibake(String s) {
        if (s == null) return false;
        return s.contains("Ã") || s.contains("á»") || s.contains("Ä") || s.contains("Æ") || s.contains("áº") || s.contains("SÁ»");
    }
}
