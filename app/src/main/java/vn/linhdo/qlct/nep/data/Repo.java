package vn.linhdo.qlct.nep.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.android.EntryPointAccessors;
import dagger.hilt.components.SingletonComponent;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.data.model.Balance;
import vn.linhdo.qlct.data.model.BudgetStatus;
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.data.model.ExpenseRequest;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.model.MemberSummary;
import vn.linhdo.qlct.data.model.PeriodStat;
import vn.linhdo.qlct.data.model.Profile;
import vn.linhdo.qlct.data.repo.CategoryRepository;
import vn.linhdo.qlct.data.repo.ExpenseRequestRepository;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.NotificationRepository;
import vn.linhdo.qlct.data.repo.ProfileRepository;
import vn.linhdo.qlct.data.repo.StatsRepository;
import vn.linhdo.qlct.data.repo.TransactionRepository;
import vn.linhdo.qlct.domain.BudgetMath;
import vn.linhdo.qlct.nep.util.Dates;

/**
 * Nguồn dữ liệu duy nhất của giao diện Nếp (docs/NEW-DESIGN-PLAN.md N2).
 *
 * <p>Giữ API đồng bộ của bản prototype (các màn đọc trường / gọi hàm trực tiếp, đăng ký listener) nhưng dữ liệu là
 * bản chụp tải từ Supabase qua các repository của app cũ. {@link #refresh()} tải lại trên luồng nền rồi báo listener
 * trên luồng chính; các thao tác ghi gọi server rồi tải lại. Lỗi mạng không làm crash: giữ bản chụp cũ, báo
 * {@link #setErrorSink lỗi} cho màn đang mở (NFR-7).
 */
public final class Repo {

    /** Lấy repository của app cũ từ Hilt (Repo không do Hilt tạo để giữ API {@code Repo.get(context)}). */
    @EntryPoint
    @InstallIn(SingletonComponent.class)
    public interface Deps {
        LedgerRepository ledgers();

        TransactionRepository transactions();

        CategoryRepository categories();

        StatsRepository stats();

        ProfileRepository profiles();

        NotificationRepository notifications();

        ExpenseRequestRepository requests();

        vn.linhdo.qlct.data.repo.InsightRepository insights();

        vn.linhdo.qlct.data.repo.AttachmentRepository attachments();

        vn.linhdo.qlct.data.repo.ScanRepository scans();

        vn.linhdo.qlct.data.repo.ShoppingRepository shopping();

        AppExecutors executors();
    }

    private static Repo instance;

    /** Danh sách giao dịch tải về cho màn Giao dịch (mới nhất trước); phần thống kê dùng RPC, không phụ thuộc số này. */
    private static final int LIST_PAGE = 300;
    private int listLimit = LIST_PAGE;
    /** Lần tải gần nhất trả đủ listLimit dòng → có thể còn giao dịch cũ hơn trên server. */
    private boolean moreOnServer;

    private final Deps deps;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Runnable> listeners = new ArrayList<>();
    @Nullable
    private Consumer<String> errorSink;

    // ----------------------------------------------------------------- bản chụp dữ liệu (đọc trên luồng chính)

    private List<Transaction> transactions = new ArrayList<>();
    private List<SharedActivity> sharedActivity = new ArrayList<>();
    private Map<String, Long> contributions = new LinkedHashMap<>();
    private Map<String, Boolean> sharedSettings = new LinkedHashMap<>();
    private List<Category> categories = new ArrayList<>();
    private List<ExpenseRequest> pendingRequests = new ArrayList<>();
    private List<MemberSummary> members = new ArrayList<>();
    private long[] yearExpense = new long[12];
    private long[] yearIncome = new long[12];
    /** Chi theo tháng, khoá "yyyy-MM", 12 tháng gần nhất (biểu đồ 6 tháng, so tháng trước). */
    private Map<String, Long> monthlyExpense = new LinkedHashMap<>();
    private List<vn.linhdo.qlct.data.model.ForecastMonth> forecastMonths = new ArrayList<>();

    /** Sổ đang xem ở Tổng quan / Giao dịch / Báo cáo / Nếp AI (mặc định sổ cá nhân). */
    @Nullable
    public Ledger ledger;
    /** Quỹ chung hiển thị ở tab Quỹ chung; null khi chưa tham gia quỹ nào. */
    @Nullable
    public Ledger fund;
    public List<Ledger> ledgers = new ArrayList<>();
    @Nullable
    public Profile me;

    public long balance;
    public long budget;
    public long sharedBalance;
    public long sharedTarget;

    public boolean pushEnabled = true;
    public boolean emailEnabled = true;
    public boolean anomalyEnabled = true;
    public boolean weeklyEnabled = true;
    public int threshold = 80;
    public boolean notificationsRead = true;
    public int unreadCount;
    public String emailAddress = "";

    /** Lần tải đầu chưa xong. */
    public boolean loading = true;
    /** Lần tải gần nhất lỗi mạng (đang hiện dữ liệu cũ). */
    public boolean offline;

    private boolean refreshing;
    private boolean refreshAgain;

    private Repo(Context context) {
        deps = EntryPointAccessors.fromApplication(context.getApplicationContext(), Deps.class);
        refresh();
    }

    public static synchronized Repo get(Context context) {
        if (instance == null) {
            instance = new Repo(context);
        }
        return instance;
    }

    public static Repo get() {
        if (instance == null) {
            throw new IllegalStateException("Repo not initialized");
        }
        return instance;
    }

    /** Đăng xuất: bỏ bản chụp của người dùng cũ. */
    public static synchronized void reset() {
        instance = null;
    }

    public void setErrorSink(@Nullable Consumer<String> sink) {
        errorSink = sink;
    }

    // ------------------------------------------------------------------------------------------ tải dữ liệu

    public boolean isRefreshing() {
        return loading || refreshing;
    }

    /** Tải lại toàn bộ bản chụp. Gọi nhiều lần liên tiếp thì gộp thành tối đa một lần tải nữa. */
    public void refresh() {
        if (refreshing) {
            refreshAgain = true;
            return;
        }
        refreshing = true;
        deps.executors().io(() -> {
            Snapshot s;
            try {
                s = load();
            } catch (ApiException e) {
                main.post(() -> {
                    refreshing = false;
                    offline = e.isNetwork();
                    loading = false;
                    reportError(e.getMessage());
                    notifyChanged();
                    if (refreshAgain) {
                        refreshAgain = false;
                        refresh();
                    }
                });
                return;
            }
            main.post(() -> {
                refreshing = false;
                apply(s);
                if (refreshAgain) {
                    refreshAgain = false;
                    refresh();
                }
            });
        });
    }

    /** Dữ liệu tải trên luồng nền, áp vào Repo trên luồng chính một lần. */
    private static final class Snapshot {
        List<Ledger> ledgers;
        Ledger ledger;
        Ledger fund;
        Profile me;
        List<Category> categories = new ArrayList<>();
        List<Transaction> transactions = new ArrayList<>();
        long balance;
        long budget;
        long[] yearExpense = new long[12];
        long[] yearIncome = new long[12];
        Map<String, Long> monthlyExpense = new LinkedHashMap<>();
        List<vn.linhdo.qlct.data.model.ForecastMonth> forecastMonths = new ArrayList<>();
        long sharedBalance;
        long sharedTarget;
        Map<String, Long> contributions = new LinkedHashMap<>();
        List<SharedActivity> sharedActivity = new ArrayList<>();
        List<ExpenseRequest> pendingRequests = new ArrayList<>();
        List<MemberSummary> members = new ArrayList<>();
        boolean moreOnServer;
        int unread;
    }

    private Snapshot load() throws ApiException {
        Snapshot s = new Snapshot();
        LedgerRepository ledgerRepo = deps.ledgers();
        s.ledgers = ledgerRepo.refresh();
        // Sổ cá nhân luôn là sổ cá nhân riêng biệt
        for (Ledger l : s.ledgers) {
            if (!l.isShared()) {
                s.ledger = l;
                break;
            }
        }
        if (s.ledger == null && !s.ledgers.isEmpty()) {
            s.ledger = s.ledgers.get(0);
        }

        // Quỹ chung đang xem ở trang Quản lý quỹ
        String prevFundId = fund != null ? fund.id : null;
        if (prevFundId != null) {
            for (Ledger l : s.ledgers) {
                if (l.isShared() && l.id.equals(prevFundId)) {
                    s.fund = l;
                    break;
                }
            }
        }
        if (s.fund == null) {
            for (Ledger l : s.ledgers) {
                if (l.isShared()) {
                    s.fund = l;
                    break;
                }
            }
        }
        s.me = deps.profiles().me(true);

        LocalDate today = DateUtils.today();
        if (s.ledger != null) {
            String id = s.ledger.id;
            s.categories = deps.categories().categories(id);
            Map<String, Category> byId = new HashMap<>();
            for (Category c : s.categories) byId.put(c.id, c);

            TransactionRepository.Filter f = new TransactionRepository.Filter();
            f.limit = listLimit;
            List<vn.linhdo.qlct.data.model.Transaction> recent = deps.transactions().list(id, f);
            s.moreOnServer = recent.size() >= f.limit;
            // Bảo đảm đủ dữ liệu cho tháng hiện tại và 14 ngày gần nhất (so 2 tuần) dù danh sách vượt listLimit.
            TransactionRepository.Filter month = new TransactionRepository.Filter();
            month.from = today.withDayOfMonth(1).isBefore(today.minusDays(13)) ? today.withDayOfMonth(1) : today.minusDays(13);
            month.to = today;
            month.limit = 1000;
            List<vn.linhdo.qlct.data.model.Transaction> monthRows = deps.transactions().list(id, month);
            Map<String, vn.linhdo.qlct.data.model.Transaction> merged = new LinkedHashMap<>();
            for (vn.linhdo.qlct.data.model.Transaction t : recent) merged.put(t.id, t);
            for (vn.linhdo.qlct.data.model.Transaction t : monthRows) merged.put(t.id, t);
            for (vn.linhdo.qlct.data.model.Transaction t : merged.values()) s.transactions.add(toUi(t, byId, s.ledger));

            // Tải thêm giao dịch các quỹ để hiển thị ở Sổ giao dịch (có nhãn Quỹ riêng)
            if (s.ledgers != null) {
                for (Ledger l : s.ledgers) {
                    if (l.isShared()) {
                        try {
                            TransactionRepository.Filter ff = new TransactionRepository.Filter();
                            ff.limit = 40;
                            List<vn.linhdo.qlct.data.model.Transaction> fundRows = deps.transactions().list(l.id, ff);
                            for (vn.linhdo.qlct.data.model.Transaction t : fundRows) {
                                s.transactions.add(toUi(t, byId, l));
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            }

            Balance b = deps.ledgers().balance(id);
            long fundContributions = 0;
            for (Transaction t : s.transactions) {
                if (t.isContribution()) {
                    fundContributions += t.amount;
                }
            }
            s.balance = b.balance - fundContributions;
            for (BudgetStatus st : deps.stats().budgetStatus(id, today.withDayOfMonth(1))) {
                if (st.categoryId == null) s.budget = st.amount;
            }
            LocalDate from = today.minusMonths(11).withDayOfMonth(1);
            if (from.getYear() == today.getYear()) from = LocalDate.of(today.getYear(), 1, 1);
            for (PeriodStat p : deps.stats().byPeriod(id, "month", from, today.withDayOfMonth(today.lengthOfMonth()))) {
                if (p.bucket == null || p.bucket.length() < 7) continue;
                s.monthlyExpense.put(p.bucket.substring(0, 7), p.expense);
                if (!p.bucket.startsWith(String.valueOf(today.getYear()))) continue;
                int m = monthIndex(p.bucket);
                if (m < 0) continue;
                s.yearExpense[m] = p.expense;
                s.yearIncome[m] = p.income;
            }
            try {
                s.forecastMonths = deps.insights().forecastMonths(id);
            } catch (ApiException e) {
                if (e.isNetwork()) throw e;
            }
        }

        if (s.fund != null) {
            s.sharedBalance = deps.ledgers().balance(s.fund.id).balance;
            s.sharedTarget = s.fund.monthlyGoal == null ? 0 : s.fund.monthlyGoal;
            for (MemberSummary m : deps.ledgers().memberSummary(s.fund.id, LocalDate.of(2000, 1, 1), today)) {
                if (m.leftAt != null && m.contribution == 0) continue;
                if (m.leftAt == null) s.members.add(m);
                String name = m.displayName == null || m.displayName.trim().isEmpty() ? "Thành viên" : m.displayName.trim();
                s.contributions.put(name, s.contributions.getOrDefault(name, 0L) + m.contribution);
            }
            TransactionRepository.Filter ff = new TransactionRepository.Filter();
            ff.limit = 20;
            for (vn.linhdo.qlct.data.model.Transaction t : deps.transactions().list(s.fund.id, ff)) {
                s.sharedActivity.add(toActivity(t));
            }
            try {
                s.pendingRequests = deps.requests().list(s.fund.id, ExpenseRequest.PENDING);
            } catch (ApiException e) {
                // Backend chưa có bảng duyệt chi (migration 20261021000100 chưa áp): vẫn hiện phần còn lại.
                if (e.isNetwork()) throw e;
            }
        }
        s.unread = deps.notifications().refreshUnread();
        return s;
    }

    private void apply(Snapshot s) {
        ledgers = s.ledgers == null ? new ArrayList<>() : s.ledgers;
        ledger = s.ledger;
        fund = s.fund;
        me = s.me;
        categories = s.categories;
        transactions = s.transactions;
        balance = s.balance;
        budget = s.budget;
        yearExpense = s.yearExpense;
        yearIncome = s.yearIncome;
        monthlyExpense = s.monthlyExpense;
        forecastMonths = s.forecastMonths;
        sharedBalance = s.sharedBalance;
        sharedTarget = s.sharedTarget;
        contributions = s.contributions;
        sharedActivity = s.sharedActivity;
        pendingRequests = s.pendingRequests;
        members = s.members;
        moreOnServer = s.moreOnServer;
        unreadCount = s.unread;
        notificationsRead = s.unread == 0;

        if (me != null) {
            pushEnabled = pref(me, "push");
            emailEnabled = pref(me, "email");
            anomalyEnabled = pref(me, "anomaly");
            weeklyEnabled = pref(me, "weekly_digest");
            threshold = me.budgetAlertPct == null ? 80 : me.budgetAlertPct;
            emailAddress = me.notifyEmail != null ? me.notifyEmail : (me.email == null ? "" : me.email);
        }
        sharedSettings = new LinkedHashMap<>();
        sharedSettings.put("adminApproval", fund != null && fund.approvalThreshold != null);
        sharedSettings.put("notifyAll", me == null || pref(me, "fund_tx"));
        sharedSettings.put("memberInvite", fund != null && fund.membersCanInvite);

        loading = false;
        offline = false;
        notifyChanged();
    }

    private static boolean pref(Profile p, String key) {
        JsonObject prefs = p.notifyPrefs;
        return prefs == null || !prefs.has(key) || prefs.get(key).isJsonNull() || prefs.get(key).getAsBoolean();
    }

    private static int monthIndex(String bucket) {
        if (bucket == null || bucket.length() < 7) return -1;
        try {
            return Integer.parseInt(bucket.substring(5, 7)) - 1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Giao dịch server → mẫu của giao diện (tên danh mục, ngày ISO, giờ HH:mm, nguồn hiển thị). */
    private static Transaction toUi(vn.linhdo.qlct.data.model.Transaction t, Map<String, Category> categories) {
        return toUi(t, categories, null);
    }

    private static Transaction toUi(vn.linhdo.qlct.data.model.Transaction t, Map<String, Category> categories, @Nullable Ledger ledger) {
        Category c = t.category != null ? t.category : categories.get(t.categoryId);
        String catName = c == null ? "Khác" : vn.linhdo.qlct.nep.util.TextFixer.fixCategory(c.name, c.icon);
        String type = vn.linhdo.qlct.data.model.Transaction.INCOME.equals(t.type) ? "income" : t.type;
        String title = vn.linhdo.qlct.nep.util.TextFixer.fixText(firstNonEmpty(t.merchantName, t.note, catName, "Giao dịch"));
        String note = t.merchantName != null && !t.merchantName.trim().isEmpty() ? vn.linhdo.qlct.nep.util.TextFixer.fixText(nullToEmpty(t.note)) : "";
        String lId = ledger != null ? ledger.id : t.ledgerId;
        String lName = ledger != null ? ledger.name : (t.ledgerId != null ? "Quỹ chung" : "Sổ cá nhân");
        boolean shared = ledger != null ? ledger.isShared() : (t.ledgerId != null && !t.ledgerId.equals(lId));
        return new Transaction(t.id, type, t.amount, title,
                catName, c == null ? null : c.icon,
                t.occurredOn, timeOf(t.occurredAt), note, sourceLabel(t.source),
                lId, lName, shared);
    }

    private static SharedActivity toActivity(vn.linhdo.qlct.data.model.Transaction t) {
        String who = t.creator != null && t.creator.displayName != null ? vn.linhdo.qlct.nep.util.TextFixer.fixText(t.creator.displayName) : "Thành viên";
        boolean contribution = vn.linhdo.qlct.data.model.Transaction.CONTRIBUTION.equals(t.type);
        String title = contribution
                ? who + " đóng góp"
                : vn.linhdo.qlct.nep.util.TextFixer.fixText(firstNonEmpty(t.merchantName, t.note, t.category == null ? null : t.category.name, "Khoản chi"));
        String time = timeOf(t.occurredAt);
        String meta = (contribution ? "Chuyển vào quỹ chung · " : who + " · ")
                + Dates.dayMonth(t.occurredOn) + (time.isEmpty() ? "" : ", " + time);
        long signed = vn.linhdo.qlct.data.model.Transaction.EXPENSE.equals(t.type) ? -t.amount : t.amount;
        return new SharedActivity(t.id, title, meta, signed);
    }

    private static String sourceLabel(String source) {
        if ("receipt".equals(source)) return "OCR";
        if ("transfer_slip".equals(source)) return "Bill chuyển khoản";
        return "Thủ công";
    }

    private static String timeOf(String occurredAt) {
        return occurredAt == null ? "" : DateUtils.time(occurredAt);
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) if (v != null && !v.trim().isEmpty()) return v.trim();
        return "";
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    // ------------------------------------------------------------------------------------------ đọc

    public List<Transaction> transactions() {
        return Collections.unmodifiableList(transactions);
    }

    public List<SharedActivity> sharedActivity() {
        return Collections.unmodifiableList(sharedActivity);
    }

    public Map<String, Long> contributions() {
        return Collections.unmodifiableMap(contributions);
    }

    public Map<String, Boolean> sharedSettings() {
        return Collections.unmodifiableMap(sharedSettings);
    }

    /** Yêu cầu duyệt chi đang chờ của quỹ (NEW-DESIGN-PLAN N4.1). */
    public List<ExpenseRequest> pendingRequests() {
        return Collections.unmodifiableList(pendingRequests);
    }

    /** Tên hiển thị của người đang đăng nhập; null khi chưa tải. */
    @Nullable
    public String displayName() {
        if (me == null || me.displayName == null || me.displayName.trim().isEmpty()) return null;
        return me.displayName.trim();
    }

    /** Thành viên hiện tại của quỹ, kèm vai trò và tổng đóng góp. */
    public List<MemberSummary> members() {
        return Collections.unmodifiableList(members);
    }

    @Nullable
    public String myId() {
        return me == null ? null : me.id;
    }

    /** Tên các thành viên quỹ (theo thứ tự tham gia). */
    public List<String> memberNames() {
        return new ArrayList<>(contributions.keySet());
    }

    public boolean isFundOwner() {
        return fund != null && fund.isOwner();
    }

    public Transaction find(String id) {
        for (Transaction transaction : transactions) {
            if (transaction.id.equals(id)) {
                return transaction;
            }
        }
        return null;
    }

    public List<Transaction> sorted() {
        List<Transaction> copy = new ArrayList<>(transactions);
        copy.sort((a, b) -> b.sortKey().compareTo(a.sortKey()));
        return copy;
    }

    public List<Transaction> recent(int limit) {
        List<Transaction> copy = sorted();
        List<Transaction> res = new ArrayList<>();
        for (Transaction t : copy) {
            if (!t.isShared || t.isContribution()) {
                res.add(t);
                if (res.size() >= limit) break;
            }
        }
        return res;
    }

    public List<Transaction> monthTransactions() {
        return monthTransactions(false);
    }

    public List<Transaction> monthTransactions(boolean includeShared) {
        List<Transaction> result = new ArrayList<>();
        String month = Dates.currentMonth();
        for (Transaction transaction : transactions) {
            if (!includeShared && transaction.isShared && !transaction.isContribution()) {
                continue;
            }
            if (transaction.date != null && transaction.date.startsWith(month)) {
                result.add(transaction);
            }
        }
        return result;
    }

    public long monthSpent() {
        long total = 0;
        for (Transaction transaction : monthTransactions(false)) {
            if (transaction.isExpense()) {
                total += transaction.amount;
            }
        }
        return total;
    }

    public long monthIncome() {
        long total = 0;
        for (Transaction transaction : monthTransactions(false)) {
            if (transaction.isIncome()) {
                total += transaction.amount;
            }
        }
        return total;
    }

    public long budgetRemaining() {
        return budget - monthSpent();
    }

    public int budgetPercent() {
        if (budget <= 0) {
            return 0;
        }
        return (int) Math.round(monthSpent() * 100d / budget);
    }

    /** Hạn mức chi an toàn hôm nay (UI-UPGRADE-PLAN U2.2). */
    public long safeToday() {
        return BudgetMath.safeToday(budget, monthSpent(), DateUtils.today());
    }

    /** Ước tính chi cả tháng nếu giữ nhịp hiện tại. */
    public long forecast() {
        return BudgetMath.projectMonth(monthSpent(), DateUtils.today());
    }

    /** Chi cho nhóm ăn uống 7 ngày gần nhất. */
    public long foodLastWeek() {
        long total = 0;
        WeekData week = week();
        for (Transaction transaction : transactions) {
            if (!transaction.isShared && transaction.isExpense() && week.isos.contains(transaction.date) && CategoryInfo.isFood(transaction)) {
                total += transaction.amount;
            }
        }
        return total;
    }

    public List<Slice> breakdown() {
        Map<String, Long> totals = new LinkedHashMap<>();
        Map<String, Transaction> sample = new HashMap<>();
        for (Transaction transaction : monthTransactions(false)) {
            if (!transaction.isExpense()) continue;
            String cat = transaction.isContribution() ? "Đóng góp quỹ" : transaction.category;
            totals.put(cat, totals.getOrDefault(cat, 0L) + transaction.amount);
            sample.putIfAbsent(cat, transaction);
        }
        List<Slice> slices = new ArrayList<>();
        for (Map.Entry<String, Long> entry : totals.entrySet()) {
            if (entry.getValue() > 0) {
                CategoryInfo info = "Đóng góp quỹ".equals(entry.getKey())
                        ? CategoryInfo.of("Thu khác")
                        : CategoryInfo.of(sample.get(entry.getKey()));
                slices.add(new Slice(entry.getKey(), entry.getValue(), info));
            }
        }
        slices.sort((a, b) -> Long.compare(b.value, a.value));
        return slices;
    }

    public Slice topCategory() {
        List<Slice> slices = breakdown();
        return slices.isEmpty() ? null : slices.get(0);
    }

    public WeekData week() {
        return WeekData.build(this);
    }

    /** Tên danh mục chi của sổ đang xem, theo thứ tự trên server. */
    public List<String> expenseCategories() {
        List<String> names = new ArrayList<>();
        for (Category c : categories) {
            if ("expense".equals(c.type)) names.add(c.name);
        }
        if (names.isEmpty()) return CategoryInfo.EXPENSE_CATEGORIES;
        return names;
    }

    /** Tên danh mục theo id (gợi ý của AI); null khi không thuộc sổ đang xem. */
    @Nullable
    public String categoryName(@Nullable String id) {
        if (id == null) return null;
        for (Category c : categories) if (c.id.equals(id)) return c.name;
        return null;
    }

    /** Tên danh mục thu của sổ đang xem. */
    public List<String> incomeCategories() {
        List<String> names = new ArrayList<>();
        for (Category c : categories) {
            if ("income".equals(c.type)) names.add(c.name);
        }
        if (names.isEmpty()) names.add("Thu nhập");
        return names;
    }

    public String monthLabel() {
        return String.format(Locale.getDefault(), "Tháng %d", DateUtils.today().getMonthValue());
    }

    public String percentLabel(int percent) {
        return percent + "%";
    }

    /** Chi của tháng {@code monthsAgo} tháng trước (0 = tháng này); tháng hiện tại lấy từ giao dịch đã tải. */
    public long monthExpense(int monthsAgo) {
        if (monthsAgo == 0) return monthSpent();
        String key = YearMonth.from(DateUtils.today()).minusMonths(monthsAgo).toString();
        return monthlyExpense.getOrDefault(key, 0L);
    }

    /** Có dữ liệu chi của tháng đó chưa (để biết tháng đầu tiên dùng app). */
    public boolean hasMonth(int monthsAgo) {
        if (monthsAgo == 0) return true;
        return monthlyExpense.containsKey(YearMonth.from(DateUtils.today()).minusMonths(monthsAgo).toString());
    }

    /** Dự báo chi 3 tháng tới của server (forecast_months): ngày cuối tháng + mức giữa / thấp / cao. */
    public List<vn.linhdo.qlct.data.model.ForecastMonth> forecastMonths() {
        return Collections.unmodifiableList(forecastMonths);
    }

    /** Tổng chi theo danh mục trong [from, to] (ISO, gồm cả hai đầu). */
    public Map<String, Long> expenseByCategory(String from, String to) {
        Map<String, Long> totals = new LinkedHashMap<>();
        for (Transaction t : transactions) {
            if ((t.isShared && !t.isContribution()) || !t.isExpense() || t.date == null || t.date.compareTo(from) < 0 || t.date.compareTo(to) > 0) continue;
            String cat = t.isContribution() ? "Đóng góp quỹ" : t.category;
            totals.put(cat, totals.getOrDefault(cat, 0L) + t.amount);
        }
        return totals;
    }

    /** Danh mục tăng mạnh nhất: 7 ngày gần nhất so với 7 ngày trước đó. */
    public static final class Growth {
        public final String category;
        public final long now;
        public final long before;

        Growth(String category, long now, long before) {
            this.category = category;
            this.now = now;
            this.before = before;
        }

        /** % tăng; -1 khi tuần trước chưa chi nhóm này. */
        public int percent() {
            return before <= 0 ? -1 : (int) Math.round((now - before) * 100d / before);
        }
    }

    @Nullable
    public Growth weekGrowth() {
        LocalDate today = DateUtils.today();
        Map<String, Long> now = expenseByCategory(today.minusDays(6).toString(), today.toString());
        Map<String, Long> before = expenseByCategory(today.minusDays(13).toString(), today.minusDays(7).toString());
        Growth best = null;
        for (Map.Entry<String, Long> e : now.entrySet()) {
            long b = before.getOrDefault(e.getKey(), 0L);
            long diff = e.getValue() - b;
            // Bỏ qua chênh lệch nhỏ (< 20.000 đ) để không báo động vì vài ly cà phê.
            if (diff < 20_000) continue;
            if (best == null || diff > best.now - best.before) best = new Growth(e.getKey(), e.getValue(), b);
        }
        return best;
    }

    /** Tổng chi 7 ngày trước tuần gần nhất (để so nhịp). */
    public long previousWeekSpent() {
        LocalDate today = DateUtils.today();
        long total = 0;
        for (long v : expenseByCategory(today.minusDays(13).toString(), today.minusDays(7).toString()).values()) total += v;
        return total;
    }

    /** Dữ liệu phân tích nặng hơn, tải khi mở tab Nếp AI: nhận xét tháng (AI, có cache), khoản bất thường 30 ngày. */
    public static final class AiData {
        @Nullable
        public vn.linhdo.qlct.data.repo.InsightRepository.MonthlyInsight insight;
        public List<vn.linhdo.qlct.data.model.Anomaly> anomalies = new ArrayList<>();
    }

    @Nullable
    private AiData aiCache;
    @Nullable
    private String aiCacheKey;

    public void loadAi(Consumer<AiData> onLoaded) {
        Ledger target = ledger;
        if (target == null) return;
        String key = target.id + ":" + DateUtils.today();
        if (aiCache != null && key.equals(aiCacheKey)) {
            onLoaded.accept(aiCache);
            return;
        }
        deps.executors().io(() -> {
            AiData data = new AiData();
            LocalDate today = DateUtils.today();
            try {
                data.anomalies = deps.insights().anomalies(target.id, today.minusDays(30), today);
            } catch (ApiException ignored) {
                // Không có bất thường thì thẻ ghi "không có gì bất thường".
            }
            try {
                data.insight = deps.insights().monthly(target.id, today);
            } catch (ApiException ignored) {
                // AI lỗi / hết lượt: phần gợi ý dựng từ số liệu.
            }
            main.post(() -> {
                aiCache = data;
                aiCacheKey = key;
                onLoaded.accept(data);
            });
        });
    }

    // ------------------------------------------------------------------------------------------ ghi

    /**
     * Thêm giao dịch do người dùng nhập. Khoản chi của thành viên trong quỹ có bật duyệt chi, từ ngưỡng trở lên, được
     * gửi thành yêu cầu duyệt thay vì ghi thẳng (server cũng chặn).
     */
    public void addTransaction(Transaction t) {
        addTransaction(null, t, null, null);
    }

    public void addTransaction(Transaction t, @Nullable List<vn.linhdo.qlct.data.model.TransactionItem> items,
                               @Nullable String attachmentId) {
        addTransaction(null, t, items, attachmentId);
    }

    public void addTransaction(@Nullable Ledger targetLedger, Transaction t, @Nullable List<vn.linhdo.qlct.data.model.TransactionItem> items,
                               @Nullable String attachmentId) {
        Ledger resolved = targetLedger != null ? targetLedger : personalLedger();
        if (resolved == null) resolved = ledger;
        if (resolved == null) {
            reportError("Chưa tải xong sổ — thử lại sau giây lát.");
            return;
        }
        final Ledger target = resolved;
        Category c = categoryFor(t);
        if (c == null) {
            reportError("Không tìm thấy danh mục \"" + t.category + "\".");
            return;
        }
        run(() -> {
            if (needsApproval(target, t)) {
                ExpenseRequest r = new ExpenseRequest();
                r.ledgerId = target.id;
                r.amount = t.amount;
                r.categoryId = c.id;
                r.occurredOn = t.date;
                r.occurredAt = occurredAt(t);
                r.note = emptyToNull(t.note);
                r.merchantName = emptyToNull(t.merchant);
                r.attachmentId = attachmentId;
                r.items = new ArrayList<>();
                if (items != null) {
                    for (vn.linhdo.qlct.data.model.TransactionItem it : items) {
                        ExpenseRequest.Item ri = new ExpenseRequest.Item();
                        ri.name = it.name;
                        ri.quantity = it.quantity;
                        ri.unitPrice = it.unitPrice;
                        r.items.add(ri);
                    }
                }
                deps.requests().submit(r);
                main.post(() -> reportError("Đã gửi chủ quỹ duyệt khoản chi này."));
                return;
            }
            vn.linhdo.qlct.data.model.Transaction row = new vn.linhdo.qlct.data.model.Transaction();
            row.ledgerId = target.id;
            row.type = t.isIncome() ? vn.linhdo.qlct.data.model.Transaction.INCOME : t.type;
            row.amount = t.amount;
            row.categoryId = c.id;
            row.occurredOn = t.date;
            row.occurredAt = occurredAt(t);
            row.note = emptyToNull(t.note);
            row.merchantName = emptyToNull(t.merchant);
            row.source = "OCR".equals(t.source) ? "receipt" : "manual";
            deps.transactions().create(row, items == null ? new ArrayList<>() : items, attachmentId);
        });
    }

    private static boolean needsApproval(Ledger target, Transaction t) {
        return target.isShared() && !target.isOwner() && t.isExpense()
                && target.approvalThreshold != null && t.amount >= target.approvalThreshold;
    }

    private static String occurredAt(Transaction t) {
        if (t.time == null || t.time.length() < 4 || t.date == null) return null;
        try {
            String[] hm = t.time.split(":");
            return DateUtils.timestamp(LocalDate.parse(t.date), Integer.parseInt(hm[0]), Integer.parseInt(hm[1]));
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private Category categoryFor(Transaction t) {
        String type = t.isIncome() ? "income" : t.type;
        Category fallback = null;
        for (Category c : categories) {
            if (!type.equals(c.type)) continue;
            if (c.name.equals(t.category)) return c;
            if (fallback == null || c.sortOrder > fallback.sortOrder) fallback = c;
        }
        // Danh mục chung của giao diện ("Thu nhập") không có trên server: dùng danh mục cuối cùng của loại (Khác / Thu khác).
        return fallback;
    }

    public void restoreTransaction(String id) {
        run(() -> deps.transactions().restore(id));
    }

    /** Lịch sử sửa của một giao dịch (F3.4), mới nhất trước. */
    public void history(String id, Consumer<List<vn.linhdo.qlct.data.model.Revision>> onLoaded) {
        deps.executors().io(() -> {
            try {
                List<vn.linhdo.qlct.data.model.Revision> rows = deps.transactions().history(id);
                main.post(() -> onLoaded.accept(rows));
            } catch (ApiException e) {
                main.post(() -> onLoaded.accept(new ArrayList<>()));
            }
        });
    }

    /** Giao dịch đã xoá mềm của sổ đang xem (tối đa 100, mới xoá trước theo ngày giao dịch). */
    public void loadDeleted(Consumer<List<Transaction>> onLoaded) {
        Ledger target = ledger;
        if (target == null) {
            onLoaded.accept(new ArrayList<>());
            return;
        }
        Map<String, Category> byId = new HashMap<>();
        for (Category c : categories) byId.put(c.id, c);
        deps.executors().io(() -> {
            List<Transaction> out = new ArrayList<>();
            try {
                TransactionRepository.Filter f = new TransactionRepository.Filter();
                f.deletedOnly = true;
                f.limit = 100;
                for (vn.linhdo.qlct.data.model.Transaction t : deps.transactions().list(target.id, f)) out.add(toUi(t, byId, target));
            } catch (ApiException e) {
                main.post(() -> reportError(e.getMessage()));
            }
            main.post(() -> onLoaded.accept(out));
        });
    }

    public boolean hasMoreTransactions() {
        return moreOnServer;
    }

    /** Tải thêm 300 giao dịch cũ hơn cho màn Giao dịch (NFR-3). */
    public void loadMoreTransactions() {
        listLimit += LIST_PAGE;
        refresh();
    }

    public void deleteTransaction(String id) {
        run(() -> deps.transactions().softDelete(id));
    }

    /** Ngân sách tổng của tháng (áp cho mọi tháng, DESIGN). */
    public void setBudget(long amount) {
        Ledger target = ledger;
        if (target == null) return;
        budget = amount;
        notifyChanged();
        run(() -> deps.stats().saveBudget(target.id, null, amount));
    }

    /** Người đang đăng nhập đóng góp vào quỹ chung ({@code member} chỉ để hiển thị trong bản prototype). */
    public void contribute(String member, long amount) {
        Ledger target = fund;
        if (target == null) {
            reportError("Bạn chưa tham gia quỹ chung nào.");
            return;
        }
        Category c = null;
        for (Category cat : categories(target)) if ("contribution".equals(cat.type)) c = cat;
        final Category category = c;
        run(() -> {
            Category cat = category;
            if (cat == null) {
                for (Category x : deps.categories().categories(target.id)) if ("contribution".equals(x.type)) cat = x;
            }
            if (cat == null) throw new ApiException(400, null, "Quỹ chưa có danh mục đóng góp.");
            vn.linhdo.qlct.data.model.Transaction row = new vn.linhdo.qlct.data.model.Transaction();
            row.ledgerId = target.id;
            row.type = vn.linhdo.qlct.data.model.Transaction.CONTRIBUTION;
            row.amount = amount;
            row.categoryId = cat.id;
            row.occurredOn = DateUtils.today().toString();
            row.source = "manual";
            deps.transactions().create(row, new ArrayList<>(), null);
        });
    }

    private List<Category> categories(Ledger target) {
        return ledger != null && target.id.equals(ledger.id) ? categories : Collections.emptyList();
    }

    public void setSharedSetting(String key, boolean value) {
        Ledger target = fund;
        if (target == null) return;
        sharedSettings.put(key, value);
        notifyChanged();
        switch (key) {
            case "adminApproval":
                run(() -> deps.ledgers().setApprovalThreshold(target.id, value ? DEFAULT_APPROVAL_THRESHOLD : null));
                break;
            case "memberInvite":
                run(() -> deps.ledgers().setMembersCanInvite(target.id, value));
                break;
            case "notifyAll":
                run(() -> deps.profiles().updatePref("fund_tx", value));
                break;
            default:
                break;
        }
    }

    /** Ngưỡng duyệt chi khi chủ quỹ bật công tắc (sửa được trong sheet cài đặt quỹ). */
    public static final long DEFAULT_APPROVAL_THRESHOLD = 1_000_000L;

    public void setApprovalThreshold(@Nullable Long amount) {
        Ledger target = fund;
        if (target == null) return;
        run(() -> deps.ledgers().setApprovalThreshold(target.id, amount));
    }

    public void reviewRequest(String requestId, boolean approve, @Nullable String note) {
        run(() -> deps.requests().review(requestId, approve, note));
    }

    public void setNotificationSetting(String key, boolean value) {
        switch (key) {
            case "push":
                pushEnabled = value;
                break;
            case "email":
                emailEnabled = value;
                break;
            case "anomaly":
                anomalyEnabled = value;
                break;
            case "weekly":
                weeklyEnabled = value;
                key = "weekly_digest";
                break;
            default:
                break;
        }
        final String pref = key;
        run(() -> deps.profiles().updatePref(pref, value));
    }

    public void setThreshold(int value) {
        threshold = value;
        run(() -> deps.profiles().setBudgetAlertPct(value));
    }

    public void setEmailAddress(String value) {
        emailAddress = value;
        run(() -> deps.profiles().setNotifyEmail(value));
    }

    public void markNotificationsRead() {
        notificationsRead = true;
        unreadCount = 0;
        notifyChanged();
        run(() -> deps.notifications().markAllRead());
    }

    /** Tạo quỹ chung mới rồi chuyển sang xem quỹ đó. */
    public void createFund(String name) {
        run(() -> deps.ledgers().select(deps.ledgers().createShared(name, null)));
    }

    /** Tham gia quỹ bằng mã mời; xong thì xem quỹ vừa vào. */
    public void joinFund(String code) {
        run(() -> {
            String id = deps.ledgers().acceptInvite(code.trim().toUpperCase(Locale.ROOT));
            for (Ledger l : deps.ledgers().refresh()) if (l.id.equals(id)) deps.ledgers().select(l);
        });
    }

    /** Tạo mã mời cho quỹ đang hiển thị; trả kết quả về luồng chính. */
    public void createInvite(Consumer<String> onCode) {
        Ledger target = fund;
        if (target == null) return;
        deps.executors().io(() -> {
            try {
                String code = deps.ledgers().createInvite(target.id).code;
                main.post(() -> onCode.accept(code));
            } catch (ApiException e) {
                main.post(() -> reportError(e.getMessage()));
            }
        });
    }

    public void cancelRequest(String requestId) {
        run(() -> deps.requests().cancel(requestId));
    }

    public void updateName(String name) {
        run(() -> deps.profiles().updateName(name));
    }

    public boolean aiConsent() {
        return me != null && me.aiConsentAt != null;
    }

    public void setAiConsent(boolean consent) {
        run(() -> deps.profiles().setAiConsent(consent));
    }

    /** Danh sách thông báo (mới nhất trước), tải khi mở màn Thông báo. */
    public void loadNotifications(Consumer<List<vn.linhdo.qlct.data.model.NotificationItem>> onLoaded) {
        deps.executors().io(() -> {
            try {
                List<vn.linhdo.qlct.data.model.NotificationItem> items = deps.notifications().list();
                main.post(() -> onLoaded.accept(items));
            } catch (ApiException e) {
                main.post(() -> {
                    reportError(e.getMessage());
                    onLoaded.accept(new ArrayList<>());
                });
            }
        });
    }

    /** Kết quả đọc hoá đơn: bản nháp của AI + ảnh đã tải lên (để gắn vào giao dịch khi lưu). */
    public static final class ScanResult {
        @Nullable
        public vn.linhdo.qlct.data.model.Extraction extraction;
        @Nullable
        public String attachmentId;
        /** Người dùng chưa đồng ý gửi ảnh cho AI (F1.2 AC2). */
        public boolean needsConsent;
        @Nullable
        public String error;
    }

    /** Nén ảnh, tải lên Storage của sổ đang xem, gọi extract-receipt. Chưa có consent thì dừng trước khi tải ảnh. */
    public void scanReceipt(android.content.ContentResolver resolver, android.net.Uri uri, Consumer<ScanResult> onDone) {
        Ledger target = ledger;
        ScanResult r = new ScanResult();
        if (target == null) {
            r.error = "Chưa tải xong sổ — thử lại sau giây lát.";
            onDone.accept(r);
            return;
        }
        deps.executors().io(() -> {
            try {
                if (!deps.profiles().hasAiConsent()) {
                    r.needsConsent = true;
                } else {
                    byte[] jpeg = vn.linhdo.qlct.core.ImageCompressor.compress(resolver, uri);
                    r.attachmentId = deps.attachments().upload(target.id, "receipt", jpeg).id;
                    r.extraction = deps.scans().extract(r.attachmentId, null);
                }
            } catch (ApiException e) {
                r.error = e.getMessage();
            } catch (java.io.IOException e) {
                r.error = "Không mở được ảnh.";
            }
            main.post(() -> onDone.accept(r));
        });
    }

    /** Đồng ý gửi ảnh cho AI rồi chạy tiếp {@code then} trên luồng chính. */
    public void grantAiConsent(Runnable then) {
        deps.executors().io(() -> {
            try {
                deps.profiles().setAiConsent(true);
                main.post(then);
            } catch (ApiException e) {
                main.post(() -> reportError(e.getMessage()));
            }
        });
    }

    /** Thêm khoản chi kèm ảnh sản phẩm (kind product_photo); ảnh tải lên trước rồi mới tạo giao dịch. */
    public void addTransactionWithPhoto(Transaction t, android.content.ContentResolver resolver, @Nullable android.net.Uri photo) {
        addTransactionWithPhoto(null, t, resolver, photo);
    }

    public void addTransactionWithPhoto(@Nullable Ledger targetLedger, Transaction t, android.content.ContentResolver resolver, @Nullable android.net.Uri photo) {
        Ledger target = targetLedger != null ? targetLedger : personalLedger();
        if (target == null) target = ledger;
        if (photo == null || target == null) {
            addTransaction(target, t, null, null);
            return;
        }
        final Ledger finalTarget = target;
        deps.executors().io(() -> {
            String attachmentId = null;
            try {
                byte[] jpeg = vn.linhdo.qlct.core.ImageCompressor.compress(resolver, photo);
                attachmentId = deps.attachments().upload(finalTarget.id, "product_photo", jpeg).id;
            } catch (ApiException | java.io.IOException e) {
                main.post(() -> reportError("Không tải được ảnh sản phẩm, giao dịch vẫn được lưu."));
            }
            String id = attachmentId;
            main.post(() -> addTransaction(finalTarget, t, null, id));
        });
    }

    /** Giá các món ở mọi cửa hàng (prices_for_items) để tối ưu đi chợ. */
    public void pricesForItems(List<String> items, Consumer<List<vn.linhdo.qlct.data.model.PriceResult>> onLoaded) {
        deps.executors().io(() -> {
            try {
                List<vn.linhdo.qlct.data.model.PriceResult> prices = deps.shopping().pricesForItems(items);
                main.post(() -> onLoaded.accept(prices));
            } catch (ApiException e) {
                main.post(() -> {
                    reportError(e.getMessage());
                    onLoaded.accept(new ArrayList<>());
                });
            }
        });
    }

    public void selectLedger(Ledger l) {
        deps.ledgers().select(l);
        ledger = l;
        if (l != null && l.isShared()) {
            fund = l;
        }
        transactions = new ArrayList<>();
        listLimit = LIST_PAGE;
        notifyChanged();
        refresh();
    }

    /** Danh sách tất cả quỹ chung người dùng đang tham gia. */
    public List<Ledger> sharedFunds() {
        List<Ledger> list = new ArrayList<>();
        for (Ledger l : ledgers) {
            if (l.isShared()) list.add(l);
        }
        return list;
    }

    /** Đổi quỹ đang xem ở tab Quỹ chung. */
    public void selectFund(Ledger f) {
        if (f == null || !f.isShared()) return;
        fund = f;
        notifyChanged();
        refresh();
    }

    /** Sổ cá nhân của người dùng (!isShared). */
    @Nullable
    public Ledger personalLedger() {
        for (Ledger l : ledgers) {
            if (!l.isShared()) return l;
        }
        return ledger != null && !ledger.isShared() ? ledger : null;
    }

    /** Rời quỹ chung. */
    public void leaveFund(String fundId) {
        run(() -> deps.ledgers().leave(fundId));
    }

    /** Xoá/giải tán quỹ chung (dành cho chủ quỹ). */
    public void deleteFund(String fundId) {
        run(() -> deps.ledgers().deleteShared(fundId));
    }

    /** Đặt / bỏ mục tiêu tháng của quỹ (null = bỏ mục tiêu). */
    public void setFundGoal(@Nullable Long goal) {
        Ledger target = fund;
        if (target == null) return;
        run(() -> deps.ledgers().setMonthlyGoal(target.id, goal));
    }

    /** Đổi tên quỹ. */
    public void renameFund(String name) {
        Ledger target = fund;
        if (target == null) return;
        run(() -> deps.ledgers().rename(target.id, name, target.description));
    }

    /** Ghi trên luồng nền; xong thì tải lại, lỗi thì báo và tải lại để bỏ thay đổi tạm. */
    private void run(IoTask task) {
        deps.executors().io(() -> {
            try {
                task.run();
            } catch (ApiException e) {
                main.post(() -> reportError(e.getMessage()));
            }
            main.post(this::refresh);
        });
    }

    private interface IoTask {
        void run() throws ApiException;
    }

    private void reportError(String message) {
        if (errorSink != null && message != null) errorSink.accept(message);
    }

    private static String emptyToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    // ------------------------------------------------------------------------------------------ kỳ báo cáo

    public PeriodData period(String key) {
        switch (key) {
            case "day":
                return dayPeriod();
            case "week":
                return weekPeriod();
            case "year":
                return yearPeriod();
            default:
                return monthPeriod();
        }
    }

    private PeriodData dayPeriod() {
        int[][] bins = {{0, 5}, {6, 11}, {12, 15}, {16, 19}, {20, 23}};
        String[] labels = {"0–5h", "6–11h", "12–15h", "16–19h", "20–23h"};
        long[] income = new long[labels.length];
        long[] expense = new long[labels.length];
        String today = Dates.today();
        for (Transaction transaction : transactions) {
            if ((transaction.isShared && !transaction.isContribution()) || !today.equals(transaction.date)) {
                continue;
            }
            int hour;
            try {
                hour = Integer.parseInt(transaction.time.substring(0, 2));
            } catch (Exception error) {
                hour = 12;
            }
            for (int i = 0; i < bins.length; i++) {
                if (hour >= bins[i][0] && hour <= bins[i][1]) {
                    if (transaction.isIncome()) {
                        income[i] += transaction.amount;
                    } else {
                        expense[i] += transaction.amount;
                    }
                }
            }
        }
        return new PeriodData(labels, income, expense,
                "Hôm nay · " + Dates.full(today), "Dòng tiền hôm nay", "Hôm nay", "hôm nay");
    }

    private PeriodData weekPeriod() {
        WeekData week = week();
        String range = Dates.dayMonth(week.isos.get(0)) + "–" + Dates.dayMonth(week.isos.get(week.isos.size() - 1));
        return new PeriodData(
                week.labels.toArray(new String[0]),
                week.incomes,
                week.expenses,
                "7 ngày · " + range,
                "Dòng tiền 7 ngày",
                "7 ngày",
                "7 ngày gần nhất");
    }

    private PeriodData yearPeriod() {
        LocalDate today = DateUtils.today();
        String[] labels = new String[12];
        for (int i = 0; i < 12; i++) {
            labels[i] = "T" + (i + 1);
        }
        int months = today.getMonthValue();
        return new PeriodData(labels, yearIncome.clone(), yearExpense.clone(),
                "Năm " + today.getYear(), "Dòng tiền năm " + today.getYear(), months + " tháng",
                months + " tháng đầu năm");
    }

    private PeriodData monthPeriod() {
        LocalDate today = DateUtils.today();
        int[][] bins = {{1, 7}, {8, 14}, {15, 21}, {22, 28}, {29, 31}};
        String[] labels = {"Tuần 1", "Tuần 2", "Tuần 3", "Tuần 4", "Tuần 5"};
        long[] income = new long[labels.length];
        long[] expense = new long[labels.length];
        for (Transaction transaction : monthTransactions()) {
            int day;
            try {
                day = Integer.parseInt(transaction.date.substring(8, 10));
            } catch (Exception error) {
                continue;
            }
            for (int i = 0; i < bins.length; i++) {
                if (day >= bins[i][0] && day <= bins[i][1]) {
                    if (transaction.isIncome()) {
                        income[i] += transaction.amount;
                    } else {
                        expense[i] += transaction.amount;
                    }
                }
            }
        }
        int m = today.getMonthValue();
        long prev = m > 1 ? yearExpense[m - 2] : 0;
        long now = yearExpense[m - 1];
        String delta = prev <= 0 ? "Tháng " + m
                : String.format(Locale.forLanguageTag("vi"), "%+.1f%%", (now - prev) * 100d / prev).replace('.', ',');
        return new PeriodData(labels, income, expense,
                "Tháng " + m + " · " + today.getYear(), "Dòng tiền tháng " + m, delta, "tháng " + m);
    }

    // ------------------------------------------------------------------------------------------ listener

    public void addListener(Runnable listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Runnable listener) {
        listeners.remove(listener);
    }

    public void notifyChanged() {
        for (Runnable listener : new ArrayList<>(listeners)) {
            listener.run();
        }
    }

    // ------------------------------------------------------------------------------------------ kiểu nhỏ

    public static final class Slice {
        public final String name;
        public final long value;
        public final CategoryInfo info;

        public Slice(String name, long value, CategoryInfo info) {
            this.name = name;
            this.value = value;
            this.info = info;
        }
    }

    public static final class PeriodData {
        public final String[] labels;
        public final long[] income;
        public final long[] expense;
        public final String kicker;
        public final String title;
        public final String delta;
        public final String rangeLabel;

        PeriodData(String[] labels, long[] income, long[] expense,
                   String kicker, String title, String delta, String rangeLabel) {
            this.labels = labels;
            this.income = income;
            this.expense = expense;
            this.kicker = kicker;
            this.title = title;
            this.delta = delta;
            this.rangeLabel = rangeLabel;
        }
    }

    public static final class WeekData {
        public final List<String> labels = new ArrayList<>();
        public final List<String> isos = new ArrayList<>();
        public long[] expenses;
        public long[] incomes;

        static WeekData build(Repo repo) {
            WeekData data = new WeekData();
            data.expenses = new long[7];
            data.incomes = new long[7];
            LocalDate end = DateUtils.today();
            for (int index = 6; index >= 0; index--) {
                String iso = end.minusDays(index).toString();
                data.isos.add(iso);
                data.labels.add(Dates.weekdayShort(iso));
            }
            for (int i = 0; i < data.isos.size(); i++) {
                for (Transaction transaction : repo.transactions) {
                    if ((transaction.isShared && !transaction.isContribution()) || !data.isos.get(i).equals(transaction.date)) {
                        continue;
                    }
                    if (transaction.isIncome()) {
                        data.incomes[i] += transaction.amount;
                    } else {
                        data.expenses[i] += transaction.amount;
                    }
                }
            }
            return data;
        }
    }

    /** Số ngày của tháng hiện tại (dùng cho nhãn biểu đồ dự báo). */
    public static int daysInCurrentMonth() {
        return YearMonth.from(DateUtils.today()).lengthOfMonth();
    }
}
