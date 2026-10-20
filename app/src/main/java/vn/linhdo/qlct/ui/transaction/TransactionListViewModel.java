package vn.linhdo.qlct.ui.transaction;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Event;
import vn.linhdo.qlct.core.UiState;
import vn.linhdo.qlct.data.model.Balance;
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.model.PeriodStat;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.data.repo.CategoryRepository;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.StatsRepository;
import vn.linhdo.qlct.data.repo.TransactionRepository;

/**
 * Danh sách giao dịch của sổ đang chọn (F1.1). Với quỹ chung, tự tải lại mỗi 5 giây khi màn hình đang hiện
 * (DESIGN 3.4, F3.3 AC1).
 */
@HiltViewModel
public class TransactionListViewModel extends ViewModel {
    static final long POLL_MS = 5000;

    public enum Period { THIS_MONTH, LAST_MONTH, ALL, CUSTOM }

    /** Số liệu đầu màn: số dư + thu / chi tháng này. */
    public static final class Summary {
        public Balance balance = new Balance();
        public long monthIncome;
        public long monthExpense;
    }

    private final LedgerRepository ledgers;
    private final TransactionRepository transactions;
    private final StatsRepository stats;
    private final CategoryRepository categories;
    private final AppExecutors executors;

    private final MutableLiveData<UiState<List<Object>>> items = new MutableLiveData<>(UiState.loading(null));
    private final MutableLiveData<Summary> summary = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();

    final TransactionRepository.Filter filter = new TransactionRepository.Filter();
    private Period period = Period.THIS_MONTH;
    private boolean fixedRange;
    private String ledgerId;
    private boolean shared;
    private String lastUpdate = "";
    private boolean polling;
    private int generation;
    private final Runnable poll = this::pollOnce;

    /** Phân trang: giữ các trang đã tải, cuộn gần cuối thì tải thêm (NFR-3). */
    static final int PAGE = 200;
    private final List<Transaction> loaded = new ArrayList<>();
    private boolean endReached;
    private boolean loadingMore;

    @Inject
    public TransactionListViewModel(LedgerRepository ledgers, TransactionRepository transactions, StatsRepository stats,
                                    CategoryRepository categories, AppExecutors executors) {
        this.ledgers = ledgers;
        this.transactions = transactions;
        this.stats = stats;
        this.categories = categories;
        this.executors = executors;
        applyPeriod();
    }

    public LiveData<UiState<List<Object>>> items() {
        return items;
    }

    public LiveData<Summary> summary() {
        return summary;
    }

    public LiveData<Event<String>> message() {
        return message;
    }

    public LiveData<Ledger> ledger() {
        return ledgers.current();
    }

    /** Màn lọc sẵn (mở từ biểu đồ hoặc từ thành viên quỹ): khoảng ngày cố định, không đổi theo chip. */
    public void setFixedFilter(String categoryId, String createdBy, String from, String to, boolean deletedOnly) {
        filter.categoryId = categoryId;
        filter.createdBy = createdBy;
        filter.deletedOnly = deletedOnly;
        if (deletedOnly) {
            // Giao dịch đã xoá: xem mọi thời gian, không lọc theo tháng.
            fixedRange = true;
            filter.from = null;
            filter.to = null;
        } else if (from != null || to != null) {
            fixedRange = true;
            filter.from = DateUtils.parse(from);
            filter.to = DateUtils.parse(to);
        }
    }

    public void onLedger(Ledger ledger) {
        if (ledger == null) return;
        boolean changed = !ledger.id.equals(ledgerId);
        ledgerId = ledger.id;
        shared = ledger.isShared();
        if (changed) {
            lastUpdate = "";
            if (!fixedRange) filter.categoryId = null;
            resetPaging();
        load();
        }
    }

    public Period period() {
        return period;
    }

    /** Khoảng ngày tự chọn (F1.1 AC5). */
    public void setCustomRange(LocalDate from, LocalDate to) {
        if (fixedRange) return;
        period = Period.CUSTOM;
        filter.from = from;
        filter.to = to;
        resetPaging();
        load();
    }

    public void setPeriod(Period p) {
        if (fixedRange || p == period || p == Period.CUSTOM) return;
        period = p;
        applyPeriod();
        resetPaging();
        load();
    }

    public void setType(String type) {
        filter.type = type;
        resetPaging();
        load();
    }

    public void setSearch(String text) {
        filter.search = text;
        resetPaging();
        load();
    }

    public void setCategory(String categoryId) {
        filter.categoryId = categoryId;
        resetPaging();
        load();
    }

    public List<Category> categoriesForFilter() throws ApiException {
        return ledgerId == null ? new ArrayList<>() : categories.categories(ledgerId);
    }

    private void applyPeriod() {
        LocalDate today = DateUtils.today();
        switch (period) {
            case THIS_MONTH:
                filter.from = DateUtils.startOfMonth(today);
                filter.to = DateUtils.endOfMonth(today);
                break;
            case LAST_MONTH:
                LocalDate last = today.minusMonths(1);
                filter.from = DateUtils.startOfMonth(last);
                filter.to = DateUtils.endOfMonth(last);
                break;
            case CUSTOM:
                break; // đã đặt trong setCustomRange
            default:
                filter.from = null;
                filter.to = null;
        }
    }

    public void refresh() {
        load();
    }

    public void load() {
        if (ledgerId == null) return;
        final String id = ledgerId;
        final int gen = ++generation;
        UiState<List<Object>> prev = items.getValue();
        items.setValue(UiState.loading(prev == null ? null : prev.data));
        executors.io(() -> {
            try {
                // Tải lại (đổi bộ lọc / polling / sau khi sửa) giữ nguyên số dòng đang xem, tối đa 1000 dòng / request.
                filter.offset = 0;
                filter.limit = Math.min(1000, Math.max(PAGE, loaded.size()));
                List<Transaction> list = transactions.list(id, filter);
                Balance b = ledgers.balance(id);
                LocalDate today = DateUtils.today();
                List<PeriodStat> month = stats.byPeriod(id, "month", DateUtils.startOfMonth(today), today);
                Summary s = new Summary();
                s.balance = b;
                if (!month.isEmpty()) {
                    s.monthIncome = month.get(0).income + month.get(0).contribution;
                    s.monthExpense = month.get(0).expense;
                }
                lastUpdate = transactions.latestUpdate(id);
                if (gen != generation) return; // đã có lần tải mới hơn
                summary.postValue(s);
                synchronized (loaded) {
                    loaded.clear();
                    loaded.addAll(list);
                    endReached = list.size() < filter.limit;
                }
                items.postValue(UiState.success(TransactionAdapter.group(list)));
            } catch (ApiException e) {
                if (gen == generation) items.postValue(UiState.error(e.getMessage(), prev == null ? null : prev.data));
            }
        });
    }

    /** Đổi bộ lọc / sổ → bắt đầu lại từ trang đầu. */
    private void resetPaging() {
        synchronized (loaded) {
            loaded.clear();
            endReached = false;
        }
    }

    /** Gọi khi cuộn gần cuối danh sách. */
    public void loadMore() {
        if (ledgerId == null || endReached || loadingMore) return;
        loadingMore = true;
        final String id = ledgerId;
        final int gen = generation;
        final int offset;
        synchronized (loaded) {
            offset = loaded.size();
        }
        executors.io(() -> {
            try {
                TransactionRepository.Filter page = copyFilter();
                page.offset = offset;
                page.limit = PAGE;
                List<Transaction> more = transactions.list(id, page);
                if (gen != generation) return; // bộ lọc đã đổi trong lúc tải
                List<Transaction> all;
                synchronized (loaded) {
                    loaded.addAll(more);
                    endReached = more.size() < PAGE;
                    all = new ArrayList<>(loaded);
                }
                items.postValue(UiState.success(TransactionAdapter.group(all)));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                loadingMore = false;
            }
        });
    }

    private TransactionRepository.Filter copyFilter() {
        TransactionRepository.Filter f = new TransactionRepository.Filter();
        f.from = filter.from;
        f.to = filter.to;
        f.categoryId = filter.categoryId;
        f.type = filter.type;
        f.createdBy = filter.createdBy;
        f.search = filter.search;
        f.deletedOnly = filter.deletedOnly;
        return f;
    }

    public void restore(String transactionId) {
        executors.io(() -> {
            try {
                transactions.restore(transactionId);
                message.postValue(new Event<>("Đã khôi phục giao dịch."));
                executors.main(this::load);
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    // --- Polling quỹ chung (DESIGN 3.4) ---

    public void startPolling(boolean sharedLedger) {
        if (!sharedLedger) {
            stopPolling();
            return;
        }
        if (polling) return;
        polling = true;
        executors.mainDelayed(poll, POLL_MS);
    }

    public void stopPolling() {
        polling = false;
        executors.cancelMain(poll);
    }

    private void pollOnce() {
        if (!polling) return;
        if (shared && ledgerId != null) {
            final String id = ledgerId;
            executors.io(() -> {
                try {
                    String latest = transactions.latestUpdate(id);
                    if (!latest.equals(lastUpdate) && id.equals(ledgerId)) executors.main(this::load);
                } catch (ApiException ignored) {
                    // mất mạng tạm thời: lần sau thử lại
                }
            });
        }
        executors.mainDelayed(poll, POLL_MS);
    }

    @Override
    protected void onCleared() {
        stopPolling();
    }
}
