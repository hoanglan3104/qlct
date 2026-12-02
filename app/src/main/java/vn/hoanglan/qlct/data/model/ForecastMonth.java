package vn.hoanglan.qlct.data.model;

/** Một mốc dự báo tổng chi cuối tháng — RPC forecast_months (UI-UPGRADE-PLAN U3.4). */
public class ForecastMonth {
    /** Ngày cuối tháng, dạng YYYY-MM-DD (có thể kèm giờ). */
    public String monthEnd;
    public long low;
    public long mid;
    public long high;
    /** "pace" = tháng này theo nhịp hiện tại; "moving_average" = trung bình trượt 3–2–1. */
    public String method;
}
