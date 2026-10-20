package vn.linhdo.qlct.ui.transaction;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Event;
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.data.model.Extraction;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.model.Store;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.data.model.TransactionItem;
import vn.linhdo.qlct.data.repo.AttachmentRepository;
import vn.linhdo.qlct.data.repo.CategoryRepository;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.ShoppingRepository;
import vn.linhdo.qlct.data.repo.TransactionRepository;
import vn.linhdo.qlct.domain.CategoryClassifier;

/**
 * Thêm / sửa giao dịch và xác nhận bản nháp AI (F1.1, F1.2, F1.3, F1.4). Giao dịch chỉ được ghi khi người
 * dùng bấm Lưu (BR-3); đổi danh mục khác gợi ý thì ghi nhớ luật cho lần sau (F1.4 AC2).
 */
@HiltViewModel
public class TransactionFormViewModel extends ViewModel {
    private final LedgerRepository ledgers;
    private final TransactionRepository transactions;
    private final CategoryRepository categories;
    private final ShoppingRepository shopping;
    private final AttachmentRepository attachments;
    private final AppExecutors executors;

    private final MutableLiveData<Transaction> loaded = new MutableLiveData<>();
    private final MutableLiveData<Extraction> extraction = new MutableLiveData<>();
    private final MutableLiveData<List<Category>> categoryList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Store>> stores = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<CategoryClassifier.Result> suggestion = new MutableLiveData<>();
    private final MutableLiveData<String> photoUrl = new MutableLiveData<>();
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> saved = new MutableLiveData<>();

    private Ledger ledger;
    private String transactionId;
    private String attachmentId;
    private String source = "manual";
    private boolean initialized;

    /** Dữ liệu người dùng nhập trên form. */
    public static final class Form {
        public String type;
        public Long amount;
        public String categoryId;
        public String date;
        public Integer hour;
        public Integer minute;
        public String note;
        public String merchant;
        public String counterparty;
        public String accountLast4;
        public List<TransactionItem> items = new ArrayList<>();
        public boolean itemsVisible;
        /** Vị trí cho cửa hàng mới — chỉ có khi người dùng tick "ghi vị trí hiện tại". */
        public Double storeLat;
        public Double storeLng;
    }

    @Inject
    public TransactionFormViewModel(LedgerRepository ledgers, TransactionRepository transactions, CategoryRepository categories,
                                    ShoppingRepository shopping, AttachmentRepository attachments, AppExecutors executors) {
        this.ledgers = ledgers;
        this.transactions = transactions;
        this.categories = categories;
        this.shopping = shopping;
        this.attachments = attachments;
        this.executors = executors;
    }

    public LiveData<Transaction> loaded() { return loaded; }
    public LiveData<Extraction> extraction() { return extraction; }
    public LiveData<List<Category>> categoryList() { return categoryList; }
    public LiveData<List<Store>> stores() { return stores; }

    /** Tên cửa hàng đã có trong danh sách (mẫu hoặc của mình) chưa. */
    public boolean isKnownStore(String name) {
        List<Store> known = stores.getValue();
        if (name == null || known == null) return false;
        for (Store s : known) if (s.name.equalsIgnoreCase(name.trim())) return true;
        return false;
    }
    public LiveData<CategoryClassifier.Result> suggestion() { return suggestion; }
    public LiveData<String> photoUrl() { return photoUrl; }
    public LiveData<Boolean> busy() { return busy; }
    public LiveData<Event<String>> message() { return message; }
    /** Bắn id giao dịch khi lưu xong. */
    public LiveData<Event<String>> saved() { return saved; }

    public boolean isEdit() {
        return transactionId != null;
    }

    public boolean isShared() {
        return ledger != null && ledger.isShared();
    }

    public String source() {
        return source;
    }

    public void init(String transactionId, String extractionJson, String attachmentId, String attachmentPath, String source, String type) {
        if (initialized) return;
        initialized = true;
        this.ledger = ledgers.currentValue();
        this.transactionId = transactionId;
        this.attachmentId = attachmentId;
        this.source = source == null ? "manual" : source;
        if (extractionJson != null) extraction.setValue(new Gson().fromJson(extractionJson, Extraction.class));
        if (ledger == null) {
            message.setValue(new Event<>("Chưa chọn sổ."));
            return;
        }
        busy.setValue(true);
        executors.io(() -> {
            try {
                stores.postValue(shopping.stores());
                if (transactionId != null) {
                    Transaction t = transactions.get(transactionId);
                    loaded.postValue(t);
                    categoryList.postValue(categories.categories(ledger.id, t.type));
                    List<vn.linhdo.qlct.data.model.Attachment> atts = attachments.forTransaction(transactionId);
                    if (!atts.isEmpty()) photoUrl.postValue(attachments.url(atts.get(0).storagePath));
                } else {
                    categoryList.postValue(categories.categories(ledger.id, type));
                    if (attachmentPath != null) photoUrl.postValue(attachments.url(attachmentPath));
                }
                categories.rules(); // nạp sẵn để gợi ý tức thì khi gõ
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                busy.postValue(false);
            }
        });
    }

    public void onTypeChanged(String type) {
        if (ledger == null) return;
        executors.io(() -> {
            try {
                categoryList.postValue(categories.categories(ledger.id, type));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    /** Gợi ý danh mục từ ghi chú / cửa hàng / tên món (F1.4 AC1). Chạy cục bộ, không gọi mạng. */
    public void suggest(String type, String merchant, String note, List<String> itemNames, String aiCategoryName) {
        if (ledger == null) return;
        final String ledgerId = ledger.id;
        executors.io(() -> {
            try {
                suggestion.postValue(categories.suggest(ledgerId, type, merchant, note, itemNames, aiCategoryName));
            } catch (ApiException ignored) {
                // không gợi ý được thì để người dùng tự chọn
            }
        });
    }

    public void addCategory(String type, String name) {
        if (ledger == null || name == null || name.trim().isEmpty()) return;
        executors.io(() -> {
            try {
                Category c = categories.addCategory(ledger.id, type, name);
                categoryList.postValue(categories.categories(ledger.id, type));
                suggestion.postValue(CategoryClassifier.manual(c.id));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    /** Kiểm tra form; trả câu lỗi hoặc null. */
    static String validate(Form f) {
        if (f.amount == null || f.amount <= 0) return "Hãy nhập số tiền lớn hơn 0.";
        if (f.categoryId == null) return "Hãy chọn danh mục.";
        if (f.date == null) return "Hãy chọn ngày.";
        return null;
    }

    public void save(Form f, String suggestedCategoryId) {
        String error = validate(f);
        if (error != null) {
            message.setValue(new Event<>(error));
            return;
        }
        if (ledger == null) return;
        busy.setValue(true);
        executors.io(() -> {
            try {
                Transaction t = isEdit() && loaded.getValue() != null ? loaded.getValue() : new Transaction();
                t.ledgerId = ledger.id;
                t.type = f.type;
                t.amount = f.amount;
                t.categoryId = f.categoryId;
                t.occurredOn = f.date;
                t.occurredAt = f.hour == null ? null : DateUtils.timestamp(java.time.LocalDate.parse(f.date), f.hour, f.minute == null ? 0 : f.minute);
                t.note = f.note;
                t.merchantName = f.merchant;
                t.counterparty = f.counterparty;
                t.accountLast4 = f.accountLast4;
                if (!isEdit()) t.source = source;
                t.storeId = resolveStore(f);

                List<TransactionItem> items = f.itemsVisible ? f.items : (isEdit() ? null : new ArrayList<>());
                Transaction result = isEdit() ? transactions.update(t, items) : transactions.create(t, items, attachmentId);

                if (suggestedCategoryId != null && !Objects.equals(suggestedCategoryId, f.categoryId)) {
                    try {
                        categories.learn(f.merchant, f.note, f.categoryId);
                    } catch (ApiException ignored) {
                        // học luật thất bại không ảnh hưởng việc lưu
                    }
                }
                saved.postValue(new Event<>(result.id));
            } catch (ApiException.ConflictException e) {
                message.postValue(new Event<>(e.getMessage()));
                reload();
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                busy.postValue(false);
            }
        });
    }

    /**
     * Có tên cửa hàng: khớp cửa hàng sẵn có theo tên, nếu chưa có và giao dịch có dòng hàng thì tạo cửa hàng mới
     * để giá được đưa vào bảng giá (F1.3 AC2, F2.3 AC2).
     */
    private String resolveStore(Form f) throws ApiException {
        if (f.merchant == null || f.merchant.trim().isEmpty()) return null;
        List<Store> known = stores.getValue();
        if (known != null) {
            for (Store s : known) {
                if (s.name.equalsIgnoreCase(f.merchant.trim())) return s.id;
            }
        }
        boolean hasPrices = f.itemsVisible && !f.items.isEmpty();
        if (!Transaction.EXPENSE.equals(f.type) || (!hasPrices && f.storeLat == null)) return null;
        Store created = shopping.createStore(f.merchant, null, f.storeLat, f.storeLng);
        return created.id;
    }

    private void reload() {
        if (transactionId == null) return;
        try {
            loaded.postValue(transactions.get(transactionId));
        } catch (ApiException ignored) {
            // giữ nguyên form
        }
    }
}
