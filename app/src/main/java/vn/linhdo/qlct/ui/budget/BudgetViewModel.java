package vn.linhdo.qlct.ui.budget;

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
import vn.linhdo.qlct.data.model.BudgetStatus;
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.repo.CategoryRepository;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.StatsRepository;

/** Ngân sách tháng theo danh mục / tổng (F5.1a AC1, AC3). Quỹ chung: chỉ chủ quỹ được đặt. */
@HiltViewModel
public class BudgetViewModel extends ViewModel {
    private final StatsRepository stats;
    private final CategoryRepository categories;
    private final LedgerRepository ledgers;
    private final AppExecutors executors;

    private final MutableLiveData<List<BudgetStatus>> items = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<LocalDate> month = new MutableLiveData<>(DateUtils.today().withDayOfMonth(1));
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> savedFirstBudget = new MutableLiveData<>();

    @Inject
    public BudgetViewModel(StatsRepository stats, CategoryRepository categories, LedgerRepository ledgers, AppExecutors executors) {
        this.stats = stats;
        this.categories = categories;
        this.ledgers = ledgers;
        this.executors = executors;
    }

    public LiveData<List<BudgetStatus>> items() { return items; }
    public LiveData<LocalDate> month() { return month; }
    public LiveData<Boolean> loading() { return loading; }
    public LiveData<Event<String>> message() { return message; }
    /** Bắn sau lần lưu ngân sách đầu tiên — lúc thích hợp để xin quyền thông báo. */
    public LiveData<Event<Boolean>> savedFirstBudget() { return savedFirstBudget; }
    public LiveData<Ledger> ledger() { return ledgers.current(); }

    public boolean canEdit() {
        Ledger l = ledgers.currentValue();
        return l != null && l.isOwner();
    }

    public void shift(int months) {
        month.setValue(month.getValue().plusMonths(months));
        load();
    }

    public void load() {
        Ledger l = ledgers.currentValue();
        if (l == null) return;
        LocalDate m = month.getValue();
        loading.setValue(true);
        executors.io(() -> {
            try {
                items.postValue(stats.budgetStatus(l.id, m));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                loading.postValue(false);
            }
        });
    }

    public List<Category> expenseCategories() throws ApiException {
        Ledger l = ledgers.currentValue();
        return l == null ? new ArrayList<>() : categories.categories(l.id, "expense");
    }

    public void save(String categoryId, Long amount) {
        Ledger l = ledgers.currentValue();
        if (l == null) return;
        if (amount == null || amount <= 0) {
            message.setValue(new Event<>("Ngân sách phải lớn hơn 0."));
            return;
        }
        boolean first = items.getValue() == null || items.getValue().isEmpty();
        executors.io(() -> {
            try {
                stats.saveBudget(l.id, categoryId, amount);
                message.postValue(new Event<>("Đã lưu ngân sách."));
                if (first) savedFirstBudget.postValue(new Event<>(true));
                executors.main(this::load);
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    public void delete(String budgetId) {
        executors.io(() -> {
            try {
                stats.deleteBudget(budgetId);
                executors.main(this::load);
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }
}
