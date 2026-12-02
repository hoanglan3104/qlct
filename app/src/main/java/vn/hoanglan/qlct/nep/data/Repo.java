package vn.hoanglan.qlct.nep.data;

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
import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.core.AppExecutors;
import vn.hoanglan.qlct.core.DateUtils;
import vn.hoanglan.qlct.data.model.Balance;
import vn.hoanglan.qlct.data.model.BudgetStatus;
import vn.hoanglan.qlct.data.model.Category;
import vn.hoanglan.qlct.data.model.ExpenseRequest;
import vn.hoanglan.qlct.data.model.Ledger;
import vn.hoanglan.qlct.data.model.MemberSummary;
import vn.hoanglan.qlct.data.model.PeriodStat;
import vn.hoanglan.qlct.data.model.Profile;
import vn.hoanglan.qlct.data.repo.CategoryRepository;
import vn.hoanglan.qlct.data.repo.ExpenseRequestRepository;
import vn.hoanglan.qlct.data.repo.LedgerRepository;
import vn.hoanglan.qlct.data.repo.NotificationRepository;
import vn.hoanglan.qlct.data.repo.ProfileRepository;
import vn.hoanglan.qlct.data.repo.StatsRepository;
import vn.hoanglan.qlct.data.repo.TransactionRepository;
import vn.hoanglan.qlct.domain.BudgetMath;
import vn.hoanglan.qlct.nep.util.Dates;
import vn.hoanglan.qlct.nep.util.Money;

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

        vn.hoanglan.qlct.data.repo.InsightRepository insights();

        vn.hoanglan.qlct.data.repo.AttachmentRepository attachments();

        vn.hoanglan.qlct.data.repo.ScanRepository scans();

        vn.hoanglan.qlct.data.repo.ShoppingRepository shopping();

        vn.hoanglan.qlct.data.remote.TokenStore tokens();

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
    private List<vn.hoanglan.qlct.data.model.ForecastMonth> forecastMonths = new ArrayList<>();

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
    public boolean balanceChangeEmailEnabled = true;
    public boolean anomalyEnabled = true;
    public boolean weeklyEnabled = true;
    public boolean lowBalanceAlertEnabled = true;
    public long lowBalanceThreshold = 0L;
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
        List<vn.hoanglan.qlct.data.model.ForecastMonth> forecastMonths = new ArrayList<>();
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
            List<vn.hoanglan.qlct.data.model.Transaction> recent = deps.transactions().list(id, f);
            s.moreOnServer = recent.size() >= f.limit;
            // Tải đầy đủ dữ liệu 12 tháng gần nhất (bao gồm cả tháng 9 và các tháng trước) để biểu đồ và thống kê luôn đủ số liệu
            TransactionRepository.Filter historyFilter = new TransactionRepository.Filter();
            historyFilter.from = today.minusMonths(12).withDayOfMonth(1);
            historyFilter.to = today.plusDays(1);
            historyFilter.limit = 1000;
            List<vn.hoanglan.qlct.data.model.Transaction> historyRows = deps.transactions().list(id, historyFilter);
            Map<String, vn.hoanglan.qlct.data.model.Transaction> merged = new LinkedHashMap<>();
            for (vn.hoanglan.qlct.data.model.Transaction t : recent) merged.put(t.id, t);
            for (vn.hoanglan.qlct.data.model.Transaction t : historyRows) merged.put(t.id, t);
            Map<String, Transaction> uiTxMap = new LinkedHashMap<>();
            for (vn.hoanglan.qlct.data.model.Transaction t : merged.values()) {
                Transaction ui = toUi(t, byId, s.ledger);
                uiTxMap.put(ui.id, ui);
            }

            // Tải thêm giao dịch các quỹ để hiển thị ở Sổ giao dịch (có nhãn Quỹ riêng, tránh trùng lặp id)
            if (s.ledgers != null) {
                for (Ledger l : s.ledgers) {
                    if (l.isShared()) {
                        try {
                            Map<String, Category> fundCatById = new HashMap<>(byId);
                            for (Category fc : deps.categories().categories(l.id)) {
                                fundCatById.put(fc.id, fc);
                            }
                            TransactionRepository.Filter ff = new TransactionRepository.Filter();
                            ff.limit = 1000;
                            List<vn.hoanglan.qlct.data.model.Transaction> fundRows = deps.transactions().list(l.id, ff);
                            for (vn.hoanglan.qlct.data.model.Transaction t : fundRows) {
                                if (!uiTxMap.containsKey(t.id)) {
                                    uiTxMap.put(t.id, toUi(t, fundCatById, l));
                                }
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
            s.transactions.addAll(uiTxMap.values());

            Balance b = deps.ledgers().balance(id);
            if (s.ledger != null && s.ledger.isShared()) {
                s.balance = b.balance;
            } else {
                long myContributions = 0;
                for (Transaction t : s.transactions) {
                    if (t.isContribution()) {
                        if (s.me == null || t.createdBy == null || s.me.id.equals(t.createdBy)) {
                            myContributions += t.amount;
                        }
                    }
                }
                s.balance = b.balance - myContributions;
            }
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
            for (vn.hoanglan.qlct.data.model.Transaction t : deps.transactions().list(s.fund.id, ff)) {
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
            balanceChangeEmailEnabled = pref(me, "balance_change");
            anomalyEnabled = pref(me, "anomaly");
            weeklyEnabled = pref(me, "weekly_digest");
            lowBalanceAlertEnabled = pref(me, "low_balance_alert");
            lowBalanceThreshold = (me != null && me.notifyPrefs != null && me.notifyPrefs.has("low_balance_threshold") && !me.notifyPrefs.get("low_balance_threshold").isJsonNull()) ? me.notifyPrefs.get("low_balance_threshold").getAsLong() : 0L;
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
    private static Transaction toUi(vn.hoanglan.qlct.data.model.Transaction t, Map<String, Category> categories) {
        return toUi(t, categories, null);
    }

    private static Transaction toUi(vn.hoanglan.qlct.data.model.Transaction t, Map<String, Category> categories, @Nullable Ledger ledger) {
        Category c = t.category != null ? t.category : categories.get(t.categoryId);
        String catName = c == null ? "Khác" : vn.hoanglan.qlct.nep.util.TextFixer.fixCategory(c.name, c.icon);
        String type = vn.hoanglan.qlct.data.model.Transaction.INCOME.equals(t.type) ? "income" : t.type;
        String title = vn.hoanglan.qlct.nep.util.TextFixer.fixText(firstNonEmpty(t.merchantName, t.note, catName, "Giao dịch"));
        String note = t.merchantName != null && !t.merchantName.trim().isEmpty() ? vn.hoanglan.qlct.nep.util.TextFixer.fixText(nullToEmpty(t.note)) : "";
        String lId = ledger != null ? ledger.id : t.ledgerId;
        String lName = ledger != null ? ledger.name : (t.ledgerId != null ? "Quỹ chung" : "Sổ cá nhân");
        boolean shared = ledger != null ? ledger.isShared() : (t.ledgerId != null && !t.ledgerId.equals(lId));
        return new Transaction(t.id, type, t.amount, title,
                catName, c == null ? null : c.icon,
                t.occurredOn, timeOf(t.occurredAt), note, sourceLabel(t.source),
                lId, lName, shared, t.createdBy);
    }

    private static SharedActivity toActivity(vn.hoanglan.qlct.data.model.Transaction t) {
        String who = t.creator != null && t.creator.displayName != null ? vn.hoanglan.qlct.nep.util.TextFixer.fixText(t.creator.displayName) : "Thành viên";
        boolean contribution = vn.hoanglan.qlct.data.model.Transaction.CONTRIBUTION.equals(t.type);
        String title = contribution
                ? who + " đóng góp"
                : vn.hoanglan.qlct.nep.util.TextFixer.fixText(firstNonEmpty(t.merchantName, t.note, t.category == null ? null : t.category.name, "Khoản chi"));
        String time = timeOf(t.occurredAt);
        String meta = (contribution ? "Chuyển vào quỹ chung · " : who + " · ")
                + Dates.dayMonth(t.occurredOn) + (time.isEmpty() ? "" : ", " + time);
        long signed = vn.hoanglan.qlct.data.model.Transaction.EXPENSE.equals(t.type) ? -t.amount : t.amount;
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

    public boolean isViewingSharedFund() {
        return ledger != null && ledger.isShared();
    }

    public boolean isMyPersonalOrContribution(Transaction t) {
        if (t == null) return false;
        if (!t.isShared) return true;
        if (t.isContribution() || "expense".equals(t.type)) {
            return me == null || t.createdBy == null || me.id.equals(t.createdBy);
        }
        return false;
    }

    public boolean affectsPersonalBalance(Transaction t) {
        if (t == null) return false;
        if (!t.isShared) return true;
        return t.isContribution() && (me == null || t.createdBy == null || me.id.equals(t.createdBy));
    }

    public boolean belongsToCurrentLedger(Transaction t) {
        if (t == null) return false;
        if (isViewingSharedFund()) {
            if (ledger != null && ledger.id != null) {
                return ledger.id.equals(t.ledgerId);
            }
            return t.isShared;
        } else {
            if (!t.isShared) return true;
            if (t.isContribution() || "expense".equals(t.type)) {
                if (me != null && t.createdBy != null) {
                    return me.id.equals(t.createdBy);
                }
                return true;
            }
            return false;
        }
    }

    public boolean isTxIncome(Transaction t) {
        if (t == null) return false;
        if (isViewingSharedFund()) {
            return t.isContribution() || "income".equals(t.type);
        } else {
            return "income".equals(t.type);
        }
    }

    public boolean isTxExpense(Transaction t) {
        if (t == null) return false;
        if (isViewingSharedFund()) {
            return "expense".equals(t.type);
        } else {
            return "expense".equals(t.type) || t.isContribution();
        }
    }

    public long currentDisplayBalance() {
        if (isViewingSharedFund()) {
            return sharedBalance;
        } else {
            return balance;
        }
    }

    public List<Transaction> recent(int limit) {
        List<Transaction> copy = sorted();
        List<Transaction> res = new ArrayList<>();
        for (Transaction t : copy) {
            if (belongsToCurrentLedger(t)) {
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
        return monthTransactions(DateUtils.today().getYear(), DateUtils.today().getMonthValue(), includeShared);
    }

    public long monthSpent() {
        return monthSpent(DateUtils.today().getYear(), DateUtils.today().getMonthValue());
    }

    public long monthIncome() {
        return monthIncome(DateUtils.today().getYear(), DateUtils.today().getMonthValue());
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
        return topCategory(DateUtils.today().getYear(), DateUtils.today().getMonthValue());
    }

    public Slice topCategory(int year, int month) {
        List<Slice> slices = breakdownForMonth(year, month);
        return slices.isEmpty() ? null : slices.get(0);
    }

    public WeekData week() {
        return WeekData.build(this);
    }

    public WeekData weekForMonth(int year, int month) {
        return WeekData.buildForMonth(this, year, month);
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

    /** Chi của tháng {@code monthsAgo} tháng trước (0 = tháng này); kết hợp đồng bộ server và giao dịch thực tế đã tải. */
    public long monthExpense(int monthsAgo) {
        YearMonth ym = YearMonth.from(DateUtils.today()).minusMonths(monthsAgo);
        String key = ym.toString();
        long fromServer = monthlyExpense.getOrDefault(key, 0L);
        long fromLocal = monthSpent(ym.getYear(), ym.getMonthValue());
        return Math.max(fromServer, fromLocal);
    }

    /** Có dữ liệu chi của tháng đó chưa (để biết tháng đầu tiên dùng app). */
    public boolean hasMonth(int monthsAgo) {
        YearMonth ym = YearMonth.from(DateUtils.today()).minusMonths(monthsAgo);
        return monthlyExpense.containsKey(ym.toString()) || monthSpent(ym.getYear(), ym.getMonthValue()) > 0;
    }

    /** Dự báo chi 3 tháng tới của server (forecast_months): ngày cuối tháng + mức giữa / thấp / cao. */
    public List<vn.hoanglan.qlct.data.model.ForecastMonth> forecastMonths() {
        return Collections.unmodifiableList(forecastMonths);
    }

    /** Tổng chi theo danh mục trong [from, to] (ISO, gồm cả hai đầu). */
    public Map<String, Long> expenseByCategory(String from, String to) {
        Map<String, Long> totals = new LinkedHashMap<>();
        for (Transaction t : transactions) {
            if (!isMyPersonalOrContribution(t) || !t.isExpense() || t.date == null || t.date.compareTo(from) < 0 || t.date.compareTo(to) > 0) continue;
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
        return previousWeekSpentForMonth(DateUtils.today().getYear(), DateUtils.today().getMonthValue());
    }

    public long previousWeekSpentForMonth(int year, int month) {
        LocalDate today = DateUtils.today();
        LocalDate end;
        if (year == today.getYear() && month == today.getMonthValue()) {
            end = today;
        } else {
            int len = java.time.YearMonth.of(year, month).lengthOfMonth();
            end = LocalDate.of(year, month, len);
        }
        long total = 0;
        for (long v : expenseByCategory(end.minusDays(13).toString(), end.minusDays(7).toString()).values()) total += v;
        return total;
    }

    /** Dữ liệu phân tích nặng hơn, tải khi mở tab Nếp AI: nhận xét tháng (AI, có cache), khoản bất thường 30 ngày. */
    public static final class AiData {
        @Nullable
        public vn.hoanglan.qlct.data.repo.InsightRepository.MonthlyInsight insight;
        public List<vn.hoanglan.qlct.data.model.Anomaly> anomalies = new ArrayList<>();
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

    public void addTransaction(Transaction t, @Nullable List<vn.hoanglan.qlct.data.model.TransactionItem> items,
                               @Nullable String attachmentId) {
        addTransaction(null, t, items, attachmentId);
    }

    public void addTransaction(@Nullable Ledger targetLedger, Transaction t, @Nullable List<vn.hoanglan.qlct.data.model.TransactionItem> items,
                               @Nullable String attachmentId) {
        Ledger resolved = targetLedger != null ? targetLedger : personalLedger();
        if (resolved == null) resolved = ledger;
        if (resolved == null) {
            reportError("Chưa tải xong sổ — thử lại sau giây lát.");
            return;
        }
        final Ledger target = resolved;
        run(() -> {
            Category c = categoryFor(target, t);
            if (c == null) {
                throw new ApiException(400, null, "Không tìm thấy danh mục \"" + t.category + "\".");
            }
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
                    for (vn.hoanglan.qlct.data.model.TransactionItem it : items) {
                        ExpenseRequest.Item ri = new ExpenseRequest.Item();
                        ri.name = it.name;
                        ri.quantity = it.quantity;
                        ri.unitPrice = it.unitPrice;
                        r.items.add(ri);
                    }
                }
                deps.requests().submit(r);
                main.post(() -> {
                    reportError("Đã gửi yêu cầu tới chủ quỹ để xác nhận / duyệt chi.");
                    refresh();
                });
                return;
            }
            vn.hoanglan.qlct.data.model.Transaction row = new vn.hoanglan.qlct.data.model.Transaction();
            row.ledgerId = target.id;
            row.type = t.isIncome() ? vn.hoanglan.qlct.data.model.Transaction.INCOME : t.type;
            row.amount = t.amount;
            row.categoryId = c.id;
            row.occurredOn = t.date;
            row.occurredAt = occurredAt(t);
            row.note = emptyToNull(t.note);
            row.merchantName = emptyToNull(t.merchant);
            row.source = "OCR".equals(t.source) ? "receipt" : "manual";
            if (!t.isIncome() && t.merchant != null && !t.merchant.trim().isEmpty()) {
                String loc = extractLocationFromNote(t.note);
                vn.hoanglan.qlct.data.model.Store store = findOrCreateStore(t.merchant.trim(), loc);
                if (store != null) {
                    row.storeId = store.id;
                }
            }
            vn.hoanglan.qlct.data.model.Transaction created = deps.transactions().create(row, items == null ? new ArrayList<>() : items, attachmentId);
            sendBalanceChangeEmail(target, t, c, created != null ? created.id : null);
        });
    }

    private vn.hoanglan.qlct.data.model.Store findOrCreateStore(String name, @Nullable String address) {
        try {
            List<vn.hoanglan.qlct.data.model.Store> existing = deps.shopping().stores();
            for (vn.hoanglan.qlct.data.model.Store s : existing) {
                if (s.name != null && s.name.trim().equalsIgnoreCase(name.trim())) {
                    return s;
                }
            }
            return deps.shopping().createStore(name.trim(), address);
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private static String extractLocationFromNote(@Nullable String note) {
        if (note == null) return null;
        int idx = note.indexOf("📍");
        if (idx >= 0) {
            String sub = note.substring(idx + 1).trim();
            int nl = sub.indexOf('\n');
            if (nl >= 0) sub = sub.substring(0, nl).trim();
            return sub.isEmpty() ? null : sub;
        }
        return null;
    }

    public String topPlacesHabit() {
        Map<String, Integer> counts = new HashMap<>();
        Map<String, Long> amounts = new HashMap<>();
        for (Transaction t : transactions) {
            if (t.isExpense() && t.merchant != null && !t.merchant.trim().isEmpty()) {
                String place = t.merchant.trim();
                counts.put(place, counts.getOrDefault(place, 0) + 1);
                amounts.put(place, amounts.getOrDefault(place, 0L) + t.amount);
            }
        }
        if (counts.isEmpty()) return "";
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(list.size(), 3);
        for (int i = 0; i < limit; i++) {
            if (i > 0) sb.append(", ");
            Map.Entry<String, Integer> entry = list.get(i);
            sb.append(entry.getKey()).append(" (").append(entry.getValue()).append(" lần - ")
              .append(Money.format(amounts.getOrDefault(entry.getKey(), 0L))).append(")");
        }
        return sb.toString();
    }

    public void getTransactionDetail(String id, Consumer<vn.hoanglan.qlct.data.model.Transaction> onLoaded) {
        deps.executors().io(() -> {
            try {
                vn.hoanglan.qlct.data.model.Transaction t = deps.transactions().get(id);
                main.post(() -> onLoaded.accept(t));
            } catch (Exception e) {
                main.post(() -> onLoaded.accept(null));
            }
        });
    }

    public static boolean needsApproval(Ledger target, Transaction t) {
        if (target == null || !target.isShared() || target.isOwner() || !t.isExpense()) {
            return false;
        }
        // Thành viên tiêu tiền từ quỹ chung: MỌI khoản chi đều bắt buộc cần chủ quỹ duyệt chi
        return true;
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
    private Category categoryFor(@Nullable Ledger target, Transaction t) {
        String type = t.isContribution() ? "contribution" : (t.isIncome() ? "income" : t.type);
        Category fallback = null;
        if (target == null || (ledger != null && target.id.equals(ledger.id))) {
            for (Category c : categories) {
                if (!type.equals(c.type)) continue;
                if (c.name.equalsIgnoreCase(t.category)) return c;
                if (fallback == null || c.sortOrder > fallback.sortOrder) fallback = c;
            }
            if (fallback != null) return fallback;
        }

        try {
            String lid = target != null ? target.id : (ledger != null ? ledger.id : "");
            if (!lid.isEmpty()) {
                List<Category> all = deps.categories().categories(lid);
                for (Category c : all) {
                    if (!type.equals(c.type)) continue;
                    if (c.name.equalsIgnoreCase(t.category)) return c;
                    if (fallback == null || c.sortOrder > fallback.sortOrder) fallback = c;
                }
            }
        } catch (Exception ignored) {
        }
        if (fallback != null) return fallback;

        for (Category c : categories) {
            if (type.equals(c.type)) return c;
        }
        return categories.isEmpty() ? null : categories.get(0);
    }

    public void restoreTransaction(String id) {
        run(() -> deps.transactions().restore(id));
    }

    /** Lịch sử sửa của một giao dịch (F3.4), mới nhất trước. */
    public void history(String id, Consumer<List<vn.hoanglan.qlct.data.model.Revision>> onLoaded) {
        deps.executors().io(() -> {
            try {
                List<vn.hoanglan.qlct.data.model.Revision> rows = deps.transactions().history(id);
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
                for (vn.hoanglan.qlct.data.model.Transaction t : deps.transactions().list(target.id, f)) out.add(toUi(t, byId, target));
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
        Transaction existing = find(id);
        run(() -> {
            deps.transactions().softDelete(id);
            if (existing != null) {
                Ledger target = existing.ledgerId != null ? findLedger(existing.ledgerId) : personalLedger();
                if (target == null) target = ledger;
                if (target != null) {
                    sendBalanceChangeEmail(target, existing, null, null, true);
                }
            }
        });
    }

    public void updateTransaction(Transaction t) {
        if (t == null) return;
        run(() -> {
            Ledger target = t.ledgerId != null ? findLedger(t.ledgerId) : personalLedger();
            if (target == null) target = ledger;
            Category c = categoryFor(target, t);
            vn.hoanglan.qlct.data.model.Transaction row = new vn.hoanglan.qlct.data.model.Transaction();
            row.id = t.id;
            row.type = t.isContribution() ? vn.hoanglan.qlct.data.model.Transaction.CONTRIBUTION
                    : (t.isIncome() ? vn.hoanglan.qlct.data.model.Transaction.INCOME : t.type);
            row.amount = t.amount;
            if (c != null) row.categoryId = c.id;
            row.occurredOn = t.date;
            row.occurredAt = occurredAt(t);
            row.note = emptyToNull(t.note);
            row.merchantName = emptyToNull(t.merchant);
            deps.transactions().update(row, null);
            if (target != null) {
                sendBalanceChangeEmail(target, t, c, t.id);
            }
        });
    }

    /** Số dư đầu kỳ của tháng (bằng số dư tích lũy cuối tháng trước mang sang). */
    public long openingBalance(int year, int month) {
        java.time.YearMonth prev = java.time.YearMonth.of(year, month).minusMonths(1);
        return cumulativeBalance(prev.getYear(), prev.getMonthValue());
    }

    /** Ngân sách tổng của tháng (áp cho mọi tháng, DESIGN). */
    public void setBudget(long amount) {
        setBudgetForMonth(DateUtils.today().getYear(), DateUtils.today().getMonthValue(), amount, true);
    }

    private final Map<String, Long> monthlyBudgets = new HashMap<>();

    public long getBudgetForMonth(int year, int month) {
        String key = String.format(Locale.US, "%04d_%02d", year, month);
        Long b = monthlyBudgets.get(key);
        if (b != null && b > 0) return b;
        return budget;
    }

    public void setBudgetForMonth(int year, int month, long amount, boolean applyToAll) {
        Ledger target = ledger;
        if (target == null) return;
        String key = String.format(Locale.US, "%04d_%02d", year, month);
        monthlyBudgets.put(key, amount);
        if (applyToAll || (year == DateUtils.today().getYear() && month == DateUtils.today().getMonthValue())) {
            budget = amount;
        }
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
            vn.hoanglan.qlct.data.model.Transaction row = new vn.hoanglan.qlct.data.model.Transaction();
            row.ledgerId = target.id;
            row.type = vn.hoanglan.qlct.data.model.Transaction.CONTRIBUTION;
            row.amount = amount;
            row.categoryId = cat.id;
            row.occurredOn = DateUtils.today().toString();
            row.occurredAt = java.time.OffsetDateTime.now(DateUtils.VN).toString();
            row.source = "manual";
            vn.hoanglan.qlct.data.model.Transaction created = deps.transactions().create(row, new ArrayList<>(), null);
            Transaction uiTx = new Transaction(
                    created != null ? created.id : "",
                    "contribution",
                    amount,
                    "Đóng góp quỹ " + target.name,
                    cat.name,
                    cat.icon,
                    row.occurredOn,
                    Dates.nowTime(),
                    "",
                    "Thủ công",
                    target.id,
                    target.name,
                    true,
                    myId()
            );
            sendBalanceChangeEmail(target, uiTx, cat, created != null ? created.id : null);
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
            case "balance_change":
                balanceChangeEmailEnabled = value;
                break;
            case "anomaly":
                anomalyEnabled = value;
                break;
            case "low_balance_alert":
                lowBalanceAlertEnabled = value;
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

    public void setLowBalanceThreshold(long threshold) {
        lowBalanceThreshold = threshold;
        run(() -> deps.profiles().updatePrefLong("low_balance_threshold", threshold));
        notifyChanged();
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
    public void loadNotifications(Consumer<List<vn.hoanglan.qlct.data.model.NotificationItem>> onLoaded) {
        deps.executors().io(() -> {
            try {
                List<vn.hoanglan.qlct.data.model.NotificationItem> items = deps.notifications().list();
                fixBalanceChangeNotifications(items);
                main.post(() -> onLoaded.accept(items));
            } catch (ApiException e) {
                main.post(() -> {
                    reportError(e.getMessage());
                    onLoaded.accept(new ArrayList<>());
                });
            }
        });
    }

    private void fixBalanceChangeNotifications(List<vn.hoanglan.qlct.data.model.NotificationItem> items) {
        if (items == null || items.isEmpty()) return;
        boolean hasBalanceChange = false;
        for (vn.hoanglan.qlct.data.model.NotificationItem n : items) {
            if ("balance_change".equals(n.kind)) {
                hasBalanceChange = true;
                break;
            }
        }
        if (!hasBalanceChange) return;

        Map<String, List<vn.hoanglan.qlct.data.model.Transaction>> txByLedger = new HashMap<>();
        List<vn.hoanglan.qlct.data.model.Transaction> allSharedTx = new ArrayList<>();
        try {
            if (ledgers != null) {
                for (Ledger l : ledgers) {
                    TransactionRepository.Filter f = new TransactionRepository.Filter();
                    f.limit = 1000;
                    List<vn.hoanglan.qlct.data.model.Transaction> rows = deps.transactions().list(l.id, f);
                    txByLedger.put(l.id, rows);
                    if (l.isShared()) {
                        allSharedTx.addAll(rows);
                    }
                }
            }
        } catch (Exception ignored) {
        }

        String uid = myId();
        for (vn.hoanglan.qlct.data.model.NotificationItem n : items) {
            if (!"balance_change".equals(n.kind) || n.body == null) continue;

            if (n.createdAt != null) {
                try {
                    String vnTime = DateUtils.displayDateTime(n.createdAt);
                    n.body = n.body.replaceAll("(?m)^Thời gian: .*$", "Thời gian: " + vnTime);
                } catch (Exception ignored) {
                }
            }

            if (n.ledgerId == null) continue;
            Ledger target = findLedger(n.ledgerId);
            if (target == null) continue;

            String txType = n.payload != null && n.payload.has("type") && !n.payload.get("type").isJsonNull()
                    ? n.payload.get("type").getAsString() : "";
            long txAmount = n.payload != null && n.payload.has("amount") && !n.payload.get("amount").isJsonNull()
                    ? n.payload.get("amount").getAsLong() : 0L;
            String txId = n.payload != null && n.payload.has("transaction_id") && !n.payload.get("transaction_id").isJsonNull()
                    ? n.payload.get("transaction_id").getAsString() : null;

            if (target.isShared() && "contribution".equals(txType) && txAmount > 0) {
                if (n.title != null) {
                    n.title = n.title.replaceFirst(": -", ": +");
                }
                n.body = n.body.replaceFirst("(?m)^Số tiền: -", "Số tiền: +");
            }

            List<vn.hoanglan.qlct.data.model.Transaction> ledgerRows = txByLedger.get(target.id);
            if (ledgerRows == null) continue;

            java.time.Instant cutoff = null;
            try {
                if (n.createdAt != null) cutoff = java.time.OffsetDateTime.parse(n.createdAt).toInstant();
            } catch (Exception ignored) {
            }
            if (cutoff == null) continue;

            long computedBal = 0;
            if (target.isShared()) {
                for (vn.hoanglan.qlct.data.model.Transaction t : ledgerRows) {
                    if (!isAtOrBefore(t, txId, cutoff)) continue;
                    if (vn.hoanglan.qlct.data.model.Transaction.EXPENSE.equals(t.type)) {
                        computedBal -= t.amount;
                    } else {
                        computedBal += t.amount;
                    }
                }
            } else {
                for (vn.hoanglan.qlct.data.model.Transaction t : ledgerRows) {
                    if (!isAtOrBefore(t, txId, cutoff)) continue;
                    if (vn.hoanglan.qlct.data.model.Transaction.INCOME.equals(t.type)) {
                        computedBal += t.amount;
                    } else {
                        computedBal -= t.amount;
                    }
                }
                for (vn.hoanglan.qlct.data.model.Transaction t : allSharedTx) {
                    if (!vn.hoanglan.qlct.data.model.Transaction.CONTRIBUTION.equals(t.type)) continue;
                    if (uid != null && t.createdBy != null && !uid.equals(t.createdBy)) continue;
                    if (!isAtOrBefore(t, txId, cutoff)) continue;
                    computedBal -= t.amount;
                }
            }

            String suffix = target.name != null && !target.name.isEmpty() ? " (" + target.name + ")" : "";
            n.body = n.body.replaceAll("(?m)^Số dư hiện tại: .*$",
                    "Số dư hiện tại: " + Money.format(computedBal) + suffix);
        }
    }

    private static boolean isAtOrBefore(vn.hoanglan.qlct.data.model.Transaction t, @Nullable String txId, java.time.Instant cutoff) {
        if (txId != null && txId.equals(t.id)) return true;
        if (t.createdAt == null) return false;
        try {
            return !java.time.OffsetDateTime.parse(t.createdAt).toInstant().isAfter(cutoff);
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Kết quả đọc hoá đơn: bản nháp của AI + ảnh đã tải lên (để gắn vào giao dịch khi lưu). */
    public static final class ScanResult {
        @Nullable
        public vn.hoanglan.qlct.data.model.Extraction extraction;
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
                    byte[] jpeg = vn.hoanglan.qlct.core.ImageCompressor.compress(resolver, uri);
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

    /** Tải ảnh hóa đơn lên đính kèm trong nền để gắn vào giao dịch khi lưu */
    public void uploadReceiptAttachment(android.content.ContentResolver resolver, android.net.Uri uri, Consumer<String> onUploaded) {
        Ledger target = ledger;
        if (target == null) {
            onUploaded.accept(null);
            return;
        }
        deps.executors().io(() -> {
            try {
                byte[] jpeg = vn.hoanglan.qlct.core.ImageCompressor.compress(resolver, uri);
                String id = deps.attachments().upload(target.id, "receipt", jpeg).id;
                main.post(() -> onUploaded.accept(id));
            } catch (Exception e) {
                main.post(() -> onUploaded.accept(null));
            }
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
                byte[] jpeg = vn.hoanglan.qlct.core.ImageCompressor.compress(resolver, photo);
                attachmentId = deps.attachments().upload(finalTarget.id, "product_photo", jpeg).id;
            } catch (ApiException | java.io.IOException e) {
                main.post(() -> reportError("Không tải được ảnh sản phẩm, giao dịch vẫn được lưu."));
            }
            String id = attachmentId;
            main.post(() -> addTransaction(finalTarget, t, null, id));
        });
    }

    /** Giá các món ở mọi cửa hàng (prices_for_items) để tối ưu đi chợ. */
    public void pricesForItems(List<String> items, Consumer<List<vn.hoanglan.qlct.data.model.PriceResult>> onLoaded) {
        deps.executors().io(() -> {
            try {
                List<vn.hoanglan.qlct.data.model.PriceResult> prices = deps.shopping().pricesForItems(items);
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
        public Ledger findLedger(String id) {
        if (id == null) return null;
        for (Ledger l : ledgers) {
            if (id.equals(l.id)) return l;
        }
        return null;
    }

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
            } catch (Exception e) {
                android.util.Log.e("Repo", "Error running task", e);
                main.post(() -> reportError(e.getMessage() != null ? e.getMessage() : "Lỗi khi lưu"));
            }
            main.post(this::refresh);
        });
    }

    private interface IoTask {
        void run() throws Exception;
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
                "Báo cáo dòng tiền",
                "7 ngày (" + range + ")",
                "7 ngày",
                "7 ngày gần nhất");
    }

    private PeriodData yearPeriod() {
        LocalDate today = DateUtils.today();
        String[] labels = new String[12];
        long[] inc = new long[12];
        long[] exp = new long[12];
        int y = today.getYear();
        for (int i = 0; i < 12; i++) {
            labels[i] = "T" + (i + 1);
            long localInc = monthIncome(y, i + 1);
            long localExp = monthSpent(y, i + 1);
            inc[i] = Math.max(yearIncome[i], localInc);
            exp[i] = Math.max(yearExpense[i], localExp);
        }
        int months = today.getMonthValue();
        return new PeriodData(labels, inc, exp,
                "Báo cáo dòng tiền", "Năm " + y, months + " tháng",
                "12 tháng trong năm");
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
                "Báo cáo dòng tiền", "Tháng " + m + "/" + today.getYear(), delta, "tháng " + m);
    }

    public PeriodData customPeriod(String startIso, String endIso) {
        if (startIso == null || endIso == null || startIso.compareTo(endIso) > 0) {
            return monthPeriod();
        }
        LocalDate start = LocalDate.parse(startIso);
        LocalDate end = LocalDate.parse(endIso);
        long daysCount = java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1;

        List<String> labelList = new ArrayList<>();
        List<Long> incomeList = new ArrayList<>();
        List<Long> expenseList = new ArrayList<>();

        if (daysCount <= 14) {
            for (int i = 0; i < daysCount; i++) {
                LocalDate cur = start.plusDays(i);
                String iso = cur.toString();
                labelList.add(cur.getDayOfMonth() + "/" + cur.getMonthValue());
                long inc = 0;
                long exp = 0;
                for (Transaction t : transactions) {
                    if (!isMyPersonalOrContribution(t) || !iso.equals(t.date)) continue;
                    if (t.isIncome()) inc += t.amount;
                    else exp += t.amount;
                }
                incomeList.add(inc);
                expenseList.add(exp);
            }
        } else if (daysCount <= 60) {
            int chunks = Math.min((int) daysCount, 5);
            int step = (int) Math.ceil((double) daysCount / chunks);
            for (int c = 0; c < chunks; c++) {
                LocalDate cStart = start.plusDays((long) c * step);
                if (cStart.compareTo(end) > 0) break;
                LocalDate cEnd = cStart.plusDays(step - 1);
                if (cEnd.compareTo(end) > 0) cEnd = end;
                labelList.add("Tuần " + (c + 1));
                long inc = 0;
                long exp = 0;
                String cS = cStart.toString();
                String cE = cEnd.toString();
                for (Transaction t : transactions) {
                    if (!isMyPersonalOrContribution(t)) continue;
                    if (t.date.compareTo(cS) >= 0 && t.date.compareTo(cE) <= 0) {
                        if (t.isIncome()) inc += t.amount;
                        else exp += t.amount;
                    }
                }
                incomeList.add(inc);
                expenseList.add(exp);
            }
        } else {
            LocalDate cur = start.withDayOfMonth(1);
            while (cur.compareTo(end) <= 0) {
                LocalDate mEnd = cur.withDayOfMonth(cur.lengthOfMonth());
                labelList.add("T" + cur.getMonthValue());
                long inc = 0;
                long exp = 0;
                String cS = cur.toString();
                String cE = mEnd.toString();
                for (Transaction t : transactions) {
                    if (!isMyPersonalOrContribution(t)) continue;
                    if (t.date.compareTo(cS) >= 0 && t.date.compareTo(cE) <= 0) {
                        if (t.isIncome()) inc += t.amount;
                        else exp += t.amount;
                    }
                }
                incomeList.add(inc);
                expenseList.add(exp);
                cur = cur.plusMonths(1);
            }
        }

        long[] incArr = new long[incomeList.size()];
        long[] expArr = new long[expenseList.size()];
        for (int i = 0; i < incomeList.size(); i++) {
            incArr[i] = incomeList.get(i);
            expArr[i] = expenseList.get(i);
        }

        String range = Dates.dayMonth(startIso) + "–" + Dates.dayMonth(endIso);
        return new PeriodData(
                labelList.toArray(new String[0]),
                incArr,
                expArr,
                "Báo cáo dòng tiền",
                range,
                daysCount + " ngày",
                range
        );
    }

    public List<Slice> breakdownForRange(String startIso, String endIso) {
        Map<String, Long> totals = new LinkedHashMap<>();
        Map<String, Transaction> sample = new HashMap<>();
        for (Transaction transaction : transactions) {
            if (!isMyPersonalOrContribution(transaction)) continue;
            if (transaction.date == null || transaction.date.compareTo(startIso) < 0 || transaction.date.compareTo(endIso) > 0) continue;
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

    public long rangeSpent(String startIso, String endIso) {
        long total = 0;
        for (Transaction transaction : transactions) {
            if (!isMyPersonalOrContribution(transaction)) continue;
            if (transaction.date != null && transaction.date.compareTo(startIso) >= 0 && transaction.date.compareTo(endIso) <= 0) {
                if (transaction.isExpense()) total += transaction.amount;
            }
        }
        return total;
    }

    public PeriodData monthPeriod(int year, int month) {
        LocalDate firstDay = LocalDate.of(year, month, 1);
        int maxDay = firstDay.lengthOfMonth();
        int[][] bins = {{1, 7}, {8, 14}, {15, 21}, {22, 28}, {29, maxDay}};
        String[] labels = {"Tuần 1", "Tuần 2", "Tuần 3", "Tuần 4", "Tuần 5"};
        long[] income = new long[labels.length];
        long[] expense = new long[labels.length];
        String prefix = String.format(Locale.US, "%04d-%02d-", year, month);

        for (Transaction transaction : transactions) {
            if (!isMyPersonalOrContribution(transaction)) continue;
            if (transaction.date == null || !transaction.date.startsWith(prefix)) continue;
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

        LocalDate today = DateUtils.today();
        boolean isCurrent = (year == today.getYear() && month == today.getMonthValue());

        return new PeriodData(labels, income, expense,
                "Báo cáo dòng tiền", "Tháng " + month + "/" + year,
                isCurrent ? "Hiện tại" : "Tháng " + month, "tháng " + month + "/" + year);
    }

    public List<Slice> breakdownForMonth(int year, int month) {
        String prefix = String.format(Locale.US, "%04d-%02d-", year, month);
        Map<String, Long> totals = new LinkedHashMap<>();
        Map<String, Transaction> sample = new HashMap<>();
        for (Transaction transaction : transactions) {
            if (!belongsToCurrentLedger(transaction)) continue;
            if (transaction.date == null || !transaction.date.startsWith(prefix)) continue;
            if (!isTxExpense(transaction)) continue;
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

    public long monthSpent(int year, int month) {
        String prefix = String.format(Locale.US, "%04d-%02d-", year, month);
        long total = 0;
        for (Transaction transaction : transactions) {
            if (!belongsToCurrentLedger(transaction)) continue;
            if (transaction.date != null && transaction.date.startsWith(prefix)) {
                if (isTxExpense(transaction)) total += transaction.amount;
            }
        }
        return total;
    }

    public long monthIncome(int year, int month) {
        String prefix = String.format(Locale.US, "%04d-%02d-", year, month);
        long total = 0;
        for (Transaction transaction : transactions) {
            if (!belongsToCurrentLedger(transaction)) continue;
            if (transaction.date != null && transaction.date.startsWith(prefix)) {
                if (isTxIncome(transaction)) total += transaction.amount;
            }
        }
        return total;
    }

    public long monthBalance(int year, int month) {
        return monthIncome(year, month) - monthSpent(year, month);
    }

    public long cumulativeBalance(int year, int month) {
        java.time.LocalDate endOfMonth = java.time.YearMonth.of(year, month).atEndOfMonth();
        String cutOffIso = endOfMonth.toString();
        long netAfter = 0;
        for (Transaction t : transactions) {
            if (isViewingSharedFund() ? !belongsToCurrentLedger(t) : !affectsPersonalBalance(t)) continue;
            if (t.date != null && t.date.compareTo(cutOffIso) > 0) {
                if (isTxIncome(t)) {
                    netAfter += t.amount;
                } else if (isTxExpense(t)) {
                    netAfter -= t.amount;
                }
            }
        }
        return currentDisplayBalance() - netAfter;
    }

    public List<Transaction> monthTransactions(int year, int month) {
        return monthTransactions(year, month, false);
    }

    public List<Transaction> monthTransactions(int year, int month, boolean includeShared) {
        List<Transaction> result = new ArrayList<>();
        String prefix = String.format(Locale.US, "%04d-%02d", year, month);
        for (Transaction transaction : transactions) {
            if (!includeShared && !belongsToCurrentLedger(transaction)) {
                continue;
            }
            if (transaction.date != null && transaction.date.startsWith(prefix)) {
                result.add(transaction);
            }
        }
        return result;
    }

        public int selectedYear = DateUtils.today().getYear();
    public int selectedMonth = DateUtils.today().getMonthValue();

    public void setSelectedMonth(int year, int month) {
        if (this.selectedYear == year && this.selectedMonth == month) return;
        this.selectedYear = year;
        this.selectedMonth = month;
        notifyChanged();
    }

    public static final class MonthlyCalendarItem {
        public final int year;
        public final int month;
        public final long income;
        public final long expense;
        public final long balance;
        public final long net;
        public final int txCount;

        public MonthlyCalendarItem(int year, int month, long income, long expense, long balance, int txCount) {
            this(year, month, income, expense, balance, income - expense, txCount);
        }

        public MonthlyCalendarItem(int year, int month, long income, long expense, long balance, long net, int txCount) {
            this.year = year;
            this.month = month;
            this.income = income;
            this.expense = expense;
            this.balance = balance;
            this.net = net;
            this.txCount = txCount;
        }
    }

    /** Lấy danh sách thống kê số dư theo lịch các tháng (12 tháng gần nhất), số dư tích lũy liên kết các tháng. */
    public List<MonthlyCalendarItem> monthlyCalendarHistory(int monthsBack) {
        List<MonthlyCalendarItem> list = new ArrayList<>();
        LocalDate today = DateUtils.today();
        for (int i = 0; i < monthsBack; i++) {
            LocalDate m = today.minusMonths(i);
            int y = m.getYear();
            int mon = m.getMonthValue();
            long inc = monthIncome(y, mon);
            long exp = monthSpent(y, mon);
            long bal = cumulativeBalance(y, mon);
            long net = inc - exp;
            String prefix = String.format(Locale.US, "%04d-%02d-", y, mon);
            int count = 0;
            for (Transaction t : transactions) {
                if (!belongsToCurrentLedger(t)) continue;
                if (t.date != null && t.date.startsWith(prefix)) count++;
            }
            list.add(new MonthlyCalendarItem(y, mon, inc, exp, bal, net, count));
        }
        return list;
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
            LocalDate today = DateUtils.today();
            return buildForMonth(repo, today.getYear(), today.getMonthValue());
        }

        static WeekData buildForMonth(Repo repo, int year, int month) {
            WeekData data = new WeekData();
            data.expenses = new long[7];
            data.incomes = new long[7];
            LocalDate today = DateUtils.today();
            LocalDate end;
            if (year == today.getYear() && month == today.getMonthValue()) {
                end = today;
            } else {
                int len = java.time.YearMonth.of(year, month).lengthOfMonth();
                end = LocalDate.of(year, month, len);
            }
            for (int index = 6; index >= 0; index--) {
                String iso = end.minusDays(index).toString();
                data.isos.add(iso);
                data.labels.add(Dates.weekdayShort(iso));
            }
            for (int i = 0; i < data.isos.size(); i++) {
                for (Transaction transaction : repo.transactions) {
                    if (!repo.isMyPersonalOrContribution(transaction) || !data.isos.get(i).equals(transaction.date)) {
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

    private void sendBalanceChangeEmail(Ledger targetLedger, Transaction t, Category c, @Nullable String txId) {
        sendBalanceChangeEmail(targetLedger, t, c, txId, false);
    }

    private void sendBalanceChangeEmail(Ledger targetLedger, Transaction t, Category c, @Nullable String txId, boolean isDeleted) {
        if (targetLedger == null || t == null) return;
        deps.executors().io(() -> {
            try {
                if (!emailEnabled) return;

                String toEmail = null;
                if (emailAddress != null && !emailAddress.trim().isEmpty()) {
                    toEmail = emailAddress.trim();
                } else if (me != null && me.notifyEmail != null && !me.notifyEmail.trim().isEmpty()) {
                    toEmail = me.notifyEmail.trim();
                } else if (me != null && me.email != null && !me.email.trim().isEmpty()) {
                    toEmail = me.email.trim();
                } else if (deps.tokens().email() != null && !deps.tokens().email().trim().isEmpty()) {
                    toEmail = deps.tokens().email().trim();
                }
                if (toEmail == null || toEmail.trim().isEmpty()) return;
                toEmail = toEmail.trim();

                boolean isContrib = t.isContribution();
                boolean affectsPersonal = !targetLedger.isShared() || isContrib;
                Ledger personal = personalLedger();
                if (personal == null && !targetLedger.isShared()) personal = targetLedger;

                long currentBal = 0;
                long fundBal = 0;
                int currentYear = DateUtils.today().getYear();
                int currentMonth = DateUtils.today().getMonthValue();
                LocalDate monthStart = LocalDate.of(currentYear, currentMonth, 1);
                LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());
                String monthPrefix = String.format(Locale.US, "%04d-%02d-", currentYear, currentMonth);
                long curSpent = 0;

                try {
                    if (affectsPersonal && personal != null) {
                        vn.hoanglan.qlct.data.model.Balance pb = deps.ledgers().balance(personal.id);
                        long personalRaw = pb != null ? pb.balance : 0;
                        long myContribsTotal = 0;

                        TransactionRepository.Filter mf = new TransactionRepository.Filter();
                        mf.from = monthStart;
                        mf.to = monthEnd.plusDays(1);
                        mf.limit = 1000;
                        for (vn.hoanglan.qlct.data.model.Transaction pt : deps.transactions().list(personal.id, mf)) {
                            if (vn.hoanglan.qlct.data.model.Transaction.EXPENSE.equals(pt.type)
                                    && pt.occurredOn != null && pt.occurredOn.startsWith(monthPrefix)) {
                                curSpent += pt.amount;
                            }
                        }

                        if (ledgers != null) {
                            String uid = myId();
                            for (Ledger l : ledgers) {
                                if (!l.isShared()) continue;
                                TransactionRepository.Filter ff = new TransactionRepository.Filter();
                                ff.limit = 1000;
                                for (vn.hoanglan.qlct.data.model.Transaction ft : deps.transactions().list(l.id, ff)) {
                                    boolean isMine = uid == null || ft.createdBy == null || uid.equals(ft.createdBy);
                                    if (isMine && vn.hoanglan.qlct.data.model.Transaction.CONTRIBUTION.equals(ft.type)) {
                                        myContribsTotal += ft.amount;
                                    }
                                    if (isMine && (vn.hoanglan.qlct.data.model.Transaction.CONTRIBUTION.equals(ft.type)
                                            || vn.hoanglan.qlct.data.model.Transaction.EXPENSE.equals(ft.type))
                                            && ft.occurredOn != null && ft.occurredOn.startsWith(monthPrefix)) {
                                        curSpent += ft.amount;
                                    }
                                }
                            }
                        }
                        currentBal = personalRaw - myContribsTotal;
                        if (targetLedger.isShared()) {
                            vn.hoanglan.qlct.data.model.Balance fb = deps.ledgers().balance(targetLedger.id);
                            if (fb != null) fundBal = fb.balance;
                        }
                    } else {
                        vn.hoanglan.qlct.data.model.Balance b = deps.ledgers().balance(targetLedger.id);
                        if (b != null) currentBal = b.balance;
                        TransactionRepository.Filter mf = new TransactionRepository.Filter();
                        mf.from = monthStart;
                        mf.to = monthEnd.plusDays(1);
                        mf.limit = 1000;
                        for (vn.hoanglan.qlct.data.model.Transaction ft : deps.transactions().list(targetLedger.id, mf)) {
                            if (vn.hoanglan.qlct.data.model.Transaction.EXPENSE.equals(ft.type)
                                    && ft.occurredOn != null && ft.occurredOn.startsWith(monthPrefix)) {
                                curSpent += ft.amount;
                            }
                        }
                    }
                } catch (Exception ignored) {
                    currentBal = affectsPersonal ? balance : sharedBalance;
                    curSpent = monthSpent();
                }

                boolean isInc = t.isIncome();
                String sign = isDeleted ? (isInc ? "-" : "+") : (isInc ? "+" : "-");
                String typeStr;
                if (isDeleted) {
                    typeStr = isContrib ? "Xoá đóng góp quỹ" : (isInc ? "Xoá khoản thu" : "Xoá khoản chi");
                } else {
                    typeStr = isContrib ? "Đóng góp quỹ" : (isInc ? "Khoản thu" : "Khoản chi");
                }
                String formattedAmount = Money.format(t.amount);
                String formattedBalance = Money.format(currentBal);

                boolean isNegative = currentBal < 0;
                boolean isLowBalance = lowBalanceAlertEnabled && (lowBalanceThreshold > 0
                        ? currentBal <= lowBalanceThreshold
                        : currentBal < 0);

                long curBudget = affectsPersonal
                        ? getBudgetForMonth(currentYear, currentMonth)
                        : (targetLedger.monthlyGoal != null ? targetLedger.monthlyGoal : 0L);
                if (affectsPersonal && curBudget <= 0) curBudget = budget;
                int spentPct = curBudget > 0 ? (int) Math.round(curSpent * 100d / curBudget) : 0;
                boolean isBudgetExceeded = !isDeleted && !isInc && curBudget > 0 && curSpent >= curBudget;
                boolean isBudgetThreshold = !isDeleted && !isInc && curBudget > 0 && spentPct >= threshold && !isBudgetExceeded;

                boolean isAnomaly = false;
                String anomalyReason = null;
                if (!isDeleted && anomalyEnabled && !isInc && !isContrib) {
                    try {
                        LocalDate txDate = t.date != null ? LocalDate.parse(t.date) : DateUtils.today();
                        List<vn.hoanglan.qlct.data.model.Anomaly> found = deps.insights().anomalies(targetLedger.id, txDate, txDate);
                        if (found != null) {
                            for (vn.hoanglan.qlct.data.model.Anomaly a : found) {
                                if ((txId != null && txId.equals(a.transactionId))
                                        || (txId == null && a.amount == t.amount)) {
                                    isAnomaly = true;
                                    anomalyReason = a.reason;
                                    break;
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }

                boolean hasAlert = isNegative || isLowBalance || isBudgetExceeded || isBudgetThreshold || isAnomaly;

                if (!hasAlert && !balanceChangeEmailEnabled) {
                    return;
                }

                String subject;
                if (isNegative) {
                    subject = "[Nếp] 🚨 CẢNH BÁO SỐ DƯ ÂM: " + formattedBalance + " (" + sign + formattedAmount + ")";
                } else if (isLowBalance) {
                    subject = "[Nếp] ⚠️ CẢNH BÁO SỐ DƯ THẤP: Còn " + formattedBalance + " (" + sign + formattedAmount + ")";
                } else if (isBudgetExceeded) {
                    subject = "[Nếp] 🚨 CẢNH BÁO: ĐÃ VƯỢT NGÂN SÁCH THÁNG (" + spentPct + "%) - " + sign + formattedAmount;
                } else if (isBudgetThreshold) {
                    subject = "[Nếp] ⚠️ CẢNH BÁO: ĐÃ CHI " + spentPct + "% NGÂN SÁCH THÁNG (Ngưỡng " + threshold + "%) - " + sign + formattedAmount;
                } else if (isAnomaly) {
                    subject = "[Nếp] ⚠️ CẢNH BÁO: CHI TIÊU BẤT THƯỜNG " + sign + formattedAmount;
                } else if (isContrib) {
                    subject = "[Nếp] Đóng góp quỹ " + targetLedger.name + ": " + sign + formattedAmount;
                } else {
                    subject = "[Nếp] Biến động số dư: " + sign + formattedAmount;
                }

                String desc = t.merchant != null && !t.merchant.trim().isEmpty()
                        ? t.merchant.trim()
                        : (t.note != null && !t.note.trim().isEmpty() ? t.note.trim() : (c != null ? c.name : "Giao dịch"));

                String timeStr = t.date != null ? t.date.toString() : Dates.today();

                StringBuilder sb = new StringBuilder();
                sb.append("Chào bạn,\r\n\r\n");

                if (hasAlert) {
                    sb.append("══════════════════════════════════════\r\n");
                    sb.append("⚠️ CẢNH BÁO TÀI CHÍNH TỰ ĐỘNG TỪ NẾP\r\n");
                    sb.append("══════════════════════════════════════\r\n\r\n");

                    if (isNegative) {
                        sb.append("🚨 CẢNH BÁO SỐ DƯ ÂM:\r\n");
                        sb.append("Số dư hiện tại trong ")
                          .append(affectsPersonal ? "ví cá nhân" : "sổ '" + targetLedger.name + "'")
                          .append(" đang bị ÂM: ").append(formattedBalance)
                          .append(".\r\nVui lòng kiểm tra lại các khoản chi hoặc nạp thêm tiền để cân bằng ví!\r\n\r\n");
                    } else if (isLowBalance) {
                        sb.append("⚠️ CẢNH BÁO SỐ DƯ XUỐNG THẤP:\r\n");
                        sb.append("Số dư hiện tại (").append(formattedBalance)
                          .append(") đã chạm hoặc giảm dưới ngưỡng an toàn tối thiểu (")
                          .append(Money.format(lowBalanceThreshold))
                          .append(").\r\nVui lòng điều chỉnh kế hoạch chi tiêu hợp lý!\r\n\r\n");
                    }

                    if (isBudgetExceeded) {
                        sb.append("🚨 CẢNH BÁO VƯỢT HẠN MỨC NGÂN SÁCH:\r\n");
                        sb.append("Bạn đã chi tiêu ").append(Money.format(curSpent))
                          .append(" / ").append(Money.format(curBudget))
                          .append(" (đạt ").append(spentPct)
                          .append("% ngân sách tháng). Bạn đã chi vượt quá hạn mức kế hoạch!\r\n\r\n");
                    } else if (isBudgetThreshold) {
                        sb.append("⚠️ CẢNH BÁO CHẠM NGƯỠNG NGÂN SÁCH THÁNG:\r\n");
                        sb.append("Bạn đã chi tiêu ").append(Money.format(curSpent))
                          .append(" / ").append(Money.format(curBudget))
                          .append(" (đạt ").append(spentPct)
                          .append("% ngân sách tháng), chạm ngưỡng cảnh báo đã cài đặt (")
                          .append(threshold).append("%).\r\n\r\n");
                    }

                    if (isAnomaly) {
                        sb.append("⚠️ CẢNH BÁO CHI TIÊU BẤT THƯỜNG:\r\n");
                        sb.append("Khoản chi '").append(desc).append("' với số tiền ")
                          .append(formattedAmount);
                        if (anomalyReason != null && !anomalyReason.trim().isEmpty()) {
                            sb.append(" (").append(anomalyReason.trim()).append(")");
                        } else {
                            sb.append(" có giá trị lớn đột biến so với mức chi tiêu thông thường của bạn");
                        }
                        sb.append(".\r\n\r\n");
                    }
                    sb.append("--------------------------------------\r\n\r\n");
                }

                sb.append("CHI TIẾT BIẾN ĐỘNG SỐ DƯ:\r\n");
                sb.append("• Phân loại: ").append(typeStr).append(" (").append(sign).append(formattedAmount).append(")\r\n");
                sb.append("• Nội dung: ").append(desc).append("\r\n");
                sb.append("• Danh mục: ").append(c != null ? c.name : (t.category != null ? t.category : "Khác")).append("\r\n");
                sb.append("• Thời gian: ").append(timeStr).append("\r\n");
                sb.append("• Sổ / Quỹ: ").append(targetLedger.name).append("\r\n");
                if (targetLedger.isShared() && affectsPersonal) {
                    sb.append("• Số dư ví cá nhân sau giao dịch: ").append(formattedBalance).append("\r\n");
                    sb.append("• Số dư quỹ '").append(targetLedger.name).append("' hiện tại: ").append(Money.format(fundBal)).append("\r\n\r\n");
                } else {
                    sb.append("• Số dư sau giao dịch: ").append(formattedBalance).append("\r\n\r\n");
                }

                if (curBudget > 0) {
                    sb.append("TÌNH HÌNH NGÂN SÁCH THÁNG ").append(currentMonth)
                      .append("/").append(currentYear).append(":\r\n");
                    sb.append("• Hạn mức ngân sách: ").append(Money.format(curBudget)).append("\r\n");
                    sb.append("• Tổng đã chi: ").append(Money.format(curSpent)).append(" (").append(spentPct).append("%)\r\n");
                    sb.append("• Hạn mức còn lại: ").append(Money.format(curBudget - curSpent)).append("\r\n\r\n");
                }

                sb.append("Trân trọng,\r\n");
                sb.append("Nếp - Quản lý chi tiêu\r\n");

                vn.hoanglan.qlct.data.remote.GmailSmtpSender.sendEmail(toEmail, subject, sb.toString());
                android.util.Log.d("Repo", "Đã gửi email biến động/cảnh báo tới: " + toEmail);
            } catch (Exception e) {
                android.util.Log.e("Repo", "Lỗi gửi email biến động/cảnh báo: " + e.getMessage());
            }
        });
    }

    /**
     * Gửi email thử nghiệm hệ thống thông báo và cảnh báo tài chính qua Gmail SMTP.
     */
    public void sendTestAlertEmail(String targetEmail, Consumer<String> callback) {
        deps.executors().io(() -> {
            try {
                String to = (targetEmail != null && !targetEmail.trim().isEmpty()) ? targetEmail.trim() : emailAddress;
                if (to == null || to.trim().isEmpty()) {
                    if (me != null && me.notifyEmail != null && !me.notifyEmail.trim().isEmpty()) {
                        to = me.notifyEmail.trim();
                    } else if (me != null && me.email != null && !me.email.trim().isEmpty()) {
                        to = me.email.trim();
                    } else if (deps.tokens().email() != null && !deps.tokens().email().trim().isEmpty()) {
                        to = deps.tokens().email().trim();
                    }
                }
                if (to == null || to.trim().isEmpty()) {
                    if (callback != null) main.post(() -> callback.accept("Vui lòng nhập địa chỉ email hợp lệ."));
                    return;
                }
                final String finalTo = to;

                Ledger personal = personalLedger();
                if (personal == null) personal = ledger;

                long curBal = balance;
                int currentYear = DateUtils.today().getYear();
                int currentMonth = DateUtils.today().getMonthValue();
                LocalDate today = DateUtils.today();
                LocalDate monthStart = LocalDate.of(currentYear, currentMonth, 1);
                LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());
                String monthPrefix = String.format(Locale.US, "%04d-%02d-", currentYear, currentMonth);
                long curBudget = getBudgetForMonth(currentYear, currentMonth);
                if (curBudget <= 0) curBudget = budget;
                long curSpent = 0;

                if (personal != null) {
                    try {
                        vn.hoanglan.qlct.data.model.Balance pb = deps.ledgers().balance(personal.id);
                        long personalRaw = pb != null ? pb.balance : 0;
                        long myContribsTotal = 0;

                        TransactionRepository.Filter mf = new TransactionRepository.Filter();
                        mf.from = monthStart;
                        mf.to = monthEnd.plusDays(1);
                        mf.limit = 1000;
                        for (vn.hoanglan.qlct.data.model.Transaction pt : deps.transactions().list(personal.id, mf)) {
                            if (vn.hoanglan.qlct.data.model.Transaction.EXPENSE.equals(pt.type)
                                    && pt.occurredOn != null && pt.occurredOn.startsWith(monthPrefix)) {
                                curSpent += pt.amount;
                            }
                        }

                        if (ledgers != null) {
                            String uid = myId();
                            for (Ledger l : ledgers) {
                                if (!l.isShared()) continue;
                                TransactionRepository.Filter ff = new TransactionRepository.Filter();
                                ff.limit = 1000;
                                for (vn.hoanglan.qlct.data.model.Transaction ft : deps.transactions().list(l.id, ff)) {
                                    boolean isMine = uid == null || ft.createdBy == null || uid.equals(ft.createdBy);
                                    if (isMine && vn.hoanglan.qlct.data.model.Transaction.CONTRIBUTION.equals(ft.type)) {
                                        myContribsTotal += ft.amount;
                                    }
                                    if (isMine && (vn.hoanglan.qlct.data.model.Transaction.CONTRIBUTION.equals(ft.type)
                                            || vn.hoanglan.qlct.data.model.Transaction.EXPENSE.equals(ft.type))
                                            && ft.occurredOn != null && ft.occurredOn.startsWith(monthPrefix)) {
                                        curSpent += ft.amount;
                                    }
                                }
                            }
                        }
                        curBal = personalRaw - myContribsTotal;
                    } catch (Exception ignored) {
                        curSpent = monthSpent();
                    }
                } else {
                    curSpent = monthSpent();
                }

                int spentPct = curBudget > 0 ? (int) Math.round(curSpent * 100d / curBudget) : 0;

                vn.hoanglan.qlct.data.model.Anomaly topAnomaly = null;
                int anomalyCount = 0;
                if (personal != null) {
                    try {
                        List<vn.hoanglan.qlct.data.model.Anomaly> anomalies = deps.insights().anomalies(personal.id, today.minusDays(30), today);
                        if (anomalies != null && !anomalies.isEmpty()) {
                            anomalyCount = anomalies.size();
                            topAnomaly = anomalies.get(0);
                            for (vn.hoanglan.qlct.data.model.Anomaly a : anomalies) {
                                if (a.amount > topAnomaly.amount) topAnomaly = a;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }

                Transaction latestTx = null;
                for (Transaction t : sorted()) {
                    if (isMyPersonalOrContribution(t)) {
                        latestTx = t;
                        break;
                    }
                }

                boolean isNegativeNow = curBal < 0;
                boolean isLowNow = lowBalanceAlertEnabled && (lowBalanceThreshold > 0
                        ? curBal <= lowBalanceThreshold
                        : curBal < 0);

                String subject = "[Nếp] Kiểm tra hệ thống thông báo & báo cáo số liệu thực tế";

                StringBuilder sb = new StringBuilder();
                sb.append("Chào bạn,\r\n\r\n");
                sb.append("Đây là email kiểm tra chức năng thông báo biến động số dư và cảnh báo tài chính từ ứng dụng Nếp (sử dụng số liệu thực tế hiện tại trên app).\r\n");
                sb.append("Hệ thống gửi thư qua Gmail SMTP (cổng bảo mật SSL 465) đang hoạt động bình thường!\r\n\r\n");

                sb.append("══════════════════════════════════════\r\n");
                sb.append("TÌNH TRẠNG CẢNH BÁO THỰC TẾ HIỆN TẠI\r\n");
                sb.append("══════════════════════════════════════\r\n\r\n");

                sb.append("1. CẢNH BÁO SỐ DƯ TỐI THIỂU / ÂM TIỀN:\r\n");
                sb.append("   • Trạng thái: ").append(lowBalanceAlertEnabled ? "Đang bật" : "Đang tắt").append("\r\n");
                sb.append("   • Ngưỡng an toàn: ").append(lowBalanceThreshold <= 0 ? "0 ₫ (Cảnh báo khi bị âm tiền)" : Money.format(lowBalanceThreshold)).append("\r\n");
                sb.append("   • Số dư ví hiện tại: ").append(Money.format(curBal)).append("\r\n");
                if (isNegativeNow) {
                    sb.append("   • Kết quả: 🚨 CẢNH BÁO — Số dư ví đang bị ÂM (").append(Money.format(curBal)).append(")!\r\n\r\n");
                } else if (isLowNow) {
                    sb.append("   • Kết quả: ⚠️ CẢNH BÁO — Số dư ví (").append(Money.format(curBal)).append(") đã chạm hoặc xuống dưới ngưỡng an toàn (").append(Money.format(lowBalanceThreshold)).append(")!\r\n\r\n");
                } else {
                    sb.append("   • Kết quả: ✅ An toàn (trên ngưỡng cảnh báo).\r\n\r\n");
                }

                sb.append("2. CẢNH BÁO NGÂN SÁCH THÁNG ").append(currentMonth).append("/").append(currentYear).append(":\r\n");
                sb.append("   • Ngưỡng cảnh báo cài đặt: ").append(threshold).append("%\r\n");
                if (curBudget > 0) {
                    sb.append("   • Ngân sách tháng: ").append(Money.format(curBudget)).append("\r\n");
                    sb.append("   • Đã chi thực tế: ").append(Money.format(curSpent)).append(" (").append(spentPct).append("%)\r\n");
                    if (curSpent >= curBudget) {
                        sb.append("   • Kết quả: 🚨 ĐÃ VƯỢT NGÂN SÁCH THÁNG!\r\n\r\n");
                    } else if (spentPct >= threshold) {
                        sb.append("   • Kết quả: ⚠️ ĐÃ CHẠM NGƯỠNG ").append(threshold).append("% NGÂN SÁCH!\r\n\r\n");
                    } else {
                        sb.append("   • Kết quả: ✅ Trong hạn mức cho phép.\r\n\r\n");
                    }
                } else {
                    sb.append("   • Ngân sách tháng: Chưa thiết lập ngân sách.\r\n\r\n");
                }

                sb.append("3. CẢNH BÁO CHI TIÊU BẤT THƯỜNG (30 ngày qua):\r\n");
                sb.append("   • Trạng thái: ").append(anomalyEnabled ? "Đang bật" : "Đang tắt").append("\r\n");
                if (topAnomaly != null) {
                    String what = topAnomaly.merchantName != null && !topAnomaly.merchantName.trim().isEmpty()
                            ? topAnomaly.merchantName
                            : (topAnomaly.note != null && !topAnomaly.note.trim().isEmpty() ? topAnomaly.note : topAnomaly.categoryName);
                    sb.append("   • Phát hiện ").append(anomalyCount).append(" khoản bất thường. Lớn nhất: ")
                      .append(Money.format(topAnomaly.amount)).append(" (").append(what).append(")");
                    if (topAnomaly.reason != null && !topAnomaly.reason.trim().isEmpty()) {
                        sb.append(" — ").append(topAnomaly.reason);
                    }
                    sb.append("\r\n\r\n");
                } else {
                    sb.append("   • Kết quả: Không phát hiện khoản chi tiêu bất thường nào trong 30 ngày qua.\r\n\r\n");
                }

                sb.append("4. BIẾN ĐỘNG SỐ DƯ GẦN NHẤT:\r\n");
                sb.append("   • Trạng thái: ").append(balanceChangeEmailEnabled ? "Đang bật" : "Đang tắt").append("\r\n");
                if (latestTx != null) {
                    String lSign = latestTx.isIncome() ? "+" : "-";
                    String lDesc = latestTx.merchant != null && !latestTx.merchant.trim().isEmpty() ? latestTx.merchant : latestTx.category;
                    sb.append("   • Giao dịch gần nhất: ").append(lSign).append(Money.format(latestTx.amount))
                      .append(" (").append(lDesc).append(" · ").append(latestTx.date).append("). Số dư ví hiện tại: ").append(Money.format(curBal)).append("\r\n\r\n");
                } else {
                    sb.append("   • Chưa có giao dịch nào được ghi nhận. Số dư ví hiện tại: ").append(Money.format(curBal)).append("\r\n\r\n");
                }

                sb.append("══════════════════════════════════════\r\n");
                sb.append("CẤU HÌNH THÔNG BÁO HIỆN TẠI:\r\n");
                sb.append("• Nhận thông báo qua Email: ").append(emailEnabled ? "BẬT" : "TẮT").append("\r\n");
                sb.append("• Email nhận thông báo: ").append(finalTo).append("\r\n");
                sb.append("• Thông báo đẩy (Push): ").append(pushEnabled ? "BẬT" : "TẮT").append("\r\n");
                sb.append("• Báo cáo tuần: ").append(weeklyEnabled ? "BẬT" : "TẮT").append("\r\n\r\n");

                sb.append("Chúc bạn luôn quản lý tài chính khoa học và hiệu quả cùng Nếp!\r\n\r\n");
                sb.append("Trân trọng,\r\n");
                sb.append("Nếp - Quản lý chi tiêu\r\n");

                vn.hoanglan.qlct.data.remote.GmailSmtpSender.sendEmail(finalTo, subject, sb.toString());
                if (callback != null) {
                    main.post(() -> callback.accept(null));
                }
            } catch (Exception e) {
                if (callback != null) {
                    main.post(() -> callback.accept(e.getMessage()));
                }
            }
        });
    }

}
