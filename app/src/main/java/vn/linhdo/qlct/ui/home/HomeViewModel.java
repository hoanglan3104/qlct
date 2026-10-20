package vn.linhdo.qlct.ui.home;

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
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.model.PeriodStat;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.StatsRepository;
import vn.linhdo.qlct.data.repo.TransactionRepository;

/** Tab Tổng quan (docs/ui-upgrade, UI-UPGRADE-PLAN U2.1): số dư, ngân sách tháng, giao dịch gần đây. */
@HiltViewModel
public class HomeViewModel extends ViewModel {

    /** Số liệu đầu màn. budget = 0 nghĩa là chưa đặt ngân sách. */
    public static final class Summary {
        public long balance;
        public long monthIncome;
        public long monthExpense;
        public long budget;
        public long budgetSpent;
        /** Hạn mức an toàn hôm nay = phần ngân sách còn lại chia đều cho các ngày còn lại của tháng (kể cả hôm nay). */
        public long safeToday;
    }

    private final LedgerRepository ledgers;
    private final StatsRepository stats;
    private final TransactionRepository transactions;
    private final AppExecutors executors;

    private final MutableLiveData<Summary> summary = new MutableLiveData<>();
    private final MutableLiveData<List<Transaction>> recent = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();

    @Inject
    public HomeViewModel(LedgerRepository ledgers, StatsRepository stats, TransactionRepository transactions, AppExecutors executors) {
        this.ledgers = ledgers;
        this.stats = stats;
        this.transactions = transactions;
        this.executors = executors;
    }

    public LiveData<Ledger> ledger() { return ledgers.current(); }
    public LiveData<Summary> summary() { return summary; }
    public LiveData<List<Transaction>> recent() { return recent; }
    public LiveData<Boolean> loading() { return loading; }
    public LiveData<Event<String>> message() { return message; }
    public LiveData<Long> changes() { return transactions.changes(); }

    public void load() {
        Ledger l = ledgers.currentValue();
        if (l == null) return;
        loading.setValue(true);
        executors.io(() -> {
            try {
                LocalDate today = DateUtils.today();
                LocalDate first = DateUtils.startOfMonth(today);
                Summary s = new Summary();
                s.balance = ledgers.balance(l.id).balance;
                List<PeriodStat> month = stats.byPeriod(l.id, "month", first, today);
                if (!month.isEmpty()) {
                    s.monthIncome = month.get(0).income + month.get(0).contribution;
                    s.monthExpense = month.get(0).expense;
                }
                long total = 0, totalSpent = 0, sum = 0, sumSpent = 0;
                for (BudgetStatus b : stats.budgetStatus(l.id, first)) {
                    if (b.categoryId == null) {
                        total = b.amount;
                        totalSpent = b.spent;
                    } else {
                        sum += b.amount;
                        sumSpent += b.spent;
                    }
                }
                s.budget = total > 0 ? total : sum;
                s.budgetSpent = total > 0 ? totalSpent : sumSpent;
                s.safeToday = safeToday(s.budget, s.budgetSpent, today);
                summary.postValue(s);

                TransactionRepository.Filter f = new TransactionRepository.Filter();
                f.limit = 5;
                recent.postValue(transactions.list(l.id, f));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                loading.postValue(false);
            }
        });
    }

    /** (ngân sách − đã chi) / số ngày còn lại của tháng, tính cả hôm nay; hết ngân sách → 0. */
    static long safeToday(long budget, long spent, LocalDate today) {
        if (budget <= 0) return 0;
        long left = budget - spent;
        if (left <= 0) return 0;
        int daysLeft = today.lengthOfMonth() - today.getDayOfMonth() + 1;
        return left / daysLeft;
    }
}
