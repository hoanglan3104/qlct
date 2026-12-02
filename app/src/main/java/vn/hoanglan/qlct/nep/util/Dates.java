package vn.hoanglan.qlct.nep.util;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public final class Dates {
    /** Hôm nay theo giờ Việt Nam (ISO yyyy-MM-dd). Bản prototype cố định ngày 20/10/2026; bản thật tính mỗi lần gọi. */
    public static String today() {
        return vn.hoanglan.qlct.core.DateUtils.today().toString();
    }

    public static String yesterday() {
        return vn.hoanglan.qlct.core.DateUtils.today().minusDays(1).toString();
    }

    /** yyyy-MM của tháng hiện tại. */
    public static String currentMonth() {
        return today().substring(0, 7);
    }

    private Dates() {
    }

    public static String nowTime() {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
    }

    /** 2026-10-19 -> 19/10. */
    public static String dayMonth(String iso) {
        if (iso == null || iso.length() < 10) {
            return "";
        }
        return iso.substring(8, 10) + "/" + iso.substring(5, 7);
    }

    /** 2026-10-19 -> 19/10/2026. */
    public static String full(String iso) {
        if (iso == null || iso.length() < 10) {
            return "";
        }
        return iso.substring(8, 10) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4);
    }

    /** 20/10/2026 -> 2026-10-20. */
    public static String toIso(int day, int month, int year) {
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day);
    }

    public static String groupLabel(String iso) {
        if (today().equals(iso)) {
            return "Hôm nay · " + dayMonth(iso);
        }
        if (yesterday().equals(iso)) {
            return "Hôm qua · " + dayMonth(iso);
        }
        return full(iso);
    }

    public static String weekdayShort(String iso) {
        try {
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso));
            switch (calendar.get(Calendar.DAY_OF_WEEK)) {
                case Calendar.MONDAY:
                    return "T2";
                case Calendar.TUESDAY:
                    return "T3";
                case Calendar.WEDNESDAY:
                    return "T4";
                case Calendar.THURSDAY:
                    return "T5";
                case Calendar.FRIDAY:
                    return "T6";
                case Calendar.SATURDAY:
                    return "T7";
                default:
                    return "CN";
            }
        } catch (Exception error) {
            return "";
        }
    }
}
