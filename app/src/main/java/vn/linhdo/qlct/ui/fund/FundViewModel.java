package vn.linhdo.qlct.ui.fund;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Event;
import vn.linhdo.qlct.data.model.Balance;
import vn.linhdo.qlct.data.model.Invite;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.model.MemberSummary;
import vn.linhdo.qlct.data.remote.TokenStore;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.TransactionRepository;

/** Quỹ chung: số dư, tổng theo thành viên, mời, phân quyền (F3.1–F3.4). Polling 5 giây khi đang hiện (DESIGN 3.4). */
@HiltViewModel
public class FundViewModel extends ViewModel {
    private final LedgerRepository ledgers;
    private final TransactionRepository transactions;
    private final TokenStore tokens;
    private final AppExecutors executors;
    private final vn.linhdo.qlct.data.repo.ProfileRepository profiles;
    /** Cài đặt "báo tôi mọi giao dịch trong quỹ" (notify_prefs.fund_tx) cho thẻ Quyền & thông báo (U5.3). */
    private final MutableLiveData<Boolean> fundTxPref = new MutableLiveData<>();

    private final MutableLiveData<Balance> balance = new MutableLiveData<>();
    private final MutableLiveData<List<MemberSummary>> members = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<String> syncedAt = new MutableLiveData<>("");
    /** 5 giao dịch mới nhất của quỹ, có tên người ghi (docs/ui-redesign "Hoạt động gần đây"). */
    private final MutableLiveData<List<vn.linhdo.qlct.data.model.Transaction>> recent = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<Invite>> invite = new MutableLiveData<>();
    private final MutableLiveData<Event<List<Invite>>> activeInvites = new MutableLiveData<>();

    /** Kỳ tính tổng đóng góp / chi theo thành viên (F3.2 AC2). */
    public enum Period { THIS_MONTH, LAST_MONTH, ALL }
    private Period period = Period.THIS_MONTH;

    private boolean polling;
    private String lastUpdate = "";
    private final Runnable poll = this::pollOnce;

    @Inject
    public FundViewModel(LedgerRepository ledgers, TransactionRepository transactions, TokenStore tokens, AppExecutors executors,
                         vn.linhdo.qlct.data.repo.ProfileRepository profiles) {
        this.profiles = profiles;
        this.ledgers = ledgers;
        this.transactions = transactions;
        this.tokens = tokens;
        this.executors = executors;
    }

    public LiveData<Ledger> ledger() { return ledgers.current(); }
    public LiveData<List<Ledger>> allLedgers() { return ledgers.ledgers(); }
    public LiveData<Balance> balance() { return balance; }
    public LiveData<List<MemberSummary>> members() { return members; }
    public LiveData<String> syncedAt() { return syncedAt; }
    public LiveData<Boolean> fundTxPref() { return fundTxPref; }

    public void setFundTxPref(boolean on) {
        executors.io(() -> {
            try {
                profiles.updatePref("fund_tx", on);
                fundTxPref.postValue(on);
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    public void setGoal(Long goal) {
        Ledger l = ledgers.currentValue();
        runThenReload(() -> ledgers.setMonthlyGoal(l.id, goal), goal == null ? "Đã bỏ mục tiêu tháng." : "Đã đặt mục tiêu tháng.");
    }
    public LiveData<List<vn.linhdo.qlct.data.model.Transaction>> recent() { return recent; }
    public LiveData<Boolean> loading() { return loading; }
    public LiveData<Event<String>> message() { return message; }
    public LiveData<Event<Invite>> invite() { return invite; }
    public LiveData<Event<List<Invite>>> activeInvites() { return activeInvites; }

    public Period period() {
        return period;
    }

    public void setPeriod(Period p) {
        period = p;
        load();
    }

    public String periodLabel() {
        switch (period) {
            case LAST_MONTH:
                return "tháng " + DateUtils.month(DateUtils.today().minusMonths(1));
            case ALL:
                return "từ trước tới nay";
            default:
                return "tháng " + DateUtils.month(DateUtils.today());
        }
    }

    public String myId() {
        return tokens.userId();
    }

    public void select(Ledger l) {
        ledgers.select(l);
    }

    public void load() {
        Ledger l = ledgers.currentValue();
        if (l == null || !l.isShared()) return;
        loading.setValue(true);
        executors.io(() -> {
            try {
                fetch(l);
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                loading.postValue(false);
            }
        });
    }

    private void fetch(Ledger l) throws ApiException {
        LocalDate today = DateUtils.today();
        balance.postValue(ledgers.balance(l.id));
        LocalDate from;
        LocalDate to;
        switch (period) {
            case LAST_MONTH:
                from = DateUtils.startOfMonth(today.minusMonths(1));
                to = DateUtils.endOfMonth(today.minusMonths(1));
                break;
            case ALL:
                from = LocalDate.of(2000, 1, 1);
                to = LocalDate.of(2100, 12, 31);
                break;
            default:
                from = DateUtils.startOfMonth(today);
                to = DateUtils.endOfMonth(today);
        }
        members.postValue(ledgers.memberSummary(l.id, from, to));
        vn.linhdo.qlct.data.model.Profile me = profiles.me(false);
        fundTxPref.postValue(me == null || me.pref("fund_tx"));
        TransactionRepository.Filter f = new TransactionRepository.Filter();
        f.limit = 5;
        recent.postValue(transactions.list(l.id, f));
        lastUpdate = transactions.latestUpdate(l.id);
        syncedAt.postValue("Đồng bộ lúc " + LocalTime.now(DateUtils.VN).withNano(0));
    }

    public void startPolling() {
        if (polling) return;
        polling = true;
        executors.mainDelayed(poll, 5000);
    }

    public void stopPolling() {
        polling = false;
        executors.cancelMain(poll);
    }

    /** Chỉ tải lại khi có giao dịch mới / vừa sửa — mỗi lần hỏi chỉ đọc một dòng (F3.3 AC1). */
    private void pollOnce() {
        if (!polling) return;
        Ledger l = ledgers.currentValue();
        if (l != null && l.isShared()) {
            executors.io(() -> {
                try {
                    String latest = transactions.latestUpdate(l.id);
                    if (!latest.equals(lastUpdate)) fetch(l);
                    else syncedAt.postValue("Đồng bộ lúc " + LocalTime.now(DateUtils.VN).withNano(0));
                } catch (ApiException ignored) {
                    syncedAt.postValue("Mất kết nối — sẽ thử lại");
                }
            });
        }
        executors.mainDelayed(poll, 5000);
    }

    public void createInvite() {
        Ledger l = ledgers.currentValue();
        if (l == null) return;
        executors.io(() -> {
            try {
                invite.postValue(new Event<>(ledgers.createInvite(l.id)));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    public void loadInvites() {
        Ledger l = ledgers.currentValue();
        if (l == null) return;
        executors.io(() -> {
            try {
                activeInvites.postValue(new Event<>(ledgers.activeInvites(l.id)));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    public void revokeInvite(String code) {
        executors.io(() -> {
            try {
                ledgers.revokeInvite(code);
                message.postValue(new Event<>("Đã huỷ mã " + code + ". Người có mã này không vào quỹ được nữa."));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    public void removeMember(MemberSummary m) {
        runThenReload(() -> ledgers.removeMember(ledgers.currentValue().id, m.userId), "Đã xoá " + m.displayName + " khỏi quỹ.");
    }

    public void setRole(MemberSummary m, String role) {
        runThenReload(() -> ledgers.setRole(ledgers.currentValue().id, m.userId, role),
                "owner".equals(role) ? m.displayName + " giờ là chủ quỹ." : m.displayName + " giờ là thành viên.");
    }

    public void leave() {
        Ledger l = ledgers.currentValue();
        runThenReload(() -> ledgers.leave(l.id), "Đã rời quỹ " + l.name + ".");
    }

    public void rename(String name, String description) {
        Ledger l = ledgers.currentValue();
        runThenReload(() -> ledgers.rename(l.id, name, description), "Đã đổi tên quỹ.");
    }

    public void deleteFund() {
        Ledger l = ledgers.currentValue();
        runThenReload(() -> ledgers.deleteShared(l.id), "Đã xoá quỹ " + l.name + ".");
    }

    private interface Action {
        void run() throws ApiException;
    }

    private void runThenReload(Action action, String success) {
        executors.io(() -> {
            try {
                action.run();
                ledgers.refresh();
                message.postValue(new Event<>(success));
                executors.main(this::load);
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    @Override
    protected void onCleared() {
        stopPolling();
    }
}
