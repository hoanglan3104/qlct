package vn.hoanglan.qlct.data.model;

/** So sánh 2 tháng theo danh mục — RPC compare_months (F4.3). */
public class MonthCompare {
    public String categoryId;
    public String categoryName;
    public long amount1;
    public long amount2;
    public long diff;
    public Double pct;
}
