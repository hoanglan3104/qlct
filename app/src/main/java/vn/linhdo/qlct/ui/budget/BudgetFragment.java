package vn.linhdo.qlct.ui.budget;

import android.Manifest;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.BudgetStatus;
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.databinding.FragmentBudgetBinding;
import vn.linhdo.qlct.databinding.ItemBudgetBinding;
import vn.linhdo.qlct.ui.common.MoneyInputWatcher;
import vn.linhdo.qlct.ui.common.Ui;
import vn.linhdo.qlct.ui.notification.Notifier;

@AndroidEntryPoint
public class BudgetFragment extends Fragment {
    @Inject
    AppExecutors executors;

    private FragmentBudgetBinding b;
    private BudgetViewModel vm;

    private final ActivityResultLauncher<String> askNotifications = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted && b != null) Ui.snack(b.getRoot(), "Bạn sẽ chỉ thấy cảnh báo trong mục Thông báo của app.");
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentBudgetBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(BudgetViewModel.class);
        b.prev.setOnClickListener(v -> vm.shift(-1));
        b.next.setOnClickListener(v -> vm.shift(1));
        b.refresh.setOnRefreshListener(vm::load);
        b.add.setOnClickListener(v -> edit(null));

        vm.ledger().observe(getViewLifecycleOwner(), l -> {
            Ui.visible(b.add, vm.canEdit());
            if (l != null && !vm.canEdit()) b.hint.setText("Chỉ chủ quỹ được đặt ngân sách cho quỹ chung.");
            vm.load();
        });
        vm.month().observe(getViewLifecycleOwner(), m -> b.month.setText("Tháng " + DateUtils.month(m)));
        vm.loading().observe(getViewLifecycleOwner(), l -> b.refresh.setRefreshing(l));
        vm.items().observe(getViewLifecycleOwner(), this::show);
        vm.message().observe(getViewLifecycleOwner(), e -> {
            String m = e.take();
            if (m != null) Ui.snack(b.getRoot(), m);
        });
        vm.savedFirstBudget().observe(getViewLifecycleOwner(), e -> {
            // Xin quyền thông báo đúng lúc người dùng vừa cần nó, không xin ngay khi mở app (DESIGN mục 7).
            if (e.take() != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Notifier.canPost(requireContext())) {
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void show(List<BudgetStatus> list) {
        b.list.removeAllViews();
        Ui.visible(b.empty, list.isEmpty());
        java.time.LocalDate today = vn.linhdo.qlct.core.DateUtils.today();
        int daysLeft = today.lengthOfMonth() - today.getDayOfMonth() + 1;
        // Gợi ý "tối đa mỗi ngày" chỉ có nghĩa với tháng đang diễn ra.
        boolean currentMonth = today.withDayOfMonth(1).equals(vm.month().getValue());
        for (BudgetStatus s : list) {
            ItemBudgetBinding row = ItemBudgetBinding.inflate(getLayoutInflater(), b.list, false);
            row.name.setText(s.categoryName);
            int pct = (int) Math.round(s.percent);
            int color = pct >= 100 ? R.color.danger : pct >= 80 ? R.color.near : R.color.brand;
            row.percent.setText(pct + "%");
            row.percent.setTextColor(ContextCompat.getColor(requireContext(), pct >= 100 ? R.color.danger : pct >= 80 ? R.color.warn : R.color.text_2));
            row.bar.setProgressCompat(Math.min(100, pct), false);
            row.bar.setIndicatorColor(ContextCompat.getColor(requireContext(), color));
            long left = s.amount - s.spent;
            row.leftLabel.setText(left >= 0 ? "Còn lại" : "Đã vượt");
            row.left.setText(Money.format(Math.abs(left)));
            row.left.setTextColor(ContextCompat.getColor(requireContext(), left >= 0 ? R.color.text : R.color.danger));
            row.detail.setText("Đã chi " + Money.format(s.spent) + " / " + Money.format(s.amount)
                    + (left > 0 && currentMonth ? " · nên chi tối đa " + Money.format(left / daysLeft) + " mỗi ngày tới hết tháng" : ""));
            // Vượt / sắp chạm: icon + câu chữ, không chỉ dựa vào màu thanh.
            if (pct >= 80) {
                Ui.visible(row.status, true);
                row.status.setText(pct >= 100 ? "Đã vượt ngân sách tháng này" : "Sắp chạm ngân sách — còn " + (100 - pct) + "%");
                row.status.setTextColor(ContextCompat.getColor(requireContext(), pct >= 100 ? R.color.danger : R.color.warn));
                row.status.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_warning, 0, 0, 0);
                androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(row.status,
                        android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), pct >= 100 ? R.color.danger : R.color.warn)));
            }
            if (vm.canEdit()) row.getRoot().setOnClickListener(v -> edit(s));
            b.list.addView(row.getRoot());
        }
    }

    private void edit(@Nullable BudgetStatus existing) {
        executors.io(() -> {
            try {
                List<Category> cats = vm.expenseCategories();
                executors.main(() -> showDialog(existing, cats));
            } catch (Exception e) {
                executors.main(() -> Ui.snack(b == null ? null : b.getRoot(), e.getMessage()));
            }
        });
    }

    /** Sheet chỉnh ngân sách (U5.4): áp dụng cho tổng hoặc một danh mục, số tiền to + chip nhập nhanh. */
    private void showDialog(@Nullable BudgetStatus existing, List<Category> cats) {
        if (b == null) return;
        List<String> names = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        names.add("Tổng chi tiêu");
        ids.add(null);
        for (Category c : cats) {
            names.add(c.name);
            ids.add(c.id);
        }
        com.google.android.material.bottomsheet.BottomSheetDialog dialog = new com.google.android.material.bottomsheet.BottomSheetDialog(requireContext());
        vn.linhdo.qlct.databinding.SheetBudgetBinding s = vn.linhdo.qlct.databinding.SheetBudgetBinding.inflate(getLayoutInflater());
        s.category.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));
        final int[] picked = {0};
        s.category.setText(names.get(0), false);
        s.category.setOnItemClickListener((parent, v, pos, id) -> picked[0] = pos);
        MoneyInputWatcher.attach(s.amount);
        s.chip000.setOnClickListener(v -> {
            Long cur = MoneyInputWatcher.value(s.amount);
            if (cur != null && cur > 0) s.amount.setText(Money.group(cur * 1000));
        });
        s.chip1m.setOnClickListener(v -> s.amount.setText(Money.group(1_000_000)));
        s.chip3m.setOnClickListener(v -> s.amount.setText(Money.group(3_000_000)));
        s.chip5m.setOnClickListener(v -> s.amount.setText(Money.group(5_000_000)));
        if (existing != null) {
            s.title.setText("Sửa ngân sách " + existing.categoryName);
            picked[0] = Math.max(0, ids.indexOf(existing.categoryId));
            s.category.setText(names.get(picked[0]), false);
            s.categoryLayout.setEnabled(false);
            s.amount.setText(Money.group(existing.amount));
            Ui.visible(s.delete, true);
            s.delete.setOnClickListener(v -> {
                dialog.dismiss();
                vm.delete(existing.budgetId);
            });
        }
        s.save.setOnClickListener(v -> {
            Long value = MoneyInputWatcher.value(s.amount);
            if (value == null || value <= 0) {
                s.amount.setError("Nhập hạn mức");
                return;
            }
            dialog.dismiss();
            vm.save(ids.get(picked[0]), value);
        });
        dialog.setContentView(s.getRoot());
        dialog.show();
    }
}
