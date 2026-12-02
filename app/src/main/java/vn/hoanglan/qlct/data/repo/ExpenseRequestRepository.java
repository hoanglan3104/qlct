package vn.hoanglan.qlct.data.repo;

import com.google.gson.JsonObject;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.ExpenseRequest;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;

/** Duyệt chi trong quỹ chung (NEW-DESIGN-PLAN N4.1): gửi, xem, duyệt / từ chối, huỷ. */
@Singleton
public class ExpenseRequestRepository {
    private static final String SELECT = "*,requester:profiles!expense_requests_requested_by_fkey(id,display_name),category:categories(id,name,icon,type)";

    private final Supabase supabase;

    @Inject
    public ExpenseRequestRepository(Supabase supabase) {
        this.supabase = supabase;
    }

    public ExpenseRequest submit(ExpenseRequest request) throws ApiException {
        JsonObject row = supabase.gson().toJsonTree(request).getAsJsonObject();
        for (String k : new String[]{"id", "requested_by", "status", "reviewed_by", "reviewed_at", "review_note",
                "transaction_id", "created_at", "requester", "category"}) {
            row.remove(k);
        }
        return supabase.insert("expense_requests", row, ExpenseRequest.class);
    }

    /** Yêu cầu của một quỹ, mới nhất trước; status null = mọi trạng thái. */
    public List<ExpenseRequest> list(String ledgerId, String status) throws ApiException {
        Query q = Query.of().select(SELECT).eq("ledger_id", ledgerId).order("created_at.desc").limit(100);
        if (status != null) q.eq("status", status);
        return supabase.select("expense_requests", q, ExpenseRequest.class);
    }

    public ExpenseRequest review(String id, boolean approve, String note) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_id", id);
        args.addProperty("p_approve", approve);
        args.addProperty("p_note", note);
        return supabase.rpcObject("review_expense_request", args, ExpenseRequest.class);
    }

    public void cancel(String id) throws ApiException {
        supabase.delete("expense_requests", Query.of().eq("id", id).eq("status", ExpenseRequest.PENDING));
    }
}
