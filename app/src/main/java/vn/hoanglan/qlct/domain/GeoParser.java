package vn.hoanglan.qlct.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đọc toạ độ người dùng dán vào làm điểm xuất phát (F2.4 AC1): "21.0368, 105.7826", hoặc link Google Maps
 * dạng ".../@21.0368,105.7826,17z", "...?q=21.0368,105.7826", "...!3d21.0368!4d105.7826".
 * Thay cho bản đồ nhúng — app không dùng Maps SDK (DESIGN D7).
 */
public final class GeoParser {
    private static final String NUM = "(-?\\d{1,3}(?:\\.\\d+)?)";
    private static final Pattern DATA = Pattern.compile("!3d" + NUM + "!4d" + NUM);
    private static final Pattern AT = Pattern.compile("@" + NUM + ",\\s*" + NUM);
    private static final Pattern PAIR = Pattern.compile(NUM + "\\s*,\\s*" + NUM);

    private GeoParser() {}

    /** @return {lat, lng} hoặc null nếu không đọc được / ngoài phạm vi hợp lệ */
    public static double[] parse(String input) {
        if (input == null) return null;
        String s = input.trim();
        for (Pattern p : new Pattern[]{DATA, AT, PAIR}) {
            Matcher m = p.matcher(s);
            if (m.find()) {
                double lat = Double.parseDouble(m.group(1));
                double lng = Double.parseDouble(m.group(2));
                if (lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180 && !(lat == 0 && lng == 0)) {
                    return new double[]{lat, lng};
                }
            }
        }
        return null;
    }
}
