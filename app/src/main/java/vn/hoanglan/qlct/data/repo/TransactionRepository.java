package vn.hoanglan.qlct.data.repo;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.Revision;
import vn.hoanglan.qlct.data.model.Transaction;
import vn.hoanglan.qlct.data.model.TransactionItem;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;

/** Giao dịch: danh sách, thêm, sửa có kiểm version, xoá mềm, lịch sử (F1.1, F3.3, F3.4; DESIGN D8). */
@Singleton
public class TransactionRepository {
    static final String SELECT = "*,category:categories(id,name,icon,type),"
            + "creator:profiles!transactions_created_by_fkey(display_name),store:stores(id,name)";

    private final Supabase supabase;
    /** Đổi giá trị mỗi khi app vừa thêm / sửa / xoá / khôi phục giao dịch — các màn đang mở tự tải lại. */
    private final MutableLiveData<Long> changeSignal = new MutableLiveData<>(0L);

    /** Bộ lọc danh sách giao dịch (F1.1 AC5, F3.2 AC3). Trường null = không lọc. */
    public static class Filter {
        public LocalDate from;
        public LocalDate to;
        public String categoryId;
        public String type;
        public String createdBy;
        public String search;
        public boolean deletedOnly;
        /** Trang tải mỗi lần (PostgREST trả tối đa 1000 dòng / request). */
        public int limit = 200;
        public int offset = 0;
    }

    @Inject
    public TransactionRepository(Supabase supabase) {
        this.supabase = supabase;
    }

    public LiveData<Long> changes() {
        return changeSignal;
    }

    private void changed() {
        changeSignal.postValue(System.nanoTime());
    }

    public List<Transaction> list(String ledgerId, Filter f) throws ApiException {
        Query q = Query.of().select(SELECT).eq("ledger_id", ledgerId)
                .order("occurred_on.desc,occurred_at.desc.nullslast,created_at.desc,id.desc").limit(f.limit);
        if (f.offset > 0) q.offset(f.offset);
        if (f.deletedOnly) q.isNot("deleted_at", "null");
        else q.is("deleted_at", "null");
        if (f.from != null && f.to != null) q.and("(occurred_on.gte." + f.from + ",occurred_on.lte." + f.to + ")");
        else if (f.from != null) q.gte("occurred_on", f.from);
        else if (f.to != null) q.lte("occurred_on", f.to);
        if (f.categoryId != null) q.eq("category_id", f.categoryId);
        if (f.type != null) q.eq("type", f.type);
        if (f.createdBy != null) q.eq("created_by", f.createdBy);
        if (f.search != null && !f.search.trim().isEmpty()) {
            String term = f.search.trim().replaceAll("[,()*]", " ");
            q.or("(note.ilike.*" + term + "*,merchant_name.ilike.*" + term + "*,counterparty.ilike.*" + term + "*)");
        }
        return supabase.select("transactions", q, Transaction.class);
    }

    /** Có thay đổi gì sau mốc {@code sinceIso} không — dùng cho polling quỹ chung (DESIGN 3.4). */
    public String latestUpdate(String ledgerId) throws ApiException {
        List<Transaction> rows = supabase.select("transactions",
                Query.of().select("updated_at").eq("ledger_id", ledgerId).order("updated_at.desc").limit(1), Transaction.class);
        return rows.isEmpty() ? "" : rows.get(0).updatedAt;
    }

    public Transaction get(String id) throws ApiException {
        return supabase.selectOne("transactions",
                Query.of().select(SELECT + ",items:transaction_items(*)").eq("id", id), Transaction.class);
    }

    /** Thêm giao dịch, dòng hàng, và gắn ảnh đính kèm nếu có. */
    public Transaction create(Transaction t, List<TransactionItem> items, String attachmentId) throws ApiException {
        Transaction created = supabase.insert("transactions", writable(t, true), Transaction.class);
        insertItems(created.id, items);
        if (attachmentId != null) linkAttachment(attachmentId, created.id);
        changed();
        return created;
    }

    /**
     * Sửa giao dịch, chỉ thành công nếu {@code t.version} vẫn là version mới nhất (DESIGN D8).
     *
     * @param items danh sách dòng hàng mới; null = giữ nguyên
     * @throws ApiException.ConflictException nếu người khác đã sửa trước, hoặc không có quyền sửa
     */
    public Transaction update(Transaction t, List<TransactionItem> items) throws ApiException {
        Query q = Query.of().eq("id", t.id);
        if (t.version > 0) {
            q.eq("version", t.version);
        }
        List<Transaction> rows = supabase.update("transactions",
                q, writable(t, false), Transaction.class);
        if (rows.isEmpty()) throw new ApiException.ConflictException();
        if (items != null) {
            supabase.delete("transaction_items", Query.of().eq("transaction_id", t.id));
            insertItems(t.id, items);
        }
        changed();
        return rows.get(0);
    }

    public void softDelete(String id) throws ApiException {
        JsonObject changes = new JsonObject();
        changes.addProperty("deleted_at", Instant.now().toString());
        if (supabase.update("transactions", Query.of().eq("id", id), changes, Transaction.class).isEmpty()) {
            throw new ApiException(403, "42501", "Bạn không có quyền xoá giao dịch này.");
        }
        changed();
    }

    public void restore(String id) throws ApiException {
        JsonObject changes = new JsonObject();
        changes.add("deleted_at", JsonNull.INSTANCE);
        supabase.update("transactions", Query.of().eq("id", id), changes, Transaction.class);
        changed();
    }

    public List<Revision> history(String id) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_tx", id);
        return supabase.rpcList("transaction_history", args, Revision.class);
    }

    private void insertItems(String transactionId, List<TransactionItem> items) throws ApiException {
        if (items == null || items.isEmpty()) return;
        JsonArray rows = new JsonArray();
        for (TransactionItem it : items) {
            if (it.name == null || it.name.trim().isEmpty()) continue;
            JsonObject row = new JsonObject();
            row.addProperty("transaction_id", transactionId);
            row.addProperty("name", it.name.trim());
            row.addProperty("quantity", it.quantity > 0 ? it.quantity : 1);
            row.addProperty("unit_price", Math.max(0, it.unitPrice));
            rows.add(row);
        }
        if (rows.size() > 0) supabase.insertMany("transaction_items", rows, TransactionItem.class);
    }

    private void linkAttachment(String attachmentId, String transactionId) throws ApiException {
        JsonObject changes = new JsonObject();
        changes.addProperty("transaction_id", transactionId);
        supabase.update("attachments", Query.of().eq("id", attachmentId), changes, JsonObject.class);
    }

    /** Chỉ các cột người dùng được ghi; trigger tx_validate tự lo created_by, version, updated_at. */
    private static JsonObject writable(Transaction t, boolean insert) {
        JsonObject o = new JsonObject();
        if (insert) {
            o.addProperty("ledger_id", t.ledgerId);
            o.addProperty("source", t.source != null ? t.source : "manual");
        }
        o.addProperty("type", t.type);
        o.addProperty("amount", t.amount);
        o.addProperty("category_id", t.categoryId);
        o.addProperty("occurred_on", t.occurredOn);
        put(o, "occurred_at", t.occurredAt);
        put(o, "note", t.note);
        put(o, "merchant_name", t.merchantName);
        put(o, "counterparty", t.counterparty);
        put(o, "account_last4", t.accountLast4);
        put(o, "store_id", t.storeId);
        return o;
    }

    private static void put(JsonObject o, String key, String value) {
        if (value == null || value.trim().isEmpty()) o.add(key, JsonNull.INSTANCE);
        else o.addProperty(key, value.trim());
    }
}
