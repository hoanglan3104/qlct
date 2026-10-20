package vn.linhdo.qlct.ui.insight;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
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
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.button.MaterialButton;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.Anomaly;
import vn.linhdo.qlct.data.model.Forecast;
import vn.linhdo.qlct.data.model.Insight;
import vn.linhdo.qlct.data.repo.InsightRepository;
import vn.linhdo.qlct.databinding.FragmentInsightBinding;
import vn.linhdo.qlct.ui.common.Charts;
import vn.linhdo.qlct.ui.common.Ui;

@AndroidEntryPoint
public class InsightFragment extends Fragment {
    private FragmentInsightBinding b;
    private InsightViewModel vm;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentInsightBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(InsightViewModel.class);
        Charts.styleBar(b.weekdayChart);
        b.weekdayChart.getXAxis().setCenterAxisLabels(false);
        b.weekdayChart.getLegend().setEnabled(false);

        b.prev.setOnClickListener(v -> vm.shift(-1));
        b.next.setOnClickListener(v -> vm.shift(1));
        b.refresh.setOnRefreshListener(vm::load);

        vm.ledger().observe(getViewLifecycleOwner(), vm::onLedger);
        vm.month().observe(getViewLifecycleOwner(), m -> b.month.setText("Tháng " + DateUtils.month(m)));
        vm.loading().observe(getViewLifecycleOwner(), l -> b.refresh.setRefreshing(l));
        vm.insightLoading().observe(getViewLifecycleOwner(), l -> {
            Ui.visible(b.insightProgress, l);
            if (l) b.insight.setText("AI đang đọc số liệu tháng…");
        });
        vm.insight().observe(getViewLifecycleOwner(), this::showInsight);
        vm.insightError().observe(getViewLifecycleOwner(), err -> {
            if (err != null) {
                b.insight.setText(err);
                b.insightSource.setText("");
            }
        });
        vm.anomalies().observe(getViewLifecycleOwner(), this::showAnomalies);
        vm.forecast().observe(getViewLifecycleOwner(), this::showForecast);
        vm.habits().observe(getViewLifecycleOwner(), this::showHabits);
        vm.message().observe(getViewLifecycleOwner(), e -> {
            String m = e.take();
            if (m != null) Ui.snack(b.getRoot(), m);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        vm.resume();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void showInsight(InsightRepository.MonthlyInsight r) {
        b.suggestions.removeAllViews();
        if (r == null) return;
        if ("insufficient_data".equals(r.status)) {
            b.insight.setText("Chưa đủ dữ liệu để nhận xét: cần ít nhất " + r.minTransactions + " giao dịch trong tháng.");
            b.insightSource.setText("");
            return;
        }
        Insight in = r.insight;
        b.insight.setText(in.content);
        b.insightSource.setText("ai".equals(in.source)
                ? "Viết bởi AI · mọi con số đã được đối chiếu với số liệu thống kê"
                : "Tóm tắt tự động từ số liệu thống kê");
        if (in.suggestions == null) return;
        for (Insight.Suggestion s : in.suggestions) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView text = new TextView(requireContext());
            text.setText("💡 " + s.categoryName + ": ngân sách " + Money.format(s.suggestedBudget) + "/tháng\n" + s.reason);
            text.setTextColor(ContextCompat.getColor(requireContext(), R.color.on_brand_container));
            row.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            if (vm.canApplyBudget()) {
                MaterialButton apply = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                apply.setText("Áp dụng");
                apply.setOnClickListener(v -> {
                    vm.applySuggestion(s);
                    apply.setEnabled(false);
                });
                row.addView(apply);
            }
            row.setPadding(0, dp(4), 0, dp(4));
            b.suggestions.addView(row);
        }
    }

    private void showAnomalies(List<Anomaly> list) {
        b.anomalies.removeAllViews();
        if (list.isEmpty()) {
            b.anomalies.addView(line("Không có khoản chi nào lệch thói quen trong tháng.", false));
            return;
        }
        for (Anomaly a : list) {
            TextView t = line("• " + DateUtils.display(DateUtils.parse(a.occurredOn)) + " — " + Money.format(a.amount)
                    + (a.note != null ? " (" + a.note + ")" : "") + "\n  " + a.reason + ", thường chỉ " + Money.format(a.median), true);
            t.setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("transactionId", a.transactionId);
                NavHostFragment.findNavController(this).navigate(R.id.transactionDetailFragment, args);
            });
            b.anomalies.addView(t);
        }
    }

    private void showForecast(List<Forecast> list) {
        b.forecastList.removeAllViews();
        if (list.isEmpty()) {
            b.forecastTotal.setText("Cần ít nhất 2 tháng dữ liệu để dự báo.");
            return;
        }
        for (Forecast f : list) {
            if (f.categoryId == null) {
                b.forecastTotal.setText("Khoảng " + Money.format(f.mid) + "\n(thấp " + Money.format(f.low) + " – cao " + Money.format(f.high)
                        + ", tính từ " + f.monthsUsed + " tháng gần nhất)");
            } else {
                b.forecastList.addView(line("• " + f.categoryName + ": ~" + Money.format(f.mid)
                        + " (" + Money.compact(f.low) + " – " + Money.compact(f.high) + ")", false));
            }
        }
    }

    private void showHabits(JsonObject h) {
        if (h == null || !h.has("tx_count") || h.get("tx_count").getAsInt() == 0) {
            b.habits.setText("Chưa có khoản chi nào trong 3 tháng gần nhất.");
            b.weekdayChart.clear();
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Tổng chi ").append(Money.format(h.get("total_expense").getAsLong()))
                .append(" qua ").append(h.get("tx_count").getAsInt()).append(" giao dịch.\n");

        JsonArray days = h.getAsJsonArray("by_weekday");
        JsonObject topDay = max(days);
        if (topDay != null) sb.append("Chi nhiều nhất vào ").append(DateUtils.weekday(topDay.get("dow").getAsInt()))
                .append(" (").append(Money.format(topDay.get("amount").getAsLong())).append(").\n");
        JsonObject topHour = max(h.getAsJsonArray("by_hour"));
        if (topHour != null) {
            int hr = topHour.get("hour").getAsInt();
            sb.append("Khung giờ chi nhiều nhất: ").append(hr).append("h–").append(hr + 1).append("h.\n");
        }
        JsonArray places = h.getAsJsonArray("top_places");
        if (places.size() > 0) {
            sb.append("Ghé nhiều nhất: ");
            for (int i = 0; i < places.size(); i++) {
                JsonObject p = places.get(i).getAsJsonObject();
                if (i > 0) sb.append(", ");
                sb.append(p.get("name").getAsString()).append(" (").append(p.get("count").getAsInt()).append(" lần)");
            }
            sb.append(".\n");
        }
        JsonArray cats = h.getAsJsonArray("top_categories");
        if (cats.size() > 0) {
            JsonObject c = cats.get(0).getAsJsonObject();
            sb.append("Danh mục chiếm nhiều nhất: ").append(c.get("name").getAsString())
                    .append(" (").append(c.get("percent").getAsString().replace('.', ',')).append("%).");
        }
        b.habits.setText(sb.toString().trim());

        List<BarEntry> entries = new ArrayList<>();
        String[] labels = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
        long[] amounts = new long[7];
        for (JsonElement e : days) {
            JsonObject d = e.getAsJsonObject();
            amounts[d.get("dow").getAsInt() - 1] = d.get("amount").getAsLong();
        }
        for (int i = 0; i < 7; i++) entries.add(new BarEntry(i, amounts[i]));
        BarDataSet set = new BarDataSet(entries, "Chi theo thứ");
        set.setColor(ContextCompat.getColor(requireContext(), R.color.chart_expense));
        set.setDrawValues(false);
        b.weekdayChart.setData(new BarData(set));
        b.weekdayChart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        b.weekdayChart.invalidate();
    }

    private static JsonObject max(JsonArray arr) {
        JsonObject best = null;
        if (arr == null) return null;
        for (JsonElement e : arr) {
            JsonObject o = e.getAsJsonObject();
            if (best == null || o.get("amount").getAsLong() > best.get("amount").getAsLong()) best = o;
        }
        return best;
    }

    private TextView line(String text, boolean clickable) {
        TextView t = new TextView(requireContext());
        t.setText(text);
        t.setPadding(0, dp(4), 0, dp(4));
        if (clickable) {
            android.util.TypedValue tv = new android.util.TypedValue();
            requireContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            t.setBackgroundResource(tv.resourceId);
        }
        return t;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
