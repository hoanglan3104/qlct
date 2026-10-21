package vn.linhdo.qlct.nep;

import vn.linhdo.qlct.R;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import vn.linhdo.qlct.nep.data.Repo;
import vn.linhdo.qlct.nep.ui.AddTransactionSheet;
import vn.linhdo.qlct.nep.ui.AiFragment;
import vn.linhdo.qlct.nep.ui.BudgetSheet;
import vn.linhdo.qlct.nep.ui.HomeFragment;
import vn.linhdo.qlct.nep.ui.NotificationsActivity;
import vn.linhdo.qlct.nep.ui.ReportsFragment;
import vn.linhdo.qlct.nep.ui.SharedFragment;
import vn.linhdo.qlct.nep.ui.TransactionsFragment;
import vn.linhdo.qlct.nep.ui.Ui;

@dagger.hilt.android.AndroidEntryPoint
public class MainActivity extends AppCompatActivity {
    @javax.inject.Inject
    vn.linhdo.qlct.data.repo.AuthRepository auth;
    @javax.inject.Inject
    vn.linhdo.qlct.push.PushRegistrar push;


    public static final int TAB_HOME = 0;
    public static final int TAB_TRANSACTIONS = 1;
    public static final int TAB_AI = 2;
    public static final int TAB_SHARED = 3;
    public static final int TAB_REPORTS = 4;

    private static final String[] TAGS = {"home", "transactions", "ai", "shared", "reports"};
    private static final String STATE_TAB = "tab";

    private Repo repo;
    private int currentTab = TAB_HOME;
    private boolean restoring = false;

    private View appbarWrap;
    private View tabbarWrap;
    private View toast;
    private TextView toastText;
    private TextView appbarKicker;
    private TextView appbarTitle;
    private View notifBadge;

    private final int[] tabIds = {R.id.tab0, R.id.tab1, R.id.tab2, R.id.tab3, R.id.tab4};
    private final int[] tabIconIds = {R.id.tabIcon0, R.id.tabIcon1, R.id.tabIcon2, R.id.tabIcon3, R.id.tabIcon4};
    private final int[] tabLabelIds = {R.id.tabLabel0, R.id.tabLabel1, R.id.tabLabel2, R.id.tabLabel3, R.id.tabLabel4};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideToast = () -> {
        if (toast == null) {
            return;
        }
        toast.animate().alpha(0f).translationY(Ui.dp(this, 8)).setDuration(180).withEndAction(() -> {
            if (toast != null) {
                toast.setVisibility(View.GONE);
            }
        }).start();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!auth.isSignedIn()) {
            // Chưa đăng nhập: sang màn đăng nhập, giữ link mời (qlct://invite/…) để xử lý sau khi vào.
            Intent login = new Intent(this, vn.linhdo.qlct.nep.ui.AuthActivity.class);
            if (getIntent() != null) login.setData(getIntent().getData());
            startActivity(login);
            finish();
            return;
        }
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        repo = Repo.get(this);
        appbarWrap = findViewById(R.id.appbarWrap);
        tabbarWrap = findViewById(R.id.tabbarWrap);
        toast = findViewById(R.id.toast);
        toastText = findViewById(R.id.toastText);
        appbarKicker = findViewById(R.id.appbarKicker);
        appbarTitle = findViewById(R.id.appbarTitle);
        // Chạm dòng nhỏ phía trên: đổi sổ / quỹ đang xem; chạm tiêu đề ở Tổng quan: trang tài khoản (N1.2, N1.3).
        appbarKicker.setOnClickListener(v -> showLedgerPicker());
        appbarTitle.setOnClickListener(v -> {
            if (currentTab == TAB_HOME) showAccount();
        });
        push.register(this);
        handleInvite(getIntent());
        // Quay lại ở tab khác → về Tổng quan; ở Tổng quan → thoát như bình thường.
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (currentTab != TAB_HOME) {
                    showTab(TAB_HOME, true);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                }
            }
        });
        notifBadge = findViewById(R.id.notifBadge);

        applyInsets();

        findViewById(R.id.quickAddBtn).setOnClickListener(v -> openAddSheet("manual"));
        findViewById(R.id.notifBtn).setOnClickListener(v -> startActivity(new Intent(this, NotificationsActivity.class)));

        for (int i = 0; i < tabIds.length; i++) {
            final int index = i;
            findViewById(tabIds[i]).setOnClickListener(v -> showTab(index, true));
        }

        currentTab = savedInstanceState == null ? TAB_HOME : savedInstanceState.getInt(STATE_TAB, TAB_HOME);
        restoring = savedInstanceState != null;
        showTab(currentTab, false);
        restoring = false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        repo.setErrorSink(this::showToast);
        repo.addListener(badgeListener);
        updateBadge();
        repo.refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        repo.setErrorSink(null);
        repo.removeListener(badgeListener);
    }

    private final Runnable badgeListener = () -> {
        updateBadge();
        updateAppbar();
    };

    /** Thanh trên ở Tổng quan: ngày thật + lời chào theo tên người dùng; tab khác ghi sổ / quỹ đang xem. */
    private void updateAppbar() {
        if (appbarKicker == null) return;
        if (currentTab == TAB_HOME) {
            java.time.LocalDate today = vn.linhdo.qlct.core.DateUtils.today();
            String day = vn.linhdo.qlct.core.DateUtils.weekday(today.getDayOfWeek()) + ", "
                    + String.format(java.util.Locale.ROOT, "%02d/%02d", today.getDayOfMonth(), today.getMonthValue());
            appbarKicker.setText(getString(R.string.kicker_home_fmt, day));
            String name = repo.displayName();
            appbarTitle.setText(name == null ? getString(R.string.greeting_default) : getString(R.string.greeting_fmt, name));
        } else if (currentTab == TAB_TRANSACTIONS && repo.ledger != null) {
            appbarKicker.setText(getString(R.string.kicker_home_fmt, repo.ledger.name));
        } else if (currentTab == TAB_SHARED && repo.fund != null) {
            appbarKicker.setText(getString(R.string.kicker_home_fmt, repo.fund.name));
        }
    }

    private void updateBadge() {
        if (notifBadge != null) {
            notifBadge.setVisibility(repo.notificationsRead ? View.GONE : View.VISIBLE);
            if (notifBadge instanceof TextView) {
                ((TextView) notifBadge).setText(repo.unreadCount > 9 ? "9+" : String.valueOf(repo.unreadCount));
            }
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, currentTab);
    }

    private void applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            appbarWrap.setPadding(0, bars.top, 0, 0);
            tabbarWrap.setPadding(0, 0, 0, bars.bottom);
            if (toast != null) {
                FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) toast.getLayoutParams();
                params.bottomMargin = Ui.dp(this, 84) + bars.bottom;
                toast.setLayoutParams(params);
            }
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(findViewById(R.id.root));
    }

    public void goToTab(int index) {
        showTab(index, true);
    }

    public void openAddSheet(String tab) {
        AddTransactionSheet sheet = AddTransactionSheet.newInstance(tab);
        sheet.show(getSupportFragmentManager(), "add-transaction");
    }

    public void openBudgetSheet() {
        new BudgetSheet().show(getSupportFragmentManager(), "budget");
    }

    /** Toast có nút hành động (ví dụ Hoàn tác); giữ lâu hơn toast thường để kịp bấm. */
    public void showToast(String message, String action, Runnable onAction) {
        showToast(message);
        TextView actionView = findViewById(R.id.toastAction);
        if (actionView == null) return;
        actionView.setText(action);
        actionView.setVisibility(View.VISIBLE);
        actionView.setOnClickListener(v -> {
            actionView.setVisibility(View.GONE);
            handler.removeCallbacks(hideToast);
            handler.post(hideToast);
            onAction.run();
        });
        handler.removeCallbacks(hideToast);
        handler.postDelayed(hideToast, 5000);
    }

    public void showToast(String message) {
        if (toast == null) {
            return;
        }
        View actionView = findViewById(R.id.toastAction);
        if (actionView != null) actionView.setVisibility(View.GONE);
        handler.removeCallbacks(hideToast);
        toastText.setText(message);
        toast.setVisibility(View.VISIBLE);
        toast.setAlpha(0f);
        toast.setTranslationY(Ui.dp(this, 8));
        toast.animate().alpha(1f).translationY(0f).setDuration(200).start();
        handler.postDelayed(hideToast, 2800);
    }

    private void showTab(int index, boolean animate) {
        currentTab = Math.max(0, Math.min(TAGS.length - 1, index));
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        if (animate) {
            transaction.setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out);
        }
        for (int i = 0; i < TAGS.length; i++) {
            Fragment fragment = getSupportFragmentManager().findFragmentByTag(TAGS[i]);
            if (i == currentTab) {
                if (fragment == null) {
                    transaction.add(R.id.screenHost, createFragment(i), TAGS[i]);
                } else if (!fragment.isAdded()) {
                    transaction.add(R.id.screenHost, fragment, TAGS[i]);
                } else {
                    transaction.show(fragment);
                }
            } else if (fragment != null && fragment.isAdded()) {
                transaction.hide(fragment);
            }
        }
        transaction.commitAllowingStateLoss();
        getSupportFragmentManager().executePendingTransactions();
        updateChrome();
    }

    private Fragment createFragment(int index) {
        switch (index) {
            case TAB_TRANSACTIONS:
                return new TransactionsFragment();
            case TAB_AI:
                return new AiFragment();
            case TAB_SHARED:
                return new SharedFragment();
            case TAB_REPORTS:
                return new ReportsFragment();
            default:
                return new HomeFragment();
        }
    }

    private void updateChrome() {
        int[] kickers = {R.string.kicker_home, R.string.kicker_transactions, R.string.kicker_ai,
                R.string.kicker_shared, R.string.kicker_reports};
        int[] titles = {R.string.title_home, R.string.title_transactions, R.string.title_ai,
                R.string.title_shared, R.string.title_reports};
        appbarKicker.setText(kickers[currentTab]);
        appbarTitle.setText(titles[currentTab]);
        updateAppbar();

        int selected = ContextCompat.getColor(this, R.color.jade_dark);
        int normal = ContextCompat.getColor(this, R.color.muted);
        for (int i = 0; i < tabIds.length; i++) {
            View tab = findViewById(tabIds[i]);
            tab.setSelected(i == currentTab);
            tab.setContentDescription(getString(titles[i]));
            ImageView icon = findViewById(tabIconIds[i]);
            icon.setColorFilter(i == currentTab ? selected : normal);
            ((TextView) findViewById(tabLabelIds[i])).setTextColor(i == currentTab ? selected : normal);
        }
        notifBadge.setVisibility(repo.notificationsRead ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }


    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleInvite(intent);
    }

    /** Link mời qlct://invite/ABCD2345 (F3.1 AC2): hỏi rồi tham gia. */
    private void handleInvite(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        android.net.Uri data = intent.getData();
        if (!"qlct".equals(data.getScheme()) || !"invite".equals(data.getHost())) return;
        String code = data.getLastPathSegment();
        intent.setData(null);
        if (code == null) return;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(R.string.fund_join)
                .setMessage(getString(R.string.fund_join_confirm_fmt, code.toUpperCase(java.util.Locale.ROOT)))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.fund_join, (d, w) -> repo.joinFund(code))
                .show();
    }

    /** Chọn sổ cá nhân / quỹ đang xem, hoặc tạo / tham gia quỹ (F3.1 AC4). */
    public void showLedgerPicker() {
        java.util.List<vn.linhdo.qlct.data.model.Ledger> list = new java.util.ArrayList<>(repo.ledgers);
        java.util.List<String> labels = new java.util.ArrayList<>();
        for (vn.linhdo.qlct.data.model.Ledger l : list) {
            String suffix = !l.isShared() ? getString(R.string.ledger_personal_suffix)
                    : l.isOwner() ? getString(R.string.ledger_owner_suffix) : getString(R.string.ledger_member_suffix);
            boolean current = repo.ledger != null && repo.ledger.id.equals(l.id);
            labels.add((current ? "✓ " : "    ") + l.name + " · " + suffix);
        }
        labels.add("＋ " + getString(R.string.fund_create));
        labels.add("🔑 " + getString(R.string.fund_join));
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(R.string.ledger_picker_title)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    if (which < list.size()) repo.selectLedger(list.get(which));
                    else if (which == list.size()) showCreateFund();
                    else showJoinFund();
                })
                .show();
    }

    public void showCreateFund() {
        android.widget.EditText name = dialogInput(getString(R.string.fund_name_hint),
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(R.string.fund_create)
                .setView(dialogBox(name))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.fund_create, (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) showToast(getString(R.string.fund_name_required));
                    else repo.createFund(n);
                })
                .show();
    }

    public void showJoinFund() {
        android.widget.EditText code = dialogInput(getString(R.string.fund_code_hint),
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(R.string.fund_join)
                .setView(dialogBox(code))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.fund_join, (d, w) -> {
                    String c = code.getText().toString().trim();
                    if (c.length() != 8) showToast(getString(R.string.fund_code_invalid));
                    else repo.joinFund(c);
                })
                .show();
    }

    /** Tài khoản: tên hiển thị, quyền gửi ảnh cho AI, đăng xuất (N1.3). */
    public void showAccount() {
        String email = repo.me != null && repo.me.email != null ? repo.me.email : "";
        String[] items = {
                getString(R.string.account_name),
                getString(repo.aiConsent() ? R.string.account_ai_consent_on : R.string.account_ai_consent_off),
                getString(R.string.account_sign_out)};
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(email.isEmpty() ? getString(R.string.account_title) : getString(R.string.account_title) + " · " + email)
                .setItems(items, (d, which) -> {
                    if (which == 0) editName();
                    else if (which == 1) repo.setAiConsent(!repo.aiConsent());
                    else confirmSignOut();
                })
                .show();
    }

    private void editName() {
        android.widget.EditText name = dialogInput(getString(R.string.auth_name_hint),
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        String current = repo.displayName();
        if (current != null) name.setText(current);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(R.string.account_name)
                .setView(dialogBox(name))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (!n.isEmpty()) repo.updateName(n);
                })
                .show();
    }

    private void confirmSignOut() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(R.string.account_sign_out)
                .setMessage(R.string.account_sign_out_confirm)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.account_sign_out, (d, w) -> {
                    String token = push.lastToken();
                    new Thread(() -> {
                        auth.signOut(token);
                        runOnUiThread(() -> {
                            Repo.reset();
                            Intent login = new Intent(this, vn.linhdo.qlct.nep.ui.AuthActivity.class)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(login);
                            finish();
                        });
                    }).start();
                })
                .show();
    }

    private android.widget.EditText dialogInput(String hint, int type) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint(hint);
        e.setInputType(type);
        e.setSingleLine(true);
        return e;
    }

    private View dialogBox(android.widget.EditText e) {
        FrameLayout box = new FrameLayout(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(e);
        return box;
    }
}
