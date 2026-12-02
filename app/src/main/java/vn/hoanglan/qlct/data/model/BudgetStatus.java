package vn.hoanglan.qlct.data.model;

/** Đã chi / ngân sách — RPC budget_status (F5.1a AC3). */
public class BudgetStatus {
    public String budgetId;
    public String categoryId;
    public String categoryName;
    public long amount;
    public long spent;
    public double percent;
}
