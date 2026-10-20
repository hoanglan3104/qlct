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
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.databinding.FragmentStatsBinding;
import vn.linhdo.qlct.databinding.ItemCategoryStatBinding;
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
        Charts.styleBar(b.sixChart);
        b.sixChart.getXAxis().setCenterAxisLabels(false);
        b.sixChart.getLegend().setEnabled(false);
        b.sixChart.setTouchEnabled(false);
        b.mixSuggest.setOnClickListener(v -> ((vn.linhdo.qlct.ui.main.MainActivity) requireActivity()).selectTab(R.id.insightFragment));
        b.openAi.setOnClickListener(v -> ((vn.linhdo.qlct.ui.main.MainActivity) requireActivity()).selectTab(R.id.insightFragment));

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
                colorBars(i);
            }

            @Override
            public void onNothingSelected() {
                b.selected.setText("Chạm vào cột để xem số tiền chính xác");
                colorBars(-1);
            }
        });

        vm.ledger().observe(getViewLifecycleOwner(), vm::onLedger);
        vm.loading().observe(getViewLifecycleOwner(), l -> b.refresh.setRefreshing(l));
        vm.range().observe(getViewLifecycleOwner(), r -> {
            b.period.setText(r.label);
            b.cashTitle.setText("Dòng tiền · " + r.label);
        });
        vm.periods().observe(getViewLifecycleOwner(), this::showPeriods);
        vm.byCategory().observe(getViewLifecycleOwner(), this::showCategories);
        vm.previous().observe(getViewLifecycleOwner(), prev -> showDeltas());
        vm.sixMonths().observe(getViewLifecycleOwner(), this::showSixMonths);
        vm.forecastMonths().observe(getViewLifecycleOwner(), this::showForecastMonths);
        vm.aiNote().observe(getViewLifecycleOwner(), note -> {
            Ui.visible(b.aiCard, note != null);
            if (note != null) b.aiNote.setText(note);
        });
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
        totalIncome = income;
        totalExpense = expense;
        b.totalIncome.setText("Thu nhập " + Money.format(income));
        b.totalExpense.setText(Money.format(expense));
        b.selected.setText("Chạm vào cột để xem số tiền chính xác");
        showDeltas();

        if (income == 0 && expense == 0) {
            b.barChart.clear();
            return;
        }
        // Cột thu và chi cạnh nhau (F4.1 AC2); chỉ nhóm cột đang chọn được tô màu (docs/ui-redesign).
        incomeSet = new BarDataSet(inc, "Thu");
        incomeSet.setDrawValues(false);
        expenseSet = new BarDataSet(exp, "Chi");
        expenseSet.setDrawValues(false);
        expenseSet.setValueTextColor(ContextCompat.getColor(requireContext(), R.color.brand));
        expenseSet.setValueFormatter(Charts.MONEY_AXIS);
        BarData data = new BarData(incomeSet, expenseSet);
        float groupSpace = 0.2f;
        float barSpace = 0.02f;
        data.setBarWidth(0.38f);
        b.barChart.setData(data);
        b.barChart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        b.barChart.getXAxis().setAxisMinimum(0f);
        b.barChart.getXAxis().setAxisMaximum(list.size());
        b.barChart.getXAxis().setLabelCount(Math.min(list.size(), 12));
        b.barChart.groupBars(0f, groupSpace, barSpace);
        b.barChart.getLegend().setEnabled(false);
        // Mặc định chọn kỳ gần nhất có dữ liệu: chỉ nhóm cột đó có màu và hiện số tiền.
        int last = -1;
        for (int i = 0; i < list.size(); i++) {
            PeriodStat p = list.get(i);
            if (p.income + p.contribution + p.expense > 0) last = i;
        }
        if (last >= 0) b.barChart.highlightValue(last + 0.5f, 1, true);
        else colorBars(-1);
        b.barChart.animateY(400);
    }

    private BarDataSet incomeSet;
    private BarDataSet expenseSet;
    private long totalIncome;
    private long totalExpense;

    /** Cột trung tính; nhóm đang chọn: thu xanh lá, chi màu thương hiệu kèm số tiền. */
    private void colorBars(int selected) {
        if (incomeSet == null || expenseSet == null || b == null) return;
        int idle = ContextCompat.getColor(requireContext(), R.color.chart_idle);
        int inc = ContextCompat.getColor(requireContext(), R.color.chart_income);
        int exp = ContextCompat.getColor(requireContext(), R.color.chart_expense);
        List<Integer> ic = new ArrayList<>();
        List<Integer> ec = new ArrayList<>();
        for (int i = 0; i < incomeSet.getEntryCount(); i++) {
            boolean on = selected < 0 || i == selected;
            ic.add(selected >= 0 && on ? inc : on ? (inc & 0x00FFFFFF) | 0x66000000 : idle);
            ec.add(on ? exp : idle);
        }
        incomeSet.setColors(ic);
        expenseSet.setColors(ec);
        expenseSet.setDrawValues(selected >= 0);
        b.barChart.invalidate();
    }

    /** "▼ 12% so với kỳ trước": chi giảm là tốt (xanh), chi tăng ghi màu cảnh báo; luôn kèm mũi tên + chữ. */
    private void showDeltas() {
        long[] prev = vm.previous().getValue();
        if (b == null || prev == null) return;
        delta(b.expenseDelta, totalExpense, prev[1], true);
    }

    /** Chi theo tháng, 6 tháng gần nhất; tháng này tô màu thương hiệu, các tháng khác trung tính (U3.3). */
    private void showSixMonths(List<PeriodStat> list) {
        if (b == null) return;
        if (list.isEmpty()) {
            b.sixChart.clear();
            b.sixNote.setText("");
            return;
        }
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            PeriodStat p = list.get(i);
            entries.add(new BarEntry(i, p.expense));
            labels.add("T" + LocalDate.parse(p.bucket.substring(0, 10)).getMonthValue());
            colors.add(ContextCompat.getColor(requireContext(), i == list.size() - 1 ? R.color.chart_expense : R.color.chart_idle));
        }
        BarDataSet set = new BarDataSet(entries, "Chi");
        set.setColors(colors);
        set.setDrawValues(false);
        BarData data = new BarData(set);
        data.setBarWidth(0.55f);
        b.sixChart.setData(data);
        b.sixChart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        b.sixChart.getXAxis().setLabelCount(labels.size());
        b.sixChart.invalidate();
        if (list.size() >= 2) {
            PeriodStat cur = list.get(list.size() - 1);
            PeriodStat last = list.get(list.size() - 2);
            LocalDate today = DateUtils.today();
            String head = "Tháng " + today.getMonthValue() + " (đến " + String.format(Locale.ROOT, "%02d/%02d", today.getDayOfMonth(), today.getMonthValue()) + ")";
            if (last.expense == 0) {
                b.sixNote.setText(head + " chi " + Money.format(cur.expense) + "; tháng trước chưa có khoản chi.");
            } else {
                double pct = (cur.expense - last.expense) * 100.0 / last.expense;
                String p = String.format(Locale.ROOT, "%.1f", Math.abs(pct)).replace('.', ',');
                b.sixNote.setText(head + (pct >= 0 ? " cao hơn" : " thấp hơn") + " tháng " + LocalDate.parse(last.bucket.substring(0, 10)).getMonthValue()
                        + " khoảng " + p + "% (" + Money.format(cur.expense) + " so với " + Money.format(last.expense) + ").");
            }
        }
    }

    /** 3 mốc cuối tháng: mức giữa số to, khoảng thấp–cao bên dưới (U3.4). */
    private void showForecastMonths(List<vn.linhdo.qlct.data.model.ForecastMonth> list) {
        if (b == null) return;
        b.forecastMonths.removeAllViews();
        Ui.visible(b.forecastCard, !list.isEmpty());
        for (int i = 0; i < list.size(); i++) {
            vn.linhdo.qlct.data.model.ForecastMonth f = list.get(i);
            LocalDate d = LocalDate.parse(f.monthEnd.substring(0, 10));
            android.widget.LinearLayout col = new android.widget.LinearLayout(requireContext());
            col.setOrientation(android.widget.LinearLayout.VERTICAL);
            col.setBackgroundResource(R.drawable.bg_banner);
            col.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                    i == 0 ? R.color.brand_container : R.color.surface_2)));
            col.setPadding(dp(10), dp(10), dp(10), dp(10));
            TextView date = new TextView(requireContext());
            date.setText(String.format(Locale.ROOT, "%02d/%02d", d.getDayOfMonth(), d.getMonthValue()));
            date.setTextSize(11.5f);
            date.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_2));
            TextView mid = new TextView(requireContext());
            mid.setText(Money.compact(f.mid));
            mid.setTextSize(18);
            mid.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.outfit_bold));
            mid.setTextColor(ContextCompat.getColor(requireContext(), R.color.text));
            TextView range = new TextView(requireContext());
            range.setText(Money.compact(f.low) + " – " + Money.compact(f.high));
            range.setTextSize(11);
            range.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_2));
            col.addView(date);
            col.addView(mid);
            col.addView(range);
            col.setContentDescription("Cuối ngày " + date.getText() + ": khoảng " + Money.format(f.mid)
                    + ", từ " + Money.format(f.low) + " đến " + Money.format(f.high));
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) lp.leftMargin = dp(8);
            b.forecastMonths.addView(col, lp);
        }
    }

    private void delta(TextView view, long now, long before, boolean lowerIsBetter) {
        if (before == 0) {
            view.setText(now == 0 ? "" : "Kỳ trước chưa có");
            view.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_2));
            view.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.surface_2)));
            Ui.visible(view, now != 0);
            return;
        }
        Ui.visible(view, true);
        long pct = Math.round((now - before) * 100.0 / before);
        boolean good = lowerIsBetter ? pct < 0 : pct > 0;
        view.setText((pct < 0 ? "▼ " : pct > 0 ? "▲ " : "= ") + Math.abs(pct) + "% so kỳ trước");
        view.setTextColor(ContextCompat.getColor(requireContext(), pct == 0 ? R.color.text_2 : good ? R.color.income : R.color.warn));
        view.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                pct == 0 ? R.color.surface_2 : good ? R.color.brand_container : R.color.warn_bg)));
    }

    /** Danh sách danh mục có thanh phần trăm thay cho biểu đồ tròn: đọc được tên và số, không cần chú thích màu. */
    private void showCategories(List<CategoryStat> list) {
        currentCategories = list;
        b.categoryList.removeAllViews();
        Ui.visible(b.categoryEmpty, list.isEmpty());
        for (CategoryStat c : list) {
            ItemCategoryStatBinding row = ItemCategoryStatBinding.inflate(getLayoutInflater(), b.categoryList, false);
            Category cat = new Category();
            cat.id = c.categoryId;
            cat.name = c.categoryName;
            cat.icon = c.icon;
            Ui.categoryTile(row.icon, row.avatar, cat);
            row.name.setText(c.categoryName);
            row.amount.setText(Money.format(c.amount));
            double pct = c.percent == null ? 0 : c.percent;
            row.detail.setText(String.valueOf(c.percent == null ? "0" : String.valueOf(pct).replace('.', ',')) + "% · " + c.txCount + " giao dịch");
            row.bar.setProgressCompat((int) Math.round(pct), false);
            row.bar.setIndicatorColor(ContextCompat.getColor(requireContext(), Ui.categoryColor(cat)));
            row.row.setOnClickListener(v -> openCategory(c));
            b.categoryList.addView(row.getRoot());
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
            String pct = m.pct == null ? (m.amount2 > 0 ? "mới" : "—")
                    : (m.pct > 0 ? "▲ " : m.pct < 0 ? "▼ " : "") + Math.abs(Math.round(m.pct)) + "%";
            int color = m.diff > 0 ? R.color.warn : m.diff < 0 ? R.color.income : R.color.text_2;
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
            tv.setTextColor(ContextCompat.getColor(requireContext(), bold ? R.color.text : R.color.text));
            if (bold) tv.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.plus_jakarta_sans_bold));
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
