package vn.linhdo.qlct.ui.transaction;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.inputmethod.InputMethodManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.ui.common.Palette;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.data.repo.CategoryRepository;
import vn.linhdo.qlct.data.repo.TransactionRepository;
import vn.linhdo.qlct.databinding.FragmentTransactionsBinding;
import vn.linhdo.qlct.databinding.ItemTransactionsHeaderBinding;
import vn.linhdo.qlct.databinding.SheetFilterBinding;
import vn.linhdo.qlct.ui.common.Ui;

/**
 * Tab Giao dịch (F1.1) và danh sách đã lọc mở từ biểu đồ / thành viên quỹ (F4.2 AC2, F3.2 AC3).
 * Nút Thêm mở sheet (Quét hóa đơn / Bill / Nhập tay / Ảnh sản phẩm): từ màn chính tới lúc lưu ≤ 3 lần chạm (F1.1 AC6).
 */
@AndroidEntryPoint
public class TransactionListFragment extends Fragment {

    @Inject
    CategoryRepository categories;
    @Inject
    AppExecutors executors;
    @Inject
    TransactionRepository transactionsRepo;

    private FragmentTransactionsBinding b;
    private ItemTransactionsHeaderBinding header;
    private SheetFilterBinding filterSheet;
    private BottomSheetDialog filterDialog;
    private TransactionListViewModel vm;
    private TransactionAdapter adapter;
    private boolean filteredMode;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentTransactionsBinding.inflate(inflater, container, false);
        // RecyclerView phải có LayoutManager trước khi dùng làm parent để inflate phần đầu danh sách.
        b.list.setLayoutManager(new LinearLayoutManager(requireContext()));
        header = ItemTransactionsHeaderBinding.inflate(inflater, b.list, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(TransactionListViewModel.class);
        filterSheet = SheetFilterBinding.inflate(getLayoutInflater());
        Bundle args = getArguments();
        filteredMode = args != null && args.containsKey("title");
        if (filteredMode) {
            vm.setFixedFilter(args.getString("categoryId"), args.getString("createdBy"), args.getString("from"),
                    args.getString("to"), args.getBoolean("deletedOnly"));
            Ui.visible(header.balanceCard, false);
            Ui.visible(b.add, false);
            boolean periodFree = args.getString("from") == null && !args.getBoolean("deletedOnly");
            Ui.visible(header.periodRow, periodFree);
            Ui.visible(filterSheet.chipCategory, false);
            Ui.visible(header.categoryScroll, false);
            Ui.visible(header.searchLayout, false);
            // Danh sách lọc trống: chỉ ghi "không có", không mời quét hóa đơn.
            b.emptyTitle.setText("Không có giao dịch nào");
            Ui.visible(b.emptyHint, false);
            Ui.visible(b.emptyScan, false);
        } else {
            // Ô tìm kiếm luôn hiện ở đầu danh sách (docs/ui-upgrade); không cần icon tìm trên thanh tiêu đề.
        }

        adapter = new TransactionAdapter(t -> nav().navigate(R.id.transactionDetailFragment, detailArgs(t.id)));
        b.list.setAdapter(new ConcatAdapter(new HeaderAdapter(header.getRoot()), adapter));
        b.list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (dy > 0 && lm != null && lm.findLastVisibleItemPosition() >= lm.getItemCount() - 30) vm.loadMore();
                // Nút Thêm thu nhỏ khi cuộn xuống, mở rộng khi cuộn lên (docs/ui-redesign).
                if (dy > 8 && b.add.isExtended()) b.add.shrink();
                else if (dy < -8 && !b.add.isExtended()) b.add.extend();
            }
        });
        if (!filteredMode) attachSwipeToDelete();

        b.refresh.setOnRefreshListener(vm::refresh);
        b.retry.setOnClickListener(v -> vm.refresh());
        b.add.setOnClickListener(v -> showAddSheet());
        b.emptyScan.setOnClickListener(v -> {
            if (filtersActive()) clearFilters();
            else openScan("auto", "Quét hóa đơn");
        });
        header.prevMonth.setOnClickListener(v -> vm.shiftMonth(-1));
        header.nextMonth.setOnClickListener(v -> vm.shiftMonth(1));
        header.periodLabel.setOnClickListener(v -> showFilterSheet());
        header.filter.setOnClickListener(v -> showFilterSheet());
        setupFilters();

        vm.ledger().observe(getViewLifecycleOwner(), ledger -> {
            vm.onLedger(ledger);
            adapter.setShowCreator(ledger != null && ledger.isShared());
            if (isResumed() && ledger != null) vm.startPolling(ledger.isShared());
            Ui.visible(filterSheet.chipContribution, ledger != null && ledger.isShared());
            if (!filteredMode) loadCategoryChips(ledger);
        });
        vm.items().observe(getViewLifecycleOwner(), s -> {
            b.refresh.setRefreshing(s.loading && s.data != null);
            List<Object> data = s.data != null ? s.data : new ArrayList<>();
            adapter.submitList(data);
            Ui.visible(b.empty, !s.loading && data.isEmpty() && s.error == null);
            if (!filteredMode) showEmptyState();
            if (s.error != null) Ui.snack(b.getRoot(), s.error);
            updatePeriodRow(data);
        });
        vm.summary().observe(getViewLifecycleOwner(), sum -> updateTiles());
        vm.offlineSince().observe(getViewLifecycleOwner(), since -> {
            Ui.visible(b.offline, since != null);
            if (since != null) b.offlineText.setText(since.isEmpty() ? "Mất kết nối" : "Mất kết nối · đang hiện dữ liệu lúc " + since);
        });
        vm.deleted().observe(getViewLifecycleOwner(), e -> {
            Transaction t = e.take();
            if (t == null) return;
            // "Hoàn tác" 5 giây, gắn vào Activity giống màn chi tiết (F1.1 AC4).
            Snackbar.make(requireActivity().findViewById(android.R.id.content), "Đã xoá \"" + t.title() + "\"", 5000)
                    .setAnchorView(b.add.getVisibility() == View.VISIBLE ? b.add : null)
                    .setAction("Hoàn tác", v -> vm.restore(t.id))
                    .show();
        });
        vm.message().observe(getViewLifecycleOwner(), e -> {
            String m = e.take();
            if (m != null) Ui.snack(b.getRoot(), m);
        });

        // Thêm / sửa / xoá / hoàn tác ở bất kỳ màn nào → tải lại danh sách.
        transactionsRepo.changes().observe(getViewLifecycleOwner(), stamp -> {
            if (stamp != null && stamp != 0L) vm.refresh();
        });
    }

    /** Icon tìm kiếm trên thanh tiêu đề: bấm để hiện / ẩn ô tìm. */
    private final MenuProvider searchMenu = new MenuProvider() {
        @Override
        public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
            inflater.inflate(R.menu.transactions_top, menu);
        }

        @Override
        public boolean onMenuItemSelected(@NonNull MenuItem item) {
            if (item.getItemId() != R.id.action_search || header == null) return false;
            boolean show = header.searchLayout.getVisibility() != View.VISIBLE;
            Ui.visible(header.searchLayout, show);
            if (show) {
                header.search.requestFocus();
                InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                imm.showSoftInput(header.search, InputMethodManager.SHOW_IMPLICIT);
                b.list.scrollToPosition(0);
            } else if (header.search.getText() != null && header.search.getText().length() > 0) {
                header.search.setText("");
                vm.setSearch(null);
            }
            return true;
        }
    };

    /** Hàng kỳ: "Tháng 10/2026" + số giao dịch; ‹ › chỉ khi đang xem theo tháng. */
    private void updatePeriodRow(List<Object> data) {
        if (header == null) return;
        shown = data;
        int count = 0;
        for (Object o : data) if (o instanceof Transaction) count++;
        java.time.LocalDate month = vm.month();
        String title;
        if (month != null) title = "Tháng " + month.getMonthValue() + "/" + month.getYear();
        else if (vm.period() == TransactionListViewModel.Period.ALL) title = "Tất cả thời gian";
        else title = filterSheet.chipCustom.getText().toString();
        header.periodTitle.setText(title);
        header.periodCount.setText(count + (vm.endReached() ? "" : "+") + " giao dịch" + activeFilterNote());
        header.txCount.setText(count + (vm.endReached() ? "" : "+"));
        updateTiles();
        header.prevMonth.setEnabled(month != null);
        header.prevMonth.setAlpha(month != null ? 1f : 0.3f);
        boolean canNext = month != null && month.isBefore(vn.linhdo.qlct.core.DateUtils.startOfMonth(vn.linhdo.qlct.core.DateUtils.today()));
        header.nextMonth.setEnabled(canNext);
        header.nextMonth.setAlpha(canNext ? 1f : 0.3f);
    }

    /** Ghi chú ngắn khi đang lọc thêm loại / danh mục, để biết danh sách không đầy đủ. */
    private String activeFilterNote() {
        int n = 0;
        if (!filterSheet.typeChips.getCheckedChipIds().isEmpty()) n++;
        if (vm.categoryId() != null) n++;
        return n == 0 ? "" : " · đang lọc " + n;
    }

    /**
     * 3 ô Chi · Thu · Giao dịch. Đang lọc (danh mục / loại / tìm kiếm) và đã tải đủ danh sách → cộng từ các dòng đang
     * hiện, để cả 3 ô cùng theo bộ lọc; còn lại dùng tổng cả kỳ từ RPC (chính xác cả khi danh sách đang phân trang).
     */
    /** Dữ liệu đang hiện (submitList chạy bất đồng bộ nên không đọc lại từ adapter). */
    private List<Object> shown = new ArrayList<>();

    private void updateTiles() {
        if (header == null) return;
        TransactionListViewModel.Summary sum = vm.summary().getValue();
        long income = sum == null ? 0 : sum.periodIncome;
        long expense = sum == null ? 0 : sum.periodExpense;
        if (filtersActive() && vm.endReached()) {
            income = 0;
            expense = 0;
            for (Object o : shown) {
                if (!(o instanceof Transaction)) continue;
                Transaction t = (Transaction) o;
                if (t.isIncoming()) income += t.amount;
                else expense += t.amount;
            }
        }
        header.monthIncome.setText(Money.format(income));
        header.monthExpense.setText(Money.format(expense));
    }

    private boolean filtersActive() {
        String q = header.search.getText() == null ? "" : header.search.getText().toString().trim();
        return !q.isEmpty() || vm.categoryId() != null || !filterSheet.typeChips.getCheckedChipIds().isEmpty();
    }

    /** Trống vì đang lọc → "Không tìm thấy giao dịch" + Xóa bộ lọc; trống thật → mời quét hóa đơn. */
    private void showEmptyState() {
        boolean filtered = filtersActive();
        b.emptyTitle.setText(filtered ? "Không tìm thấy giao dịch" : "Chưa có giao dịch nào");
        b.emptyHint.setText(filtered ? "Thử từ khóa khác hoặc bỏ bộ lọc danh mục." : "Chụp một hóa đơn, AI sẽ điền sẵn giúp bạn.");
        b.emptyScan.setText(filtered ? "Xóa bộ lọc" : "Quét hóa đơn");
        b.emptyScan.setIcon(filtered ? null : ContextCompat.getDrawable(requireContext(), R.drawable.ic_document_scanner));
    }

    private void clearFilters() {
        header.search.setText("");
        vm.setSearch(null);
        filterSheet.typeChips.clearCheck();
        if (allChipId != View.NO_ID) header.categoryChips.check(allChipId);
        vm.setCategory(null);
    }

    private int allChipId = View.NO_ID;
    private String chipsLedger;

    /** Chip danh mục cuộn ngang: "Tất cả" + danh mục của sổ đang xem; chọn là lọc ngay. */
    private void loadCategoryChips(Ledger ledger) {
        if (ledger == null || ledger.id.equals(chipsLedger)) return;
        chipsLedger = ledger.id;
        executors.io(() -> {
            try {
                List<Category> list = categories.categories(ledger.id);
                executors.main(() -> {
                    if (b == null) return;
                    header.categoryChips.removeAllViews();
                    com.google.android.material.chip.Chip all = chip("Tất cả");
                    allChipId = all.getId();
                    header.categoryChips.addView(all);
                    for (Category c : list) {
                        // Danh mục đóng góp chỉ có nghĩa trong quỹ chung.
                        if (Transaction.CONTRIBUTION.equals(c.type) && !ledger.isShared()) continue;
                        com.google.android.material.chip.Chip ch = chip(c.name);
                        ch.setTag(c.id);
                        header.categoryChips.addView(ch);
                    }
                    header.categoryChips.check(allChipId);
                    header.categoryChips.setOnCheckedStateChangeListener((g, ids) -> {
                        if (ids.isEmpty()) return;
                        Object tag = g.findViewById(ids.get(0)).getTag();
                        String id = tag == null ? null : tag.toString();
                        if (!java.util.Objects.equals(id, vm.categoryId())) vm.setCategory(id);
                    });
                });
            } catch (Exception e) {
                executors.main(() -> Ui.snack(b == null ? null : b.getRoot(), e.getMessage()));
            }
        });
    }

    private com.google.android.material.chip.Chip chip(String text) {
        com.google.android.material.chip.Chip c = new com.google.android.material.chip.Chip(requireContext());
        c.setId(View.generateViewId());
        c.setText(text);
        c.setCheckable(true);
        return c;
    }

    @Override
    public void onResume() {
        super.onResume();
        Ledger l = vm.ledger().getValue();
        if (l != null) vm.startPolling(l.isShared());
        vm.refresh();
    }

    @Override
    public void onPause() {
        super.onPause();
        vm.stopPolling();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (filterDialog != null) filterDialog.dismiss();
        filterDialog = null;
        b = null;
        header = null;
    }

    private void showFilterSheet() {
        if (filterDialog == null) {
            filterDialog = new BottomSheetDialog(requireContext());
            if (filterSheet.getRoot().getParent() instanceof ViewGroup) ((ViewGroup) filterSheet.getRoot().getParent()).removeView(filterSheet.getRoot());
            filterDialog.setContentView(filterSheet.getRoot());
        }
        filterDialog.show();
    }

    private void setupFilters() {
        filterSheet.periodChips.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_custom) return; // xử lý ở click: mở lịch chọn khoảng ngày
            filterSheet.chipCustom.setText("Chọn ngày…");
            vm.setPeriod(id == R.id.chip_last_month ? TransactionListViewModel.Period.LAST_MONTH
                    : id == R.id.chip_all_time ? TransactionListViewModel.Period.ALL : TransactionListViewModel.Period.THIS_MONTH);
        });
        filterSheet.chipCustom.setOnClickListener(v -> pickRange());
        filterSheet.typeChips.setOnCheckedStateChangeListener((group, ids) -> {
            String type = null;
            if (!ids.isEmpty()) {
                int id = ids.get(0);
                type = id == R.id.chip_income ? Transaction.INCOME : id == R.id.chip_contribution ? Transaction.CONTRIBUTION : Transaction.EXPENSE;
            }
            vm.setType(type);
        });
        Ui.onSubmit(header.search, () -> vm.setSearch(header.search.getText() == null ? null : header.search.getText().toString()));
        header.searchLayout.setEndIconOnClickListener(v -> {
            header.search.setText("");
            vm.setSearch(null);
        });
        filterSheet.chipCategory.setOnClickListener(v -> pickCategory());
        filterSheet.clearFilters.setOnClickListener(v -> {
            filterSheet.typeChips.clearCheck();
            filterSheet.chipCategory.setChecked(false);
            filterSheet.chipCategory.setText("Tất cả danh mục");
            if (allChipId != View.NO_ID) header.categoryChips.check(allChipId);
            vm.setCategory(null);
            filterSheet.periodChips.check(R.id.chip_this_month);
        });
        // ‹ › đổi tháng thì chip kỳ trong sheet theo cho khớp.
        vm.items().observe(getViewLifecycleOwner(), s -> restorePeriodChip());
    }

    /** Lọc theo khoảng ngày bất kỳ (F1.1 AC5). */
    private void pickRange() {
        com.google.android.material.datepicker.MaterialDatePicker<androidx.core.util.Pair<Long, Long>> picker =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.dateRangePicker()
                        .setTitleText("Chọn khoảng ngày")
                        .build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel == null || sel.first == null || sel.second == null) return;
            java.time.LocalDate from = java.time.Instant.ofEpochMilli(sel.first).atZone(java.time.ZoneOffset.UTC).toLocalDate();
            java.time.LocalDate to = java.time.Instant.ofEpochMilli(sel.second).atZone(java.time.ZoneOffset.UTC).toLocalDate();
            filterSheet.chipCustom.setText(vn.linhdo.qlct.core.DateUtils.display(from) + " – " + vn.linhdo.qlct.core.DateUtils.display(to));
            vm.setCustomRange(from, to);
        });
        picker.addOnNegativeButtonClickListener(v -> restorePeriodChip());
        picker.addOnCancelListener(d -> restorePeriodChip());
        picker.show(getChildFragmentManager(), "range");
    }

    /** Chip kỳ trong sheet theo kỳ đang áp dụng. */
    private void restorePeriodChip() {
        if (header == null) return;
        switch (vm.period()) {
            case LAST_MONTH:
                filterSheet.periodChips.check(R.id.chip_last_month);
                break;
            case ALL:
                filterSheet.periodChips.check(R.id.chip_all_time);
                break;
            case CUSTOM:
                if (vm.month() == null) filterSheet.periodChips.check(R.id.chip_custom);
                else filterSheet.periodChips.clearCheck();
                break;
            default:
                filterSheet.periodChips.check(R.id.chip_this_month);
        }
    }

    /** Vuốt dòng sang trái để xoá, Snackbar "Hoàn tác" (docs/ui-redesign "Thêm giao dịch & trạng thái"). */
    private void attachSwipeToDelete() {
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
            private final ColorDrawable bg = new ColorDrawable();

            @Override
            public int getSwipeDirs(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh) {
                return vh instanceof TransactionAdapter.RowHolder ? ItemTouchHelper.LEFT : 0;
            }

            @Override
            public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder a, @NonNull RecyclerView.ViewHolder c) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int direction) {
                Transaction t = adapter.transactionAt(vh.getBindingAdapterPosition());
                if (t != null) vm.delete(t);
                else adapter.notifyItemChanged(vh.getBindingAdapterPosition());
            }

            @Override
            public void onChildDraw(@NonNull android.graphics.Canvas c, @NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh,
                                    float dX, float dY, int state, boolean active) {
                View row = vh.itemView;
                if (dX < 0) {
                    bg.setColor(Palette.color(requireContext(), R.color.danger));
                    bg.setBounds(row.getRight() + (int) dX, row.getTop(), row.getRight(), row.getBottom());
                    bg.draw(c);
                    android.graphics.drawable.Drawable icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_delete);
                    if (icon != null) {
                        icon.setTint(0xFFFFFFFF);
                        int size = icon.getIntrinsicHeight();
                        int top = row.getTop() + (row.getHeight() - size) / 2;
                        int right = row.getRight() - size;
                        icon.setBounds(right - size, top, right, top + size);
                        icon.draw(c);
                    }
                }
                super.onChildDraw(c, rv, vh, dX, dY, state, active);
            }
        }).attachToRecyclerView(b.list);
    }

    private void pickCategory() {
        Ledger ledger = vm.ledger().getValue();
        if (ledger == null) return;
        executors.io(() -> {
            try {
                List<Category> list = categories.categories(ledger.id);
                executors.main(() -> {
                    if (b == null) return;
                    String[] names = new String[list.size() + 1];
                    names[0] = "Tất cả danh mục";
                    for (int i = 0; i < list.size(); i++) names[i + 1] = list.get(i).name;
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle("Lọc theo danh mục")
                            .setItems(names, (d, which) -> {
                                vm.setCategory(which == 0 ? null : list.get(which - 1).id);
                                filterSheet.chipCategory.setText(which == 0 ? "Tất cả danh mục" : names[which]);
                                filterSheet.chipCategory.setChecked(which != 0);
                            })
                            .show();
                });
            } catch (Exception e) {
                executors.main(() -> Ui.snack(b == null ? null : b.getRoot(), e.getMessage()));
            }
        });
    }

    /** Sheet Thêm giao dịch 3 tab, dùng chung với Tổng quan (AddSheet). */
    private void showAddSheet() {
        Ledger l = vm.ledger().getValue();
        AddSheet.show(this, l != null && l.isShared());
    }

    private void openScan(String kind, String title) {
        Bundle args = new Bundle();
        args.putString("title", title);
        args.putString("kind", kind);
        nav().navigate(R.id.scanFragment, args);
    }

    private void openForm(String type) {
        Bundle args = new Bundle();
        args.putString("type", type);
        args.putString("title", "Thêm " + Ui.typeLabel(type).toLowerCase());
        nav().navigate(R.id.transactionFormFragment, args);
    }

    static Bundle detailArgs(String id) {
        Bundle args = new Bundle();
        args.putString("transactionId", id);
        return args;
    }

    private NavController nav() {
        return NavHostFragment.findNavController(this);
    }

    /** Adapter một phần tử để phần đầu (số dư, bộ lọc) cuộn cùng danh sách. */
    static final class HeaderAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final View view;

        HeaderAdapter(View view) {
            this.view = view;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
            return new RecyclerView.ViewHolder(view) {};
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {}

        @Override
        public int getItemCount() {
            return 1;
        }

        @Override
        public int getItemViewType(int position) {
            return 100;
        }
    }
}
