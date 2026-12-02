package vn.hoanglan.qlct.data.model;

/** Dự báo chi tháng tới — RPC forecast_next_month (F4.5). categoryId null = tổng. */
public class Forecast {
    public String categoryId;
    public String categoryName;
    public long low;
    public long mid;
    public long high;
    public int monthsUsed;
}
