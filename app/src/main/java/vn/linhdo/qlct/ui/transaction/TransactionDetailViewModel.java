package vn.linhdo.qlct.ui.transaction;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Event;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.Attachment;
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.model.Revision;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.data.remote.TokenStore;
import vn.linhdo.qlct.data.repo.AttachmentRepository;
import vn.linhdo.qlct.data.repo.CategoryRepository;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.TransactionRepository;
import vn.linhdo.qlct.ui.common.Ui;

/** Chi tiết + lịch sử một giao dịch (F1.1 AC3–AC4, F1.2 AC9, F3.4 AC2). */
@HiltViewModel
public class TransactionDetailViewModel extends ViewModel {
    private final TransactionRepository transactions;
    private final AttachmentRepository attachments;
    private final CategoryRepository categories;
    private final LedgerRepository ledgers;
    private final TokenStore tokens;
    private final AppExecutors executors;

    private final MutableLiveData<Transaction> transaction = new MutableLiveData<>();
    private final MutableLiveData<List<String>> history = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<String> photoUrl = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> deleted = new MutableLiveData<>();
    private String id;

    @Inject
    public TransactionDetailViewModel(TransactionRepository transactions, AttachmentRepository attachments, CategoryRepository categories,
                                      LedgerRepository ledgers, TokenStore tokens, AppExecutors executors) {
        this.transactions = transactions;
        this.attachments = attachments;
        this.categories = categories;
        this.ledgers = ledgers;
        this.tokens = tokens;
        this.executors = executors;
    }

    public LiveData<Transaction> transaction() { return transaction; }
    public LiveData<List<String>> history() { return history; }
    public LiveData<String> photoUrl() { return photoUrl; }
    public LiveData<Boolean> loading() { return loading; }
    public LiveData<Event<String>> message() { return message; }
    public LiveData<Event<String>> deleted() { return deleted; }

    /** Người tạo hoặc chủ quỹ mới sửa / xoá được (F3.4). Server cũng kiểm lại bằng RLS. */
    public boolean canEdit(Transaction t) {
        Ledger l = ledgers.currentValue();
        return Objects.equals(t.createdBy, tokens.userId()) || (l != null && l.isOwner() && l.id.equals(t.ledgerId));
    }

    public void load(String transactionId) {
        id = transactionId;
        loading.setValue(true);
        executors.io(() -> {
            try {
                Transaction t = transactions.get(transactionId);
                if (t == null) {
                    message.postValue(new Event<>("Không tìm thấy giao dịch."));
                    return;
                }
                transaction.postValue(t);
                history.postValue(describe(t, transactions.history(transactionId)));
                List<Attachment> atts = attachments.forTransaction(transactionId);
                photoUrl.postValue(atts.isEmpty() ? null : attachments.url(atts.get(0).storagePath));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                loading.postValue(false);
            }
        });
    }

    public void delete() {
        executors.io(() -> {
            try {
                transactions.softDelete(id);
                deleted.postValue(new Event<>(id));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    public void restore() {
        executors.io(() -> {
            try {
                transactions.restore(id);
                message.postValue(new Event<>("Đã khôi phục giao dịch."));
                executors.main(() -> load(id));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    /** Hoàn tác từ snackbar sau khi màn chi tiết đã đóng: chỉ khôi phục, các màn khác tự tải lại. */
    public void restoreDeleted(String transactionId) {
        executors.io(() -> {
            try {
                transactions.restore(transactionId);
            } catch (ApiException ignored) {
                // màn đã đóng, không còn chỗ hiện lỗi; giao dịch vẫn ở mục "Đã xoá" để khôi phục tay
            }
        });
    }

    private List<String> describe(Transaction t, List<Revision> revisions) {
        List<String> lines = new ArrayList<>();
        lines.add("• " + DateUtils.displayDateTime(t.createdAt) + " — " + t.creatorName() + " tạo giao dịch");
        for (Revision r : revisions) {
            String who = r.changedByName != null ? r.changedByName : "Người dùng đã xoá";
            String when = DateUtils.displayDateTime(r.changedAt);
            switch (r.action) {
                case "delete":
                    lines.add("• " + when + " — " + who + " xoá giao dịch");
                    break;
                case "restore":
                    lines.add("• " + when + " — " + who + " khôi phục giao dịch");
                    break;
                default:
                    lines.add("• " + when + " — " + who + " sửa: " + changes(t.ledgerId, r.oldRow, r.newRow));
            }
        }
        return lines;
    }

    /** "Số tiền 35.000 đ → 40.000 đ; Ghi chú "Cà phê" → "Cà phê sữa"" */
    private String changes(String ledgerId, JsonObject oldRow, JsonObject newRow) {
        List<String> parts = new ArrayList<>();
        diff(parts, "Loại", oldRow, newRow, "type", v -> Ui.typeLabel(v));
        diff(parts, "Số tiền", oldRow, newRow, "amount", v -> Money.format(Long.parseLong(v)));
        diff(parts, "Danh mục", oldRow, newRow, "category_id", v -> categoryName(ledgerId, v));
        diff(parts, "Ngày", oldRow, newRow, "occurred_on", v -> DateUtils.display(DateUtils.parse(v)));
        diff(parts, "Ghi chú", oldRow, newRow, "note", v -> "\"" + v + "\"");
        diff(parts, "Cửa hàng", oldRow, newRow, "merchant_name", v -> v);
        diff(parts, "Người nhận", oldRow, newRow, "counterparty", v -> v);
        return parts.isEmpty() ? "(không đổi nội dung)" : String.join("; ", parts);
    }

    private interface Fmt {
        String apply(String v);
    }

    private static void diff(List<String> out, String label, JsonObject a, JsonObject b, String key, Fmt fmt) {
        String x = str(a.get(key));
        String y = str(b.get(key));
        if (Objects.equals(x, y)) return;
        out.add(label + " " + (x == null ? "(trống)" : fmt.apply(x)) + " → " + (y == null ? "(trống)" : fmt.apply(y)));
    }

    private static String str(JsonElement e) {
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }

    private String categoryName(String ledgerId, String categoryId) {
        try {
            Category c = categories.byId(ledgerId, categoryId);
            return c != null ? c.name : "?";
        } catch (ApiException e) {
            return "?";
        }
    }
}
