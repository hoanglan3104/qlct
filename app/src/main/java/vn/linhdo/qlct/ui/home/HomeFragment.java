package vn.linhdo.qlct.ui.home;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.databinding.FragmentHomeBinding;
import vn.linhdo.qlct.databinding.ItemActionTileBinding;
import vn.linhdo.qlct.ui.common.Ui;
import vn.linhdo.qlct.ui.main.MainActivity;
import vn.linhdo.qlct.ui.transaction.TransactionAdapter;

/** Tab Tổng quan (docs/ui-upgrade, UI-UPGRADE-PLAN U2.1). Bản đầu: hero, ngân sách, ghi chép nhanh, gần đây. */
@AndroidEntryPoint
public class HomeFragment extends Fragment {
    private FragmentHomeBinding b;
    private HomeViewModel vm;
    private TransactionAdapter recent;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentHomeBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(HomeViewModel.class);
        b.refresh.setOnRefreshListener(vm::load);
        b.add.setOnClickListener(v -> openForm());
        b.report.setOnClickListener(v -> tab(R.id.statsFragment));
        b.seeAll.setOnClickListener(v -> tab(R.id.transactionsFragment));
        b.budgetCard.setOnClickListener(v -> nav().navigate(R.id.budgetFragment));
        quick(b.quickManual, R.drawable.ic_edit_note, "Nhập tay", v -> openForm());
        quick(b.quickReceipt, R.drawable.ic_document_scanner, "Hóa đơn", v -> openScan("auto", "Hóa đơn hoặc bill — để AI tự nhận"));
        quick(b.quickProduct, R.drawable.ic_photo_camera, "Sản phẩm", v -> openScan("product_photo", "Ảnh sản phẩm (nhập giá tay)"));

        recent = new TransactionAdapter(t -> {
            Bundle args = new Bundle();
            args.putString("transactionId", t.id);
            nav().navigate(R.id.transactionDetailFragment, args);
        });
        b.recent.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.recent.setAdapter(recent);

        vm.ledger().observe(getViewLifecycleOwner(), l -> {
            if (l == null) return;
            b.balanceLabel.setText(l.isShared() ? "Số dư quỹ " + l.name : "Số dư");
            recent.setShowCreator(l.isShared());
            vm.load();
        });
        vm.loading().observe(getViewLifecycleOwner(), l -> b.refresh.setRefreshing(Boolean.TRUE.equals(l)));
        vm.summary().observe(getViewLifecycleOwner(), this::showSummary);
        vm.recent().observe(getViewLifecycleOwner(), list -> {
            recent.submitList(TransactionAdapter.group(list));
            Ui.visible(b.recentEmpty, list.isEmpty());
        });
        vm.message().observe(getViewLifecycleOwner(), e -> {
            String m = e.take();
            if (m != null) Ui.snack(b.getRoot(), m);
        });
        // Thêm / sửa / xoá ở màn khác → số liệu tổng quan cập nhật.
        vm.changes().observe(getViewLifecycleOwner(), stamp -> {
            if (stamp != null && stamp != 0L) vm.load();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        vm.load();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void showSummary(HomeViewModel.Summary s) {
        b.balance.setText(Money.format(s.balance));
        b.monthIncome.setText(Money.format(s.monthIncome));
        b.monthExpense.setText(Money.format(s.monthExpense));
        b.budgetTitle.setText("Ngân sách tháng " + DateUtils.today().getMonthValue());
        boolean has = s.budget > 0;
        Ui.visible(b.budgetSet, has);
        Ui.visible(b.budgetEmpty, !has);
        if (!has) return;
        long left = s.budget - s.budgetSpent;
        int pct = (int) Math.round(s.budgetSpent * 100.0 / s.budget);
        b.budgetLeft.setText(Money.format(Math.abs(left)));
        b.budgetLeftLabel.setText(left >= 0 ? "còn lại" : "đã vượt");
        b.budgetLeft.setTextColor(ContextCompat.getColor(requireContext(), left >= 0 ? R.color.text : R.color.danger));
        b.budgetBar.setProgressCompat(Math.min(100, pct), true);
        b.budgetBar.setIndicatorColor(ContextCompat.getColor(requireContext(),
                pct >= 100 ? R.color.danger : pct >= 80 ? R.color.near : R.color.brand));
        b.budgetSpent.setText("Đã chi " + Money.format(s.budgetSpent) + " / " + Money.format(s.budget));
        b.budgetPercent.setText(pct + "%");
        Ui.visible(b.safeRow, left > 0);
        b.safeToday.setText(Money.format(s.safeToday));
    }

    private void quick(ItemActionTileBinding t, int icon, String label, View.OnClickListener onClick) {
        int c = ContextCompat.getColor(requireContext(), R.color.brand);
        t.actionIcon.setImageResource(icon);
        t.actionIcon.setImageTintList(ColorStateList.valueOf(c));
        t.actionIcon.setBackgroundTintList(ColorStateList.valueOf((c & 0x00FFFFFF) | 0x26000000));
        t.actionLabel.setText(label);
        t.action.setOnClickListener(onClick);
    }

    private void openForm() {
        Bundle args = new Bundle();
        args.putString("type", Transaction.EXPENSE);
        args.putString("title", "Thêm khoản chi");
        nav().navigate(R.id.transactionFormFragment, args);
    }

    private void openScan(String kind, String title) {
        Bundle args = new Bundle();
        args.putString("title", title);
        args.putString("kind", kind);
        nav().navigate(R.id.scanFragment, args);
    }

    private void tab(int id) {
        ((MainActivity) requireActivity()).selectTab(id);
    }

    private NavController nav() {
        return NavHostFragment.findNavController(this);
    }
}
