package vn.hoanglan.qlct.data.model;

/** Ngân sách tháng — bảng budgets. categoryId null = ngân sách tổng. */
public class Budget {
    public String id;
    public String ledgerId;
    public String categoryId;
    public long amount;
}
