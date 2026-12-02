package vn.hoanglan.qlct.data.repo;

import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.Budget;
import vn.hoanglan.qlct.data.model.BudgetStatus;
import vn.hoanglan.qlct.data.model.CategoryStat;
import vn.hoanglan.qlct.data.model.MonthCompare;
import vn.hoanglan.qlct.data.model.PeriodStat;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;

/**
 * Thống kê (F4.1–F4.3) và ngân sách (F5.1a). Số liệu do RPC tính ở database — cùng nguồn với nhận xét AI (D10).
 */
@Singleton
public class StatsRepository {
    private final Supabase supabase;

    @Inject
    public StatsRepository(Supabase supabase) {
        this.supabase = supabase;
    }

    /** @param granularity "day" | "week" | "month" | "year" */
    public List<PeriodStat> byPeriod(String ledgerId, String granularity, LocalDate from, LocalDate to) throws ApiException {
        JsonObject args = ledger(ledgerId);
        args.addProperty("p_granularity", granularity);
        args.addProperty("p_from", from.toString());
        args.addProperty("p_to", to.toString());
        return supabase.rpcList("stats_by_period", args, PeriodStat.class);
    }

    public List<CategoryStat> byCategory(String ledgerId, LocalDate from, LocalDate to, String type) throws ApiException {
        JsonObject args = ledger(ledgerId);
        args.addProperty("p_from", from.toString());
        args.addProperty("p_to", to.toString());
        args.addProperty("p_type", type);
        return supabase.rpcList("stats_by_category", args, CategoryStat.class);
    }

    public List<MonthCompare> compareMonths(String ledgerId, LocalDate month1, LocalDate month2) throws ApiException {
        JsonObject args = ledger(ledgerId);
        args.addProperty("p_m1", month1.toString());
        args.addProperty("p_m2", month2.toString());
        return supabase.rpcList("compare_months", args, MonthCompare.class);
    }

    // --- Ngân sách ---

    public List<BudgetStatus> budgetStatus(String ledgerId, LocalDate month) throws ApiException {
        JsonObject args = ledger(ledgerId);
        args.addProperty("p_month", month.toString());
        return supabase.rpcList("budget_status", args, BudgetStatus.class);
    }

    /** Thêm hoặc sửa ngân sách của một danh mục (categoryId null = ngân sách tổng). */
    public void saveBudget(String ledgerId, String categoryId, long amount) throws ApiException {
        Query find = Query.of().select("*").eq("ledger_id", ledgerId);
        if (categoryId == null) find.is("category_id", "null");
        else find.eq("category_id", categoryId);
        Budget existing = supabase.selectOne("budgets", find, Budget.class);

        JsonObject row = new JsonObject();
        row.addProperty("amount", amount);
        if (existing != null) {
            row.addProperty("updated_at", java.time.Instant.now().toString());
            supabase.update("budgets", Query.of().eq("id", existing.id), row, Budget.class);
        } else {
            row.addProperty("ledger_id", ledgerId);
            row.addProperty("category_id", categoryId);
            supabase.insert("budgets", row, Budget.class);
        }
    }

    public void deleteBudget(String budgetId) throws ApiException {
        supabase.delete("budgets", Query.of().eq("id", budgetId));
    }

    private static JsonObject ledger(String ledgerId) {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        return args;
    }
}
