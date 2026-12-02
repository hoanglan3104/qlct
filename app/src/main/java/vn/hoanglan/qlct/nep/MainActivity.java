package vn.hoanglan.qlct.nep;

import vn.hoanglan.qlct.R;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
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

import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.ui.AddTransactionSheet;
import vn.hoanglan.qlct.nep.ui.AiFragment;
import vn.hoanglan.qlct.nep.ui.BudgetSheet;
import vn.hoanglan.qlct.nep.ui.HomeFragment;
import vn.hoanglan.qlct.nep.ui.NotificationsActivity;
import vn.hoanglan.qlct.nep.ui.ReportsFragment;
import vn.hoanglan.qlct.nep.ui.SharedFragment;
import vn.hoanglan.qlct.nep.ui.TransactionsFragment;
import vn.hoanglan.qlct.nep.ui.Ui;

@dagger.hilt.android.AndroidEntryPoint
public class MainActivity extends AppCompatActivity {
    @javax.inject.Inject
    vn.hoanglan.qlct.data.repo.AuthRepository auth;
    @javax.inject.Inject
    vn.hoanglan.qlct.push.PushRegistrar push;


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
    private com.google.android.material.progressindicator.LinearProgressIndicator appProgressBar;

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
            Intent login = new Intent(this, vn.hoanglan.qlct.nep.ui.AuthActivity.class);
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
        appProgressBar = findViewById(R.id.appProgressBar);

        applyInsets();

        findViewById(R.id.quickAddBtn).setOnClickListener(v -> openAddSheet("manual"));
        findViewById(R.id.notifBtn).setOnClickListener(v -> startActivity(new Intent(this, NotificationsActivity.class)));

        for (int i = 0; i < tabIds.length; i++) {
            final int index = i;
            findViewById(tabIds[i]).setOnClickListener(v -> showTab(index, true));
        }

        currentTab = savedInstanceState == null ? TAB_HOME : savedInstanceState.getInt(STATE_TAB, TAB_HOME);
        if (getIntent() != null && getIntent().hasExtra("open_tab")) {
            currentTab = getIntent().getIntExtra("open_tab", currentTab);
        }
        restoring = savedInstanceState != null;
        showTab(currentTab, false);
        restoring = false;

        vn.hoanglan.qlct.data.remote.SystemStatusService.check(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        repo.setErrorSink(this::showToast);
        repo.addListener(badgeListener);
        updateBadge();
        updateLoading();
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
        updateLoading();
    };

    /** Thanh trên ở Tổng quan: ngày thật + lời chào theo tên người dùng; tab khác ghi sổ / quỹ đang xem. */
    private void updateAppbar() {
        if (appbarKicker == null) return;
        if (currentTab == TAB_HOME) {
            java.time.LocalDate today = vn.hoanglan.qlct.core.DateUtils.today();
            String day = vn.hoanglan.qlct.core.DateUtils.weekday(today.getDayOfWeek()) + ", "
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
        boolean isReSelect = (currentTab == index && !restoring);
        currentTab = Math.max(0, Math.min(TAGS.length - 1, index));
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        if (animate && !isReSelect) {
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

        // Tự động về đầu trang khi chuyển tab hoặc bấm lại tab
        Fragment active = getSupportFragmentManager().findFragmentByTag(TAGS[currentTab]);
        if (active != null && active.getView() != null) {
            View v = active.getView();
            if (v instanceof androidx.core.widget.NestedScrollView) {
                if (isReSelect) {
                    ((androidx.core.widget.NestedScrollView) v).smoothScrollTo(0, 0);
                } else {
                    ((androidx.core.widget.NestedScrollView) v).scrollTo(0, 0);
                }
            } else if (v instanceof android.widget.ScrollView) {
                if (isReSelect) {
                    ((android.widget.ScrollView) v).smoothScrollTo(0, 0);
                } else {
                    ((android.widget.ScrollView) v).scrollTo(0, 0);
                }
            }
        }
    }

    private final Runnable stopLoadingRunnable = this::stopLoading;

    private void updateLoading() {
        if (appProgressBar == null) return;
        boolean isLoading = repo != null && repo.isRefreshing();
        if (isLoading) {
            if (appProgressBar.getVisibility() != View.VISIBLE) {
                appProgressBar.setAlpha(0f);
                appProgressBar.setVisibility(View.VISIBLE);
                appProgressBar.animate().alpha(1f).setDuration(200).start();
            }
            handler.removeCallbacks(stopLoadingRunnable);
            handler.postDelayed(stopLoadingRunnable, 1200);
        } else {
            handler.removeCallbacks(stopLoadingRunnable);
            stopLoading();
        }
    }

    private void stopLoading() {
        if (appProgressBar != null && appProgressBar.getVisibility() == View.VISIBLE) {
            appProgressBar.animate().alpha(0f).setDuration(250).withEndAction(() -> {
                if (appProgressBar != null) appProgressBar.setVisibility(View.GONE);
            }).start();
        }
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
        setIntent(intent);
        if (intent != null && intent.hasExtra("open_tab")) {
            showTab(intent.getIntExtra("open_tab", TAB_HOME), true);
        }
        if (intent != null && intent.getData() != null) {
            android.net.Uri data = intent.getData();
            if (data.toString().contains("reset-password") || "reset-password".equals(data.getHost())) {
                Intent login = new Intent(this, vn.hoanglan.qlct.nep.ui.AuthActivity.class);
                login.setData(data);
                startActivity(login);
                return;
            }
        }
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
        if (isFinishing()) return;
        java.util.List<vn.hoanglan.qlct.data.model.Ledger> list = new java.util.ArrayList<>(repo.ledgers);

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_custom_list, null);
        TextView titleView = dialogView.findViewById(R.id.dialogTitle);
        TextView subtitleView = dialogView.findViewById(R.id.dialogSubtitle);
        LinearLayout itemsContainer = dialogView.findViewById(R.id.dialogItems);

        titleView.setText(R.string.ledger_picker_title);
        subtitleView.setText("Chuyển đổi giữa sổ cá nhân và các quỹ chung");

        androidx.appcompat.app.AlertDialog dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setView(dialogView)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        for (vn.hoanglan.qlct.data.model.Ledger l : list) {
            View row = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
            ImageView icon = row.findViewById(R.id.optionIcon);
            TextView title = row.findViewById(R.id.optionTitle);
            TextView subtitle = row.findViewById(R.id.optionSubtitle);
            ImageView check = row.findViewById(R.id.optionCheck);

            boolean isCurrent = repo.ledger != null && repo.ledger.id.equals(l.id);
            boolean isPersonal = !l.isShared();
            icon.setImageResource(isPersonal ? R.drawable.ic_wallet : R.drawable.ic_users);
            title.setText(l.name);
            String sub = isPersonal ? "Ví chi tiêu cá nhân" : (l.isOwner() ? "Quỹ chung · Chủ quỹ" : "Quỹ chung · Thành viên");
            subtitle.setText(sub);
            check.setVisibility(isCurrent ? View.VISIBLE : View.GONE);
            row.setBackgroundResource(isCurrent ? R.drawable.bg_card_selected : R.drawable.bg_card);

            row.setOnClickListener(v -> {
                repo.selectLedger(l);
                dialog.dismiss();
            });
            itemsContainer.addView(row);
        }

        // Action: Tạo quỹ
        View createRow = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
        ((ImageView) createRow.findViewById(R.id.optionIcon)).setImageResource(R.drawable.ic_plus);
        ((TextView) createRow.findViewById(R.id.optionTitle)).setText(R.string.fund_create);
        ((TextView) createRow.findViewById(R.id.optionSubtitle)).setText("Khởi tạo quỹ mới và mời thành viên");
        createRow.setOnClickListener(v -> {
            dialog.dismiss();
            showCreateFund();
        });
        itemsContainer.addView(createRow);

        // Action: Nhập mã mời
        View joinRow = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
        ((ImageView) joinRow.findViewById(R.id.optionIcon)).setImageResource(R.drawable.ic_key);
        ((TextView) joinRow.findViewById(R.id.optionTitle)).setText(R.string.fund_join);
        ((TextView) joinRow.findViewById(R.id.optionSubtitle)).setText("Tham gia quỹ bằng mã mời 8 ký tự");
        joinRow.setOnClickListener(v -> {
            dialog.dismiss();
            showJoinFund();
        });
        itemsContainer.addView(joinRow);

        dialog.show();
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
                "Cài đặt thông báo & Cảnh báo số dư",
                "Đổi mật khẩu tài khoản",
                getString(repo.aiConsent() ? R.string.account_ai_consent_on : R.string.account_ai_consent_off),
                getString(R.string.account_sign_out)};
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(email.isEmpty() ? getString(R.string.account_title) : getString(R.string.account_title) + " · " + email)
                .setItems(items, (d, which) -> {
                    if (which == 0) editName();
                    else if (which == 1) startActivity(new android.content.Intent(this, vn.hoanglan.qlct.nep.ui.NotificationsActivity.class));
                    else if (which == 2) showChangePasswordDialog();
                    else if (which == 3) repo.setAiConsent(!repo.aiConsent());
                    else confirmSignOut();
                })
                .show();
    }

    private void showChangePasswordDialog() {
        android.view.View dialogView = getLayoutInflater().inflate(R.layout.dialog_change_password, null);
        android.widget.EditText oldPw = dialogView.findViewById(R.id.oldPasswordInput);
        android.widget.EditText newPw = dialogView.findViewById(R.id.newPasswordInput);
        android.widget.EditText confirmPw = dialogView.findViewById(R.id.confirmNewPasswordInput);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle("Đổi mật khẩu tài khoản")
                .setView(dialogView)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Lưu mật khẩu", (dialog, which) -> {
                    String oldVal = oldPw.getText().toString();
                    String newVal = newPw.getText().toString();
                    String confirmVal = confirmPw.getText().toString();

                    if (oldVal.isEmpty()) {
                        showToast("Vui lòng nhập mật khẩu hiện tại!");
                        return;
                    }
                    if (newVal.length() < 6) {
                        showToast("Mật khẩu mới phải có ít nhất 6 ký tự!");
                        return;
                    }
                    if (newVal.equals(oldVal)) {
                        showToast("Mật khẩu mới không được trùng với mật khẩu cũ!");
                        return;
                    }
                    if (!newVal.equals(confirmVal)) {
                        showToast("Mật khẩu xác nhận không khớp!");
                        return;
                    }

                    new Thread(() -> {
                        try {
                            auth.changePassword(oldVal, newVal);
                            runOnUiThread(() -> {
                                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                                        .setTitle("Thành công")
                                        .setMessage("Mật khẩu tài khoản của bạn đã được cập nhật thành công!")
                                        .setPositiveButton(android.R.string.ok, null)
                                        .show();
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> {
                                String msg = e.getMessage() != null ? e.getMessage() : "Không thể đổi mật khẩu, vui lòng kiểm tra lại mật khẩu cũ.";
                                showToast("Lỗi: " + msg);
                            });
                        }
                    }).start();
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
                            Intent login = new Intent(this, vn.hoanglan.qlct.nep.ui.AuthActivity.class)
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
