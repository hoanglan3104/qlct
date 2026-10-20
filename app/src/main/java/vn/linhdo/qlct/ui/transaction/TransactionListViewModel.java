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
        /** Ngân sách tháng (tổng, hoặc cộng các danh mục nếu không đặt tổng); 0 = chưa đặt. */
        public long budget;
        public long budgetSpent;
        /** Tổng thu (gồm đóng góp) / chi của kỳ đang xem — cho 3 ô đầu màn Giao dịch (docs/ui-upgrade). */
        public long periodIncome;
        public long periodExpense;
    }

    private final LedgerRepository ledgers;
    private final TransactionRepository transactions;
    private final StatsRepository stats;
    private final CategoryRepository categories;
    private final AppExecutors executors;

    private final MutableLiveData<UiState<List<Object>>> items = new MutableLiveData<>(UiState.loading(null));
    private final MutableLiveData<Summary> summary = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    /** Đang mất mạng: giờ của lần tải thành công gần nhất, null = đang online (NFR-7). */
    private final MutableLiveData<String> offlineSince = new MutableLiveData<>();
    private final MutableLiveData<Event<Transaction>> deleted = new MutableLiveData<>();
    private String lastLoadedAt;

    final TransactionRepository.Filter filter = new TransactionRepository.Filter();
    private Period period = Period.THIS_MONTH;
    /** Tháng đang xem khi lướt ‹ › (docs/ui-redesign "Hàng kỳ"); null = khoảng ngày tự chọn hoặc tất cả. */
    private LocalDate month = DateUtils.startOfMonth(DateUtils.today());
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

    public LiveData<String> offlineSince() {
        return offlineSince;
    }

    /** Vừa xoá bằng vuốt → màn hiện Snackbar "Hoàn tác" (F1.1 AC4). */
    public LiveData<Event<Transaction>> deleted() {
        return deleted;
    }

    public void delete(Transaction t) {
        executors.io(() -> {
            try {
                transactions.softDelete(t.id);
                deleted.postValue(new Event<>(t));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
            executors.main(this::load);
        });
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

    /** Tháng đang xem, hoặc null khi xem tất cả / khoảng ngày tự chọn. */
    public LocalDate month() {
        return month;
    }

    /** ‹ › trên hàng kỳ: lùi / tiến một tháng. */
    public void shiftMonth(int delta) {
        if (fixedRange) return;
        LocalDate base = month != null ? month : DateUtils.startOfMonth(DateUtils.today());
        LocalDate next = base.plusMonths(delta);
        if (next.isAfter(DateUtils.startOfMonth(DateUtils.today()))) return;
        showMonth(next);
    }

    private void showMonth(LocalDate first) {
        LocalDate thisMonth = DateUtils.startOfMonth(DateUtils.today());
        month = first;
        period = first.equals(thisMonth) ? Period.THIS_MONTH : first.equals(thisMonth.minusMonths(1)) ? Period.LAST_MONTH : Period.CUSTOM;
        filter.from = first;
        filter.to = DateUtils.endOfMonth(first);
        resetPaging();
        load();
    }

    /** Đã tải hết danh sách theo bộ lọc chưa (để ghi "N giao dịch" hay "N+"). */
    public boolean endReached() {
        synchronized (loaded) {
            return endReached;
        }
    }

    /** Khoảng ngày tự chọn (F1.1 AC5). */
    public void setCustomRange(LocalDate from, LocalDate to) {
        if (fixedRange) return;
        month = null;
        period = Period.CUSTOM;
        filter.from = from;
        filter.to = to;
        resetPaging();
        load();
    }

    public void setPeriod(Period p) {
        if (fixedRange || p == period || p == Period.CUSTOM) return;
        period = p;
        LocalDate thisMonth = DateUtils.startOfMonth(DateUtils.today());
        month = p == Period.THIS_MONTH ? thisMonth : p == Period.LAST_MONTH ? thisMonth.minusMonths(1) : null;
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

    public String categoryId() {
        return filter.categoryId;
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
                List<PeriodStat> monthStats = stats.byPeriod(id, "month", DateUtils.startOfMonth(today), today);
                Summary s = new Summary();
                s.balance = b;
                LocalDate pf = filter.from != null ? filter.from : LocalDate.of(2000, 1, 1);
                LocalDate pt = filter.to != null ? filter.to : today;
                for (PeriodStat ps : stats.byPeriod(id, "month", pf, pt)) {
                    s.periodIncome += ps.income + ps.contribution;
                    s.periodExpense += ps.expense;
                }
                if (!monthStats.isEmpty()) {
                    s.monthIncome = monthStats.get(0).income + monthStats.get(0).contribution;
                    s.monthExpense = monthStats.get(0).expense;
                }
                try {
                    long total = 0, totalSpent = 0, sum = 0, sumSpent = 0;
                    for (vn.linhdo.qlct.data.model.BudgetStatus bs : stats.budgetStatus(id, DateUtils.startOfMonth(today))) {
                        if (bs.categoryId == null) {
                            total = bs.amount;
                            totalSpent = bs.spent;
                        } else {
                            sum += bs.amount;
                            sumSpent += bs.spent;
                        }
                    }
                    s.budget = total > 0 ? total : sum;
                    s.budgetSpent = total > 0 ? totalSpent : sumSpent;
                } catch (ApiException ignored) {
                    // Ngân sách chỉ để hiện thanh tiến độ; lỗi thì ẩn thanh, không chặn danh sách.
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
                lastLoadedAt = java.time.LocalTime.now().withNano(0).toString().substring(0, 5);
                offlineSince.postValue(null);
            } catch (ApiException e) {
                if (gen != generation) return;
                // Mất mạng mà đã có dữ liệu: giữ danh sách, chỉ báo băng nhỏ thay vì lỗi cả màn.
                boolean keep = e.isNetwork() && prev != null && prev.data != null;
                if (e.isNetwork()) offlineSince.postValue(lastLoadedAt == null ? "" : lastLoadedAt);
                items.postValue(keep ? UiState.success(prev.data) : UiState.error(e.getMessage(), prev == null ? null : prev.data));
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
