package vn.linhdo.qlct.ui.stats;

import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.listener.OnChartValueSelectedListener;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.CategoryStat;
import vn.linhdo.qlct.data.model.MonthCompare;
import vn.linhdo.qlct.data.model.PeriodStat;
import vn.linhdo.qlct.databinding.FragmentStatsBinding;
import vn.linhdo.qlct.ui.common.Charts;
import vn.linhdo.qlct.ui.common.Ui;

/** Tab Thống kê: F4.1 (cột thu / chi), F4.2 (cơ cấu danh mục), F4.3 (so sánh tháng). */
@AndroidEntryPoint
public class StatsFragment extends Fragment {
    private FragmentStatsBinding b;
    private StatsViewModel vm;
    private List<PeriodStat> currentPeriods = new ArrayList<>();
    private List<CategoryStat> currentCategories = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentStatsBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(StatsViewModel.class);
        Charts.styleBar(b.barChart);
        Charts.stylePie(b.pieChart);

        b.granularity.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            vm.setGranularity(id == R.id.g_day ? StatsViewModel.Granularity.DAY
                    : id == R.id.g_week ? StatsViewModel.Granularity.WEEK
                    : id == R.id.g_month ? StatsViewModel.Granularity.MONTH : StatsViewModel.Granularity.YEAR);
        });
        b.prev.setOnClickListener(v -> vm.shift(-1));
        b.next.setOnClickListener(v -> vm.shift(1));
        b.refresh.setOnRefreshListener(vm::load);
        b.month1.setOnClickListener(v -> pickMonth(1));
        b.month2.setOnClickListener(v -> pickMonth(2));

        b.barChart.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(Entry e, Highlight h) {
                int i = (int) Math.floor(e.getX());
                if (i < 0 || i >= currentPeriods.size()) return;
                PeriodStat p = currentPeriods.get(i);
                StatsViewModel.Range r = vm.range().getValue();
                b.selected.setText(StatsViewModel.bucketTitle(r.granularity, p.bucket)
                        + ": thu " + Money.format(p.income + p.contribution) + " · chi " + Money.format(p.expense));
            }

            @Override
            public void onNothingSelected() {
                b.selected.setText("Chạm vào cột để xem số tiền chính xác");
            }
        });
        b.pieChart.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(Entry e, Highlight h) {
                int i = (int) h.getX();
                if (i >= 0 && i < currentCategories.size()) openCategory(currentCategories.get(i));
            }

            @Override
            public void onNothingSelected() {}
        });

        vm.ledger().observe(getViewLifecycleOwner(), vm::onLedger);
        vm.loading().observe(getViewLifecycleOwner(), l -> b.refresh.setRefreshing(l));
        vm.range().observe(getViewLifecycleOwner(), r -> b.period.setText(r.label));
        vm.periods().observe(getViewLifecycleOwner(), this::showPeriods);
        vm.byCategory().observe(getViewLifecycleOwner(), this::showCategories);
        vm.compareMonths().observe(getViewLifecycleOwner(), m -> {
            b.month1.setText("Tháng " + DateUtils.month(m[0]));
            b.month2.setText("Tháng " + DateUtils.month(m[1]));
        });
        vm.compare().observe(getViewLifecycleOwner(), this::showCompare);
        vm.message().observe(getViewLifecycleOwner(), e -> {
            String m = e.take();
            if (m != null) Ui.snack(b.getRoot(), m);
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

    private void showPeriods(List<PeriodStat> list) {
        currentPeriods = list;
        StatsViewModel.Range r = vm.range().getValue();
        long income = 0;
        long expense = 0;
        List<BarEntry> inc = new ArrayList<>();
        List<BarEntry> exp = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            PeriodStat p = list.get(i);
            // Đóng góp quỹ tính là tiền vào, cùng cột với khoản thu (BR-4).
            inc.add(new BarEntry(i, p.income + p.contribution));
            exp.add(new BarEntry(i, p.expense));
            labels.add(StatsViewModel.bucketLabel(r.granularity, p.bucket));
            income += p.income + p.contribution;
            expense += p.expense;
        }
        b.totalIncome.setText("Tổng thu\n" + Money.format(income));
        b.totalExpense.setText("Tổng chi\n" + Money.format(expense));
        b.selected.setText("Chạm vào cột để xem số tiền chính xác");

        if (income == 0 && expense == 0) {
            b.barChart.clear();
            return;
        }
        BarDataSet a = new BarDataSet(inc, "Thu");
        a.setColor(ContextCompat.getColor(requireContext(), R.color.chart_income));
        a.setDrawValues(false);
        BarDataSet c = new BarDataSet(exp, "Chi");
        c.setColor(ContextCompat.getColor(requireContext(), R.color.chart_expense));
        c.setDrawValues(false);
        BarData data = new BarData(a, c);
        float groupSpace = 0.2f;
        float barSpace = 0.02f;
        data.setBarWidth(0.38f);
        b.barChart.setData(data);
        b.barChart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        b.barChart.getXAxis().setAxisMinimum(0f);
        b.barChart.getXAxis().setAxisMaximum(list.size());
        b.barChart.getXAxis().setLabelCount(Math.min(list.size(), 12));
        b.barChart.groupBars(0f, groupSpace, barSpace);
        b.barChart.animateY(400);
        b.barChart.invalidate();
    }

    private void showCategories(List<CategoryStat> list) {
        currentCategories = list;
        b.categoryList.removeAllViews();
        if (list.isEmpty()) {
            b.pieChart.clear();
            return;
        }
        long total = 0;
        List<PieEntry> entries = new ArrayList<>();
        for (CategoryStat c : list) {
            entries.add(new PieEntry(c.amount, c.categoryName));
            total += c.amount;
        }
        PieDataSet set = new PieDataSet(entries, "");
        set.setColors(Charts.PALETTE);
        set.setDrawValues(false);
        set.setSliceSpace(2f);
        b.pieChart.setData(new PieData(set));
        b.pieChart.setCenterText("Tổng chi\n" + Money.format(total));
        b.pieChart.animateY(400);
        b.pieChart.invalidate();

        for (int i = 0; i < list.size(); i++) {
            CategoryStat c = list.get(i);
            TextView row = new TextView(requireContext());
            row.setText(String.format(Locale.ROOT, "●  %s — %s (%s%%, %d giao dịch)", c.categoryName, Money.format(c.amount),
                    c.percent == null ? "0" : String.valueOf(c.percent).replace('.', ','), c.txCount));
            row.setTextColor(Charts.PALETTE[i % Charts.PALETTE.length]);
            row.setPadding(0, dp(6), 0, dp(6));
            TypedValue tv = new TypedValue();
            requireContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            row.setBackgroundResource(tv.resourceId);
            row.setOnClickListener(v -> openCategory(c));
            b.categoryList.addView(row);
        }
    }

    /** Chạm danh mục → danh sách giao dịch của danh mục trong kỳ (F4.2 AC2). */
    private void openCategory(CategoryStat c) {
        StatsViewModel.Range r = vm.range().getValue();
        Bundle args = new Bundle();
        args.putString("title", c.categoryName + " · " + r.label);
        args.putString("categoryId", c.categoryId);
        args.putString("from", r.from.toString());
        args.putString("to", r.to.toString());
        NavHostFragment.findNavController(this).navigate(R.id.filteredTransactionsFragment, args);
    }

    private void showCompare(List<MonthCompare> rows) {
        b.compareTable.removeAllViews();
        LocalDate[] months = vm.compareMonths().getValue();
        b.compareTable.addView(row(true, "Danh mục", "T" + months[0].getMonthValue(), "T" + months[1].getMonthValue(), "Thay đổi", 0));
        long t1 = 0;
        long t2 = 0;
        for (MonthCompare m : rows) {
            String pct = m.pct == null ? (m.amount2 > 0 ? "mới" : "—") : (m.pct > 0 ? "+" : "") + Math.round(m.pct) + "%";
            int color = m.diff > 0 ? R.color.money_out : m.diff < 0 ? R.color.money_in : 0;
            b.compareTable.addView(row(false, m.categoryName, Money.compact(m.amount1), Money.compact(m.amount2), pct, color));
            t1 += m.amount1;
            t2 += m.amount2;
        }
        String totalPct = t1 == 0 ? "—" : ((t2 - t1) * 100 / t1 > 0 ? "+" : "") + (t2 - t1) * 100 / t1 + "%";
        b.compareTable.addView(row(true, "Tổng chi", Money.compact(t1), Money.compact(t2), totalPct, 0));
    }

    private TableRow row(boolean bold, String a, String b1, String b2, String c, int colorRes) {
        TableRow tr = new TableRow(requireContext());
        String[] cells = {a, b1, b2, c};
        for (int i = 0; i < cells.length; i++) {
            TextView tv = new TextView(requireContext());
            tv.setText(cells[i]);
            tv.setPadding(dp(4), dp(6), dp(4), dp(6));
            if (i > 0) tv.setGravity(Gravity.END);
            if (bold) tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
            if (i == 3 && colorRes != 0) tv.setTextColor(ContextCompat.getColor(requireContext(), colorRes));
            tr.addView(tv);
        }
        return tr;
    }

    private void pickMonth(int which) {
        LocalDate today = DateUtils.today();
        String[] labels = new String[12];
        LocalDate[] values = new LocalDate[12];
        for (int i = 0; i < 12; i++) {
            values[i] = today.minusMonths(i).withDayOfMonth(1);
            labels[i] = "Tháng " + DateUtils.month(values[i]);
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Chọn tháng")
                .setItems(labels, (d, i) -> vm.setCompareMonth(which, values[i]))
                .show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
