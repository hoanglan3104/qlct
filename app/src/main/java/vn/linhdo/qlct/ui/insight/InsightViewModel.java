package vn.linhdo.qlct.ui.insight;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Event;
import vn.linhdo.qlct.data.model.Anomaly;
import vn.linhdo.qlct.data.model.Forecast;
import vn.linhdo.qlct.data.model.Insight;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.repo.InsightRepository;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.StatsRepository;

/**
 * Tab Phân tích: nhận xét AI (F4.4), đề xuất ngân sách (F2.2), bất thường (F5.1b), dự báo (F4.5), thói quen (F2.1).
 * Các số liệu từ RPC; chỉ đoạn nhận xét là do AI viết, và đã được Edge Function kiểm số.
 */
@HiltViewModel
public class InsightViewModel extends ViewModel {
    private final InsightRepository insights;
    private final StatsRepository stats;
    private final LedgerRepository ledgers;
    private final AppExecutors executors;

    private final MutableLiveData<LocalDate> month = new MutableLiveData<>(DateUtils.today().withDayOfMonth(1));
    private final MutableLiveData<InsightRepository.MonthlyInsight> insight = new MutableLiveData<>();
    private final MutableLiveData<String> insightError = new MutableLiveData<>();
    private final MutableLiveData<Boolean> insightLoading = new MutableLiveData<>(false);
    private final MutableLiveData<List<Anomaly>> anomalies = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Forecast>> forecast = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<JsonObject> habits = new MutableLiveData<>();
    /** Số liệu cho tiêu đề trạng thái tháng (U4.1). */
    public static final class Status {
        public long budget;
        public long spent;
        /** Ước tính chi cả tháng (forecast_months mốc 1); 0 nếu chưa có khoản chi. */
        public long projected;
        public long monthExpense;
        public long lastMonthExpense;
    }
    private final MutableLiveData<Status> status = new MutableLiveData<>();
    private final MutableLiveData<List<vn.linhdo.qlct.data.model.RhythmRow>> rhythm = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private String ledgerId;

    @Inject
    public InsightViewModel(InsightRepository insights, StatsRepository stats, LedgerRepository ledgers, AppExecutors executors) {
        this.insights = insights;
        this.stats = stats;
        this.ledgers = ledgers;
        this.executors = executors;
    }

    public LiveData<LocalDate> month() { return month; }
    public LiveData<InsightRepository.MonthlyInsight> insight() { return insight; }
    public LiveData<String> insightError() { return insightError; }
    public LiveData<Boolean> insightLoading() { return insightLoading; }
    public LiveData<List<Anomaly>> anomalies() { return anomalies; }
    public LiveData<List<Forecast>> forecast() { return forecast; }
    public LiveData<JsonObject> habits() { return habits; }
    public LiveData<Status> status() { return status; }
    public LiveData<List<vn.linhdo.qlct.data.model.RhythmRow>> rhythm() { return rhythm; }
    public boolean isCurrentMonth() { return DateUtils.today().withDayOfMonth(1).equals(month.getValue()); }
    public LiveData<Boolean> loading() { return loading; }
    public LiveData<Event<String>> message() { return message; }
    public LiveData<Ledger> ledger() { return ledgers.current(); }

    public boolean canApplyBudget() {
        Ledger l = ledgers.currentValue();
        return l != null && l.isOwner();
    }

    public void onLedger(Ledger l) {
        if (l == null || l.id.equals(ledgerId)) return;
        ledgerId = l.id;
        load();
    }

    public void shift(int months) {
        LocalDate next = month.getValue().plusMonths(months);
        if (next.isAfter(DateUtils.today())) return;
        month.setValue(next);
        load();
    }

    private long loadedAt;

    /** Quay lại tab: tải lại nếu lần trước lỗi (ví dụ mất mạng) hoặc số liệu đã cũ hơn 1 phút. */
    public void resume() {
        if (ledgerId == null || loadedAt == 0) return; // lần đầu đã tải qua onLedger
        boolean failed = insightError.getValue() != null;
        if (failed || System.currentTimeMillis() - loadedAt > 60_000) load();
    }

    public void load() {
        if (ledgerId == null) return;
        loadedAt = System.currentTimeMillis();
        final String id = ledgerId;
        final LocalDate m = month.getValue();
        loading.setValue(true);
        executors.io(() -> {
            try {
                anomalies.postValue(insights.anomalies(id, m, DateUtils.endOfMonth(m)));
                forecast.postValue(insights.forecast(id));
                habits.postValue(insights.habits(id, 3));
                rhythm.postValue(insights.weeklyRhythm(id));
                Status st = new Status();
                long total = 0, totalSpent = 0, sum = 0, sumSpent = 0;
                for (vn.linhdo.qlct.data.model.BudgetStatus b : stats.budgetStatus(id, m)) {
                    if (b.categoryId == null) { total = b.amount; totalSpent = b.spent; }
                    else { sum += b.amount; sumSpent += b.spent; }
                }
                st.budget = total > 0 ? total : sum;
                st.spent = total > 0 ? totalSpent : sumSpent;
                for (vn.linhdo.qlct.data.model.PeriodStat ps : stats.byPeriod(id, "month", m.minusMonths(1), DateUtils.endOfMonth(m))) {
                    if (ps.bucket.startsWith(m.toString())) st.monthExpense = ps.expense;
                    else st.lastMonthExpense = ps.expense;
                }
                if (DateUtils.today().withDayOfMonth(1).equals(m)) {
                    List<vn.linhdo.qlct.data.model.ForecastMonth> fm = insights.forecastMonths(id);
                    if (!fm.isEmpty() && "pace".equals(fm.get(0).method)) st.projected = fm.get(0).mid;
                } else {
                    st.projected = st.monthExpense; // tháng đã qua: số thật
                }
                status.postValue(st);
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                loading.postValue(false);
            }
        });
        loadInsight(id, m);
    }

    /** Nhận xét AI gọi riêng vì chậm hơn (vài giây) — các phần khác hiện trước. */
    private void loadInsight(String id, LocalDate m) {
        insightLoading.setValue(true);
        insightError.setValue(null);
        executors.io(() -> {
            try {
                insight.postValue(insights.monthly(id, m));
            } catch (ApiException e) {
                insight.postValue(null);
                insightError.postValue(e.getMessage());
            } finally {
                insightLoading.postValue(false);
            }
        });
    }

    /** Bấm "Áp dụng" trên đề xuất — chỉ lúc này ngân sách mới đổi (F2.2 AC2). */
    public void applySuggestion(Insight.Suggestion s) {
        if (ledgerId == null) return;
        final String id = ledgerId;
        executors.io(() -> {
            try {
                stats.saveBudget(id, s.categoryId, s.suggestedBudget);
                message.postValue(new Event<>("Đã đặt ngân sách " + s.categoryName + " theo đề xuất."));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }
}
