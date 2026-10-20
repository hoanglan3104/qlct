package vn.linhdo.qlct.ui.transaction;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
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
import vn.linhdo.qlct.ui.common.Ui;

/**
 * Tab Giao dịch (F1.1) và danh sách đã lọc mở từ biểu đồ / thành viên quỹ (F4.2 AC2, F3.2 AC3).
 * Nút Thêm mở thẳng form khoản chi: từ màn chính tới lúc lưu ≤ 3 lần chạm (F1.1 AC6).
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
        Bundle args = getArguments();
        filteredMode = args != null && args.containsKey("title");
        if (filteredMode) {
            vm.setFixedFilter(args.getString("categoryId"), args.getString("createdBy"), args.getString("from"),
                    args.getString("to"), args.getBoolean("deletedOnly"));
            Ui.visible(header.balanceCard, false);
            Ui.visible(b.add, false);
            Ui.visible(b.scan, false);
            Ui.visible(header.periodChips, args.getString("from") == null && !args.getBoolean("deletedOnly"));
            Ui.visible(header.chipCustom, args.getString("from") == null && !args.getBoolean("deletedOnly"));
            Ui.visible(header.chipCategory, false);
        }

        adapter = new TransactionAdapter(t -> nav().navigate(R.id.transactionDetailFragment, detailArgs(t.id)));
        b.list.setAdapter(new ConcatAdapter(new HeaderAdapter(header.getRoot()), adapter));
        b.list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (dy > 0 && lm != null && lm.findLastVisibleItemPosition() >= lm.getItemCount() - 30) vm.loadMore();
            }
        });

        b.refresh.setOnRefreshListener(vm::refresh);
        b.add.setOnClickListener(v -> openForm(Transaction.EXPENSE));
        b.add.setOnLongClickListener(v -> {
            showAddMenu();
            return true;
        });
        b.scan.setOnClickListener(v -> showScanMenu());
        setupFilters();

        vm.ledger().observe(getViewLifecycleOwner(), ledger -> {
            vm.onLedger(ledger);
            adapter.setShowCreator(ledger != null && ledger.isShared());
            if (isResumed() && ledger != null) vm.startPolling(ledger.isShared());
            Ui.visible(header.chipContribution, ledger != null && ledger.isShared());
        });
        vm.items().observe(getViewLifecycleOwner(), s -> {
            b.refresh.setRefreshing(s.loading && s.data != null);
            List<Object> data = s.data != null ? s.data : new ArrayList<>();
            adapter.submitList(data);
            Ui.visible(b.empty, !s.loading && data.isEmpty() && s.error == null);
            if (s.error != null) Ui.snack(b.getRoot(), s.error);
        });
        vm.summary().observe(getViewLifecycleOwner(), sum -> {
            Ui.balance(header.balance, sum.balance.balance);
            header.monthIncome.setText("Thu tháng này\n" + Money.format(sum.monthIncome));
            header.monthExpense.setText("Chi tháng này\n" + Money.format(sum.monthExpense));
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
        b = null;
        header = null;
    }

    private void setupFilters() {
        header.periodChips.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_custom) return; // xử lý ở click: mở lịch chọn khoảng ngày
            header.chipCustom.setText("Chọn ngày…");
            vm.setPeriod(id == R.id.chip_last_month ? TransactionListViewModel.Period.LAST_MONTH
                    : id == R.id.chip_all_time ? TransactionListViewModel.Period.ALL : TransactionListViewModel.Period.THIS_MONTH);
        });
        header.chipCustom.setOnClickListener(v -> pickRange());
        header.typeChips.setOnCheckedStateChangeListener((group, ids) -> {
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
        header.chipCategory.setOnClickListener(v -> pickCategory());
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
            header.chipCustom.setText(vn.linhdo.qlct.core.DateUtils.display(from) + " – " + vn.linhdo.qlct.core.DateUtils.display(to));
            vm.setCustomRange(from, to);
        });
        picker.addOnNegativeButtonClickListener(v -> restorePeriodChip());
        picker.addOnCancelListener(d -> restorePeriodChip());
        picker.show(getChildFragmentManager(), "range");
    }

    /** Huỷ chọn ngày → chip quay về kỳ đang áp dụng. */
    private void restorePeriodChip() {
        if (header == null) return;
        switch (vm.period()) {
            case LAST_MONTH:
                header.periodChips.check(R.id.chip_last_month);
                break;
            case ALL:
                header.periodChips.check(R.id.chip_all_time);
                break;
            case CUSTOM:
                break;
            default:
                header.periodChips.check(R.id.chip_this_month);
        }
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
                                header.chipCategory.setText(which == 0 ? "Danh mục" : names[which]);
                                header.chipCategory.setChecked(which != 0);
                            })
                            .show();
                });
            } catch (Exception e) {
                executors.main(() -> Ui.snack(b == null ? null : b.getRoot(), e.getMessage()));
            }
        });
    }

    private void showAddMenu() {
        Ledger l = vm.ledger().getValue();
        boolean shared = l != null && l.isShared();
        String[] options = shared
                ? new String[]{"Khoản chi", "Khoản thu", "Đóng góp vào quỹ"}
                : new String[]{"Khoản chi", "Khoản thu"};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Thêm")
                .setItems(options, (d, which) -> openForm(which == 0 ? Transaction.EXPENSE : which == 1 ? Transaction.INCOME : Transaction.CONTRIBUTION))
                .show();
    }

    private void showScanMenu() {
        // "auto": AI tự nhận là hóa đơn hay bill chuyển khoản (F1.2 AC1).
        String[] options = {"Hóa đơn mua hàng", "Bill chuyển khoản", "Hóa đơn hoặc bill — để AI tự nhận", "Ảnh sản phẩm (nhập giá tay)"};
        String[] kinds = {"receipt", "transfer_slip", "auto", "product_photo"};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Ghi bằng ảnh")
                .setItems(options, (d, which) -> {
                    Bundle args = new Bundle();
                    args.putString("title", options[which]);
                    args.putString("kind", kinds[which]);
                    nav().navigate(R.id.scanFragment, args);
                })
                .show();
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
