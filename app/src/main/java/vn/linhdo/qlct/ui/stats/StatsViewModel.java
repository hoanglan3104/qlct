package vn.linhdo.qlct.ui.stats;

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
import vn.linhdo.qlct.data.model.CategoryStat;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.model.MonthCompare;
import vn.linhdo.qlct.data.model.PeriodStat;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.StatsRepository;

/**
 * Thống kê theo kỳ (F4.1), theo danh mục (F4.2), so sánh hai tháng (F4.3). Mọi con số lấy từ RPC (D10).
 */
@HiltViewModel
public class StatsViewModel extends ViewModel {
    public enum Granularity { DAY, WEEK, MONTH, YEAR }

    /** Khoảng thời gian đang xem. */
    public static final class Range {
        public final Granularity granularity;
        public final LocalDate from;
        public final LocalDate to;
        public final String label;

        Range(Granularity g, LocalDate from, LocalDate to, String label) {
            this.granularity = g;
            this.from = from;
            this.to = to;
            this.label = label;
        }

        String rpcGranularity() {
            switch (granularity) {
                case DAY: return "day";
                case WEEK: return "week";
                case MONTH: return "month";
                default: return "year";
            }
        }
    }

    private final StatsRepository stats;
    private final vn.linhdo.qlct.data.repo.InsightRepository insights;
    private final LedgerRepository ledgers;
    private final AppExecutors executors;

    private final MutableLiveData<Range> range = new MutableLiveData<>();
    private final MutableLiveData<List<PeriodStat>> periods = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<CategoryStat>> byCategory = new MutableLiveData<>(new ArrayList<>());
    /** Tổng {thu, chi} của kỳ liền trước, để ô Thu / Chi ghi tăng giảm (docs/ui-redesign "Thống kê"). */
    private final MutableLiveData<long[]> previous = new MutableLiveData<>();
    /** 6 tháng gần nhất (tháng này tính đến hôm nay) cho "So sánh chi tiêu" (U3.3). */
    private final MutableLiveData<List<PeriodStat>> sixMonths = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<vn.linhdo.qlct.data.model.ForecastMonth>> forecastMonths = new MutableLiveData<>(new ArrayList<>());
    /** Nhận xét AI của tháng này (đã cache ở server), null nếu chưa đủ dữ liệu / lỗi (U3.5). */
    private final MutableLiveData<String> aiNote = new MutableLiveData<>();
    private final MutableLiveData<List<MonthCompare>> compare = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<LocalDate[]> compareMonths = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();

    private Granularity granularity = Granularity.DAY;
    private LocalDate anchor = DateUtils.today();
    private LocalDate month1 = DateUtils.today().minusMonths(1).withDayOfMonth(1);
    private LocalDate month2 = DateUtils.today().withDayOfMonth(1);
    private String ledgerId;

    @Inject
    public StatsViewModel(StatsRepository stats, LedgerRepository ledgers, vn.linhdo.qlct.data.repo.InsightRepository insights, AppExecutors executors) {
        this.insights = insights;
        this.stats = stats;
        this.ledgers = ledgers;
        this.executors = executors;
        granularity = Granularity.DAY;
        range.setValue(computeRange());
        compareMonths.setValue(new LocalDate[]{month1, month2});
    }

    public LiveData<Range> range() { return range; }
    public LiveData<List<PeriodStat>> periods() { return periods; }
    public LiveData<List<CategoryStat>> byCategory() { return byCategory; }
    public LiveData<long[]> previous() { return previous; }
    public LiveData<List<PeriodStat>> sixMonths() { return sixMonths; }
    public LiveData<List<vn.linhdo.qlct.data.model.ForecastMonth>> forecastMonths() { return forecastMonths; }
    public LiveData<String> aiNote() { return aiNote; }
    public LiveData<List<MonthCompare>> compare() { return compare; }
    public LiveData<LocalDate[]> compareMonths() { return compareMonths; }
    public LiveData<Boolean> loading() { return loading; }
    public LiveData<Event<String>> message() { return message; }
    public LiveData<Ledger> ledger() { return ledgers.current(); }

    public void onLedger(Ledger l) {
        if (l == null || l.id.equals(ledgerId)) return;
        ledgerId = l.id;
        load();
    }

    public void setGranularity(Granularity g) {
        if (g == granularity) return;
        granularity = g;
        anchor = DateUtils.today();
        range.setValue(computeRange());
        load();
    }

    public void shift(int direction) {
        switch (granularity) {
            case DAY: anchor = anchor.plusWeeks(direction); break;
            case WEEK: anchor = anchor.plusMonths(direction); break;
            case MONTH: anchor = anchor.plusYears(direction); break;
            default: anchor = anchor.plusYears(5L * direction);
        }
        range.setValue(computeRange());
        load();
    }

    public void setCompareMonth(int which, LocalDate month) {
        if (which == 1) month1 = month.withDayOfMonth(1);
        else month2 = month.withDayOfMonth(1);
        compareMonths.setValue(new LocalDate[]{month1, month2});
        loadCompare();
    }

    /**
     * Ngày → 7 ngày của tuần; Tuần → các tuần của tháng; Tháng → 12 tháng của năm; Năm → 5 năm gần nhất (F4.1 AC1).
     */
    Range computeRange() {
        switch (granularity) {
            case DAY: {
                LocalDate from = DateUtils.startOfWeek(anchor);
                LocalDate to = from.plusDays(6);
                return new Range(granularity, from, to, "Tuần " + short_(from) + " – " + short_(to));
            }
            case WEEK: {
                LocalDate from = DateUtils.startOfMonth(anchor);
                return new Range(granularity, from, DateUtils.endOfMonth(anchor), "Tháng " + DateUtils.month(anchor));
            }
            case MONTH: {
                LocalDate from = anchor.withDayOfYear(1);
                return new Range(granularity, from, from.plusYears(1).minusDays(1), "Năm " + anchor.getYear());
            }
            default: {
                LocalDate to = anchor.withDayOfYear(1).plusYears(1).minusDays(1);
                LocalDate from = anchor.minusYears(4).withDayOfYear(1);
                return new Range(granularity, from, to, from.getYear() + " – " + anchor.getYear());
            }
        }
    }

    /** Kỳ liền trước kỳ đang xem (cùng độ chi tiết). */
    Range previousRange() {
        LocalDate keep = anchor;
        switch (granularity) {
            case DAY: anchor = anchor.minusWeeks(1); break;
            case WEEK: anchor = anchor.minusMonths(1); break;
            case MONTH: anchor = anchor.minusYears(1); break;
            default: anchor = anchor.minusYears(5);
        }
        Range r = computeRange();
        anchor = keep;
        return r;
    }

    private static String short_(LocalDate d) {
        return String.format(java.util.Locale.ROOT, "%02d/%02d", d.getDayOfMonth(), d.getMonthValue());
    }

    public void load() {
        if (ledgerId == null) return;
        Range r = range.getValue();
        Range p = previousRange(); // tính trên luồng chính: previousRange() tạm đổi anchor
        final String id = ledgerId;
        loading.setValue(true);
        executors.io(() -> {
            try {
                periods.postValue(stats.byPeriod(id, r.rpcGranularity(), r.from, r.to));
                long inc = 0, exp = 0;
                for (PeriodStat ps : stats.byPeriod(id, p.rpcGranularity(), p.from, p.to)) {
                    inc += ps.income + ps.contribution;
                    exp += ps.expense;
                }
                previous.postValue(new long[]{inc, exp});
                byCategory.postValue(stats.byCategory(id, r.from, r.to, "expense"));
                compare.postValue(stats.compareMonths(id, month1, month2));
                LocalDate today = DateUtils.today();
                sixMonths.postValue(stats.byPeriod(id, "month", DateUtils.startOfMonth(today).minusMonths(5), today));
                forecastMonths.postValue(insights.forecastMonths(id));
                try {
                    vn.linhdo.qlct.data.repo.InsightRepository.MonthlyInsight mi = insights.monthly(id, DateUtils.startOfMonth(today));
                    aiNote.postValue(mi != null && "ok".equals(mi.status) && mi.insight != null ? mi.insight.content : null);
                } catch (ApiException e) {
                    aiNote.postValue(null); // nhận xét chỉ là phần thêm của Báo cáo; lỗi AI không chặn số liệu
                }
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                loading.postValue(false);
            }
        });
    }

    private void loadCompare() {
        if (ledgerId == null) return;
        final String id = ledgerId;
        executors.io(() -> {
            try {
                compare.postValue(stats.compareMonths(id, month1, month2));
                LocalDate today = DateUtils.today();
                sixMonths.postValue(stats.byPeriod(id, "month", DateUtils.startOfMonth(today).minusMonths(5), today));
                forecastMonths.postValue(insights.forecastMonths(id));
                try {
                    vn.linhdo.qlct.data.repo.InsightRepository.MonthlyInsight mi = insights.monthly(id, DateUtils.startOfMonth(today));
                    aiNote.postValue(mi != null && "ok".equals(mi.status) && mi.insight != null ? mi.insight.content : null);
                } catch (ApiException e) {
                    aiNote.postValue(null); // nhận xét chỉ là phần thêm của Báo cáo; lỗi AI không chặn số liệu
                }
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    /** Nhãn trục X cho một mốc. */
    public static String bucketLabel(Granularity g, String bucketIso) {
        LocalDate d = LocalDate.parse(bucketIso);
        switch (g) {
            case DAY: return DateUtils.weekday(d.getDayOfWeek()).replace("Thứ ", "T").replace("Chủ nhật", "CN");
            case WEEK: return short_(d);
            case MONTH: return "T" + d.getMonthValue();
            default: return Integer.toString(d.getYear());
        }
    }

    /** Mô tả đầy đủ của một mốc khi người dùng chạm cột (F4.1 AC2). */
    public static String bucketTitle(Granularity g, String bucketIso) {
        LocalDate d = LocalDate.parse(bucketIso);
        switch (g) {
            case DAY: return DateUtils.dayHeader(d);
            case WEEK: return "Tuần từ " + DateUtils.display(d);
            case MONTH: return "Tháng " + DateUtils.month(d);
            default: return "Năm " + d.getYear();
        }
    }
}
