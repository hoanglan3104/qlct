package vn.hoanglan.qlct.core;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

/** Ngày giờ theo múi giờ Việt Nam (REQUIREMENTS BR-6). */
public final class DateUtils {
    public static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] WEEKDAYS = {"Thứ 2", "Thứ 3", "Thứ 4", "Thứ 5", "Thứ 6", "Thứ 7", "Chủ nhật"};

    private DateUtils() {}

    public static LocalDate today() {
        return LocalDate.now(VN);
    }

    /** "2026-11-24" → LocalDate; null nếu rỗng. */
    public static LocalDate parse(String iso) {
        return iso == null || iso.isEmpty() ? null : LocalDate.parse(iso.substring(0, 10));
    }

    public static String iso(LocalDate date) {
        return date.toString();
    }

    public static String display(LocalDate date) {
        return date.format(DISPLAY);
    }

    public static String month(LocalDate date) {
        return date.format(MONTH);
    }

    /** Tiêu đề nhóm trong danh sách giao dịch: "Hôm nay", "Hôm qua", "Thứ 3, 24/11/2026". */
    public static String dayHeader(LocalDate date) {
        LocalDate today = today();
        if (date.equals(today)) return "Hôm nay";
        if (date.equals(today.minusDays(1))) return "Hôm qua";
        return weekday(date.getDayOfWeek()) + ", " + display(date);
    }

    public static String weekday(DayOfWeek dow) {
        return WEEKDAYS[dow.getValue() - 1];
    }

    /** isodow của Postgres (1 = thứ 2 … 7 = chủ nhật). */
    public static String weekday(int isoDow) {
        return WEEKDAYS[Math.max(1, Math.min(7, isoDow)) - 1];
    }

    /** Giờ "HH:mm" theo giờ Việt Nam từ timestamptz ISO. */
    public static String time(String timestamp) {
        if (timestamp == null || timestamp.isEmpty()) return null;
        return OffsetDateTime.parse(timestamp).atZoneSameInstant(VN).format(TIME);
    }

    public static String displayDateTime(String timestamp) {
        if (timestamp == null) return "";
        return OffsetDateTime.parse(timestamp).atZoneSameInstant(VN)
                .format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy", new Locale("vi")));
    }

    /** "2026-11-24" + "18:42" → "2026-11-24T18:42:00+07:00". */
    public static String timestamp(LocalDate date, int hour, int minute) {
        return String.format(Locale.ROOT, "%sT%02d:%02d:00+07:00", date, hour, minute);
    }

    public static LocalDate startOfMonth(LocalDate d) {
        return d.withDayOfMonth(1);
    }

    public static LocalDate endOfMonth(LocalDate d) {
        return d.with(TemporalAdjusters.lastDayOfMonth());
    }

    public static LocalDate startOfWeek(LocalDate d) {
        return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
