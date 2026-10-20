package vn.linhdo.qlct.ui.main;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.Event;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.remote.TokenStore;
import vn.linhdo.qlct.data.repo.AuthRepository;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.NotificationRepository;

@HiltViewModel
public class MainViewModel extends ViewModel {
    private final LedgerRepository ledgers;
    private final NotificationRepository notifications;
    private final AuthRepository auth;
    private final TokenStore tokens;
    private final AppExecutors executors;
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();

    @Inject
    public MainViewModel(LedgerRepository ledgers, NotificationRepository notifications, AuthRepository auth,
                         TokenStore tokens, AppExecutors executors) {
        this.ledgers = ledgers;
        this.notifications = notifications;
        this.auth = auth;
        this.tokens = tokens;
        this.executors = executors;
    }

    public LiveData<Ledger> current() {
        return ledgers.current();
    }

    public LiveData<List<Ledger>> ledgers() {
        return ledgers.ledgers();
    }

    public LiveData<Integer> unread() {
        return notifications.unreadCount();
    }

    public LiveData<Boolean> signedOut() {
        return tokens.signedOut();
    }

    public LiveData<Event<String>> message() {
        return message;
    }

    public boolean isSignedIn() {
        return auth.isSignedIn();
    }

    public void refresh() {
        executors.io(() -> {
            try {
                // Mỗi tài khoản luôn có sổ cá nhân (F0.1 AC2). Không còn sổ nào = tài khoản đã bị xoá → đăng xuất.
                if (ledgers.refresh().isEmpty()) {
                    auth.signOut(null);
                    return;
                }
                notifications.refreshUnread();
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    public void select(Ledger ledger) {
        ledgers.select(ledger);
    }

    public void createFund(String name, String description) {
        executors.io(() -> {
            try {
                Ledger l = ledgers.createShared(name, description);
                message.postValue(new Event<>("Đã tạo quỹ \"" + l.name + "\". Mời thành viên ở tab Quỹ chung."));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    /** Tham gia quỹ bằng mã mời — gõ tay hoặc mở link qlct://invite/CODE (F3.1 AC2). */
    public void join(String code) {
        executors.io(() -> {
            try {
                ledgers.acceptInvite(code);
                Ledger l = ledgers.currentValue();
                message.postValue(new Event<>("Đã tham gia quỹ" + (l != null ? " \"" + l.name + "\"" : "") + "."));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }
}
