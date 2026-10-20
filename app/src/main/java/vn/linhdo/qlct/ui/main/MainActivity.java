package vn.linhdo.qlct.ui.main;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.core.view.MenuProvider;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.badge.BadgeUtils;
import com.google.android.material.badge.ExperimentalBadgeUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.databinding.ActivityMainBinding;
import vn.linhdo.qlct.ui.auth.AuthActivity;
import vn.linhdo.qlct.ui.common.Ui;
import vn.linhdo.qlct.ui.notification.PushRegistrar;

/**
 * Khung chính: thanh tiêu đề hiện sổ đang xem (bấm để đổi sổ / tạo / tham gia quỹ), 5 tab điều hướng.
 */
@AndroidEntryPoint
public class MainActivity extends AppCompatActivity {
    public static final String EXTRA_OPEN_NOTIFICATIONS = "open_notifications";
    private static final Set<Integer> TOP_LEVEL = new HashSet<>();

    static {
        TOP_LEVEL.add(R.id.homeFragment);
        TOP_LEVEL.add(R.id.transactionsFragment);
        TOP_LEVEL.add(R.id.insightFragment);
        TOP_LEVEL.add(R.id.fundFragment);
        TOP_LEVEL.add(R.id.statsFragment);
    }

    @Inject
    PushRegistrar push;
    @Inject
    vn.linhdo.qlct.data.repo.ProfileRepository profiles;
    @Inject
    vn.linhdo.qlct.core.AppExecutors executors;

    /** Tên hiển thị cho lời chào "Chào …" (tải một lần, lỗi mạng thì chào chung). */
    private String displayName;

    private ActivityMainBinding b;
    private MainViewModel vm;
    private NavController nav;
    private boolean onTopLevel = true;
    private boolean imeVisible;
    private BadgeDrawable toolbarBadge;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        vn.linhdo.qlct.ui.common.Palette.apply(this);
        super.onCreate(savedInstanceState);
        vm = new ViewModelProvider(this).get(MainViewModel.class);
        if (!vm.isSignedIn()) {
            goToAuth();
            return;
        }
        b = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        setSupportActionBar(b.toolbar);

        NavHostFragment host = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host);
        nav = host.getNavController();
        AppBarConfiguration config = new AppBarConfiguration.Builder(TOP_LEVEL).build();
        NavigationUI.setupWithNavController(b.toolbar, nav, config);
        NavigationUI.setupWithNavController(b.bottomNav, nav);
        nav.addOnDestinationChangedListener((controller, destination, args) -> {
            // Sheet (chi tiết giao dịch) nổi trên màn đang xem: giữ nguyên thanh tiêu đề và thanh tab.
            if (destination instanceof androidx.navigation.FloatingWindow) return;
            onTopLevel = TOP_LEVEL.contains(destination.getId());
            updateTitle(destination);
            updateBottomNav();
            invalidateOptionsMenu();
        });
        addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull android.view.Menu menu, @NonNull android.view.MenuInflater inflater) {
                if (onTopLevel) inflater.inflate(R.menu.main_top, menu);
            }

            @Override
            public void onPrepareMenu(@NonNull android.view.Menu menu) {
                b.toolbar.post(MainActivity.this::attachToolbarBadge);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull android.view.MenuItem item) {
                if (item.getItemId() == R.id.action_theme) {
                    vn.linhdo.qlct.ui.common.ThemeSheet.show(MainActivity.this);
                    return true;
                }
                if (item.getItemId() != R.id.action_notifications) return false;
                nav.navigate(R.id.notificationsFragment);
                return true;
            }
        });
        // Bàn phím mở thì ẩn thanh tab để form còn đủ chỗ (máy màn nhỏ).
        ViewCompat.setOnApplyWindowInsetsListener(b.getRoot(), (v, insets) -> {
            imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            updateBottomNav();
            // Giữ cách xử lý mặc định (fitsSystemWindows) để thanh tiêu đề không chui dưới thanh trạng thái.
            return ViewCompat.onApplyWindowInsets(v, insets);
        });

        b.ledgerLine.setOnClickListener(v -> showLedgerPicker());
        b.greeting.setOnClickListener(v -> nav.navigate(R.id.moreFragment));
        loadDisplayName();

        vm.current().observe(this, ledger -> {
            if (nav.getCurrentDestination() != null) updateTitle(nav.getCurrentDestination());
        });
        vm.unread().observe(this, count -> {
            attachToolbarBadge();
        });
        vm.message().observe(this, e -> {
            String msg = e.take();
            if (msg != null) Ui.snack(b.getRoot(), msg);
        });
        vm.signedOut().observe(this, out -> {
            if (Boolean.TRUE.equals(out)) goToAuth();
        });

        vm.refresh();
        push.register(this);
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (vm != null && b != null) vm.refresh();
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        Uri data = intent.getData();
        if (data != null && "qlct".equals(data.getScheme()) && "invite".equals(data.getHost())) {
            String code = data.getLastPathSegment();
            if (code != null) {
                new MaterialAlertDialogBuilder(this)
                        .setTitle("Tham gia quỹ chung")
                        .setMessage("Bạn được mời vào một quỹ chung với mã " + code.toUpperCase() + ". Tham gia ngay?")
                        .setNegativeButton("Để sau", null)
                        .setPositiveButton("Tham gia", (d, w) -> vm.join(code))
                        .show();
            }
            intent.setData(null);
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_NOTIFICATIONS, false)) {
            intent.removeExtra(EXTRA_OPEN_NOTIFICATIONS);
            nav.navigate(R.id.notificationsFragment);
        }
    }

    /** Chuyển sang một tab chính như khi bấm thanh điều hướng (từ nút trong màn Tổng quan). */
    public void selectTab(int destinationId) {
        b.bottomNav.setSelectedItemId(destinationId);
    }

    /** Thanh tab chỉ hiện ở 5 màn chính và khi bàn phím đóng. */
    private void updateBottomNav() {
        Ui.visible(b.bottomNav, onTopLevel && !imeVisible);
    }

    /** Màn chính: nút chọn sổ thay cho tiêu đề (docs/ui-redesign "Giao dịch"); màn con: tiêu đề của màn. */
    private void updateTitle(NavDestination destination) {
        boolean top = TOP_LEVEL.contains(destination.getId());
        Ui.visible(b.topHeader, top);
        b.toolbar.setSubtitle(null);
        if (top) {
            Ledger l = vm.current().getValue();
            b.toolbar.setTitle("");
            java.time.LocalDate today = vn.linhdo.qlct.core.DateUtils.today();
            String day = vn.linhdo.qlct.core.DateUtils.weekday(today.getDayOfWeek()) + ", "
                    + String.format(java.util.Locale.ROOT, "%02d/%02d", today.getDayOfMonth(), today.getMonthValue());
            b.ledgerLine.setText((l == null ? getString(R.string.app_name) : l.name) + " · " + day);
            b.greeting.setText(displayName == null ? "Xin chào" : "Chào " + displayName);
        }
    }

    private void loadDisplayName() {
        executors.io(() -> {
            try {
                vn.linhdo.qlct.data.model.Profile p = profiles.me(false);
                String name = p == null || p.displayName == null || p.displayName.trim().isEmpty() ? null : p.displayName.trim();
                executors.main(() -> {
                    displayName = name;
                    if (b != null && nav.getCurrentDestination() != null) updateTitle(nav.getCurrentDestination());
                });
            } catch (vn.linhdo.qlct.core.ApiException ignored) {
                // Lỗi mạng: giữ lời chào chung.
            }
        });
    }

    /** Số thông báo chưa đọc trên icon chuông (chỉ có ở màn chính). */
    @OptIn(markerClass = ExperimentalBadgeUtils.class)
    private void attachToolbarBadge() {
        if (b == null || b.toolbar.getMenu().findItem(R.id.action_notifications) == null) return;
        Integer count = vm.unread().getValue();
        if (toolbarBadge == null) toolbarBadge = BadgeDrawable.create(this);
        BadgeUtils.detachBadgeDrawable(toolbarBadge, b.toolbar, R.id.action_notifications);
        if (count == null || count <= 0) return;
        toolbarBadge.setNumber(count);
        BadgeUtils.attachBadgeDrawable(toolbarBadge, b.toolbar, R.id.action_notifications);
    }

    /** Đổi sổ đang xem, tạo quỹ chung mới, hoặc tham gia bằng mã (F3.1 AC4). */
    public void showLedgerPicker() {
        List<Ledger> list = vm.ledgers().getValue();
        if (list == null) list = new ArrayList<>();
        final List<Ledger> ledgers = list;
        List<String> labels = new ArrayList<>();
        Ledger current = vm.current().getValue();
        for (Ledger l : ledgers) {
            String role = l.isShared() ? (l.isOwner() ? " (chủ quỹ)" : " (thành viên)") : "";
            labels.add((current != null && current.id.equals(l.id) ? "✓ " : "    ") + l.name + role);
        }
        labels.add("＋ Tạo quỹ chung mới");
        labels.add("🔑 Tham gia quỹ bằng mã mời");

        new MaterialAlertDialogBuilder(this)
                .setTitle("Chọn sổ")
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    if (which < ledgers.size()) vm.select(ledgers.get(which));
                    else if (which == ledgers.size()) showCreateFund();
                    else showJoin();
                })
                .show();
    }

    public void showCreateFund() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        EditText name = new EditText(this);
        name.setHint("Tên quỹ, ví dụ: Nhà mình");
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        EditText desc = new EditText(this);
        desc.setHint("Mô tả (không bắt buộc)");
        box.addView(name);
        box.addView(desc);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Tạo quỹ chung")
                .setView(box)
                .setNegativeButton("Huỷ", null)
                .setPositiveButton("Tạo", (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) Ui.snack(b.getRoot(), "Hãy nhập tên quỹ.");
                    else vm.createFund(n, desc.getText().toString().trim());
                })
                .show();
    }

    public void showJoin() {
        EditText code = new EditText(this);
        code.setHint("Mã mời 8 ký tự");
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(code, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(this)
                .setTitle("Tham gia quỹ chung")
                .setView(box)
                .setNegativeButton("Huỷ", null)
                .setPositiveButton("Tham gia", (d, w) -> {
                    String c = code.getText().toString().trim();
                    if (c.length() < 8) Ui.snack(b.getRoot(), "Mã mời gồm 8 ký tự.");
                    else vm.join(c);
                })
                .show();
    }

    private void goToAuth() {
        Intent intent = new Intent(this, AuthActivity.class);
        if (getIntent() != null && getIntent().getData() != null) intent.setData(getIntent().getData());
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
