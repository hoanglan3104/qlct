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
import vn.linhdo.qlct.databinding.ItemAnomalyBinding;
import vn.linhdo.qlct.databinding.ItemForecastBinding;
import vn.linhdo.qlct.databinding.ItemHabitTileBinding;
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
            Ui.visible(b.insightSource, false);
            return;
        }
        Insight in = r.insight;
        b.insight.setText(in.content);
        Ui.visible(b.insightSource, true);
        b.insightSource.setText("ai".equals(in.source)
                ? "Viết bởi AI · mọi con số đã được đối chiếu với số liệu thống kê"
                : "Tóm tắt tự động từ số liệu thống kê");
        if (in.suggestions == null) return;
        for (Insight.Suggestion s : in.suggestions) {
            // Hộp đề xuất nền nhạt + nút "Áp dụng" (F2.2 AC2).
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.bg_option);
            row.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.surface_2)));
            row.setPadding(dp(12), dp(12), dp(12), dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(12);
            TextView text = new TextView(requireContext());
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
            sb.append(s.categoryName).append(": ").append(Money.format(s.suggestedBudget)).append("/tháng");
            sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, sb.length(), 0);
            sb.append("\n").append(s.reason);
            text.setText(sb);
            text.setTextColor(ContextCompat.getColor(requireContext(), R.color.text));
            text.setTextSize(13);
            row.addView(text, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            if (vm.canApplyBudget()) {
                MaterialButton apply = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonStyle);
                apply.setText("Áp dụng");
                apply.setMinHeight(dp(40));
                apply.setOnClickListener(v -> {
                    vm.applySuggestion(s);
                    apply.setEnabled(false);
                });
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                bp.topMargin = dp(8);
                bp.gravity = android.view.Gravity.END;
                row.addView(apply, bp);
            }
            b.suggestions.addView(row, lp);
        }
    }

    private void showAnomalies(List<Anomaly> list) {
        b.anomalies.removeAllViews();
        if (list.isEmpty()) {
            ItemAnomalyBinding none = ItemAnomalyBinding.inflate(getLayoutInflater(), b.anomalies, false);
            none.title.setText("Không có khoản chi bất thường");
            none.title.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_check_circle, 0, 0, 0);
            androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(none.title,
                    android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.brand)));
            none.what.setText("Mọi khoản chi trong tháng đều trong thói quen thường ngày.");
            Ui.visible((View) none.thisAmount.getParent().getParent(), false);
            none.card.setClickable(false);
            b.anomalies.addView(none.getRoot());
            return;
        }
        for (Anomaly a : list) {
            ItemAnomalyBinding card = ItemAnomalyBinding.inflate(getLayoutInflater(), b.anomalies, false);
            card.what.setText(DateUtils.display(DateUtils.parse(a.occurredOn)) + " · " + a.categoryName
                    + (a.note != null ? " · " + a.note : ""));
            card.thisAmount.setText(Money.format(a.amount));
            card.usualAmount.setText(Money.format(a.median));
            double ratio = a.ratio > 0 ? a.ratio : a.median > 0 ? (double) a.amount / a.median : 0;
            card.factor.setText(ratio > 0 ? "×" + (ratio >= 10 ? String.valueOf(Math.round(ratio)) : String.format(java.util.Locale.ROOT, "%.1f", ratio).replace('.', ',')) : "");
            card.card.setContentDescription(a.reason + ", " + Money.format(a.amount) + ", thường chỉ " + Money.format(a.median));
            card.card.setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("transactionId", a.transactionId);
                NavHostFragment.findNavController(this).navigate(R.id.transactionDetailFragment, args);
            });
            b.anomalies.addView(card.getRoot());
        }
    }

    /** Số chính to + thanh khoảng thấp – cao; từng danh mục là thanh ngang theo mức giữa. */
    private void showForecast(List<Forecast> list) {
        b.forecastList.removeAllViews();
        Ui.visible(b.forecastRange, false);
        b.forecastRangeLabel.setText("");
        if (list.isEmpty()) {
            b.forecastTotal.setText("");
            b.forecastRangeLabel.setText("Cần ít nhất 2 tháng dữ liệu để dự báo.");
            return;
        }
        long maxHigh = 0;
        for (Forecast f : list) if (f.categoryId != null) maxHigh = Math.max(maxHigh, f.high);
        for (Forecast f : list) {
            if (f.categoryId == null) {
                b.forecastTotal.setText("~" + Money.format(f.mid));
                Ui.visible(b.forecastRange, true);
                b.forecastRange.set(f.low, f.mid, f.high, Math.round(f.high * 1.15));
                b.forecastRangeLabel.setText("Thấp " + Money.format(f.low) + " · cao " + Money.format(f.high)
                        + " · tính từ " + f.monthsUsed + " tháng gần nhất");
            } else {
                ItemForecastBinding row = ItemForecastBinding.inflate(getLayoutInflater(), b.forecastList, false);
                row.name.setText(f.categoryName);
                row.value.setText("~" + Money.compact(f.mid));
                row.bar.setProgressCompat(maxHigh == 0 ? 0 : (int) Math.round(f.mid * 100.0 / maxHigh), false);
                row.getRoot().setContentDescription(f.categoryName + ": khoảng " + Money.format(f.mid)
                        + ", từ " + Money.format(f.low) + " đến " + Money.format(f.high));
                b.forecastList.addView(row.getRoot());
            }
        }
    }

    private void showHabits(JsonObject h) {
        boolean empty = h == null || !h.has("tx_count") || h.get("tx_count").getAsInt() == 0;
        Ui.visible(b.habits, empty);
        Ui.visible(b.habitGrid, !empty);
        Ui.visible(b.weekdayChart, !empty);
        if (empty) {
            b.habits.setText("Chưa có khoản chi nào trong 3 tháng gần nhất.");
            b.weekdayChart.clear();
            return;
        }
        tile(b.habitTotal, "Tổng chi", Money.format(h.get("total_expense").getAsLong()) + " · " + h.get("tx_count").getAsInt() + " lần");
        JsonArray days = h.getAsJsonArray("by_weekday");
        JsonObject topDay = max(days);
        tile(b.habitDay, "Chi nhiều nhất vào", topDay == null ? "—" : DateUtils.weekday(topDay.get("dow").getAsInt()));
        JsonObject topHour = max(h.getAsJsonArray("by_hour"));
        tile(b.habitHour, "Khung giờ hay chi", topHour == null ? "—" : topHour.get("hour").getAsInt() + "h–" + (topHour.get("hour").getAsInt() + 1) + "h");
        JsonArray places = h.getAsJsonArray("top_places");
        String place = "—";
        if (places != null && places.size() > 0) {
            JsonObject p = places.get(0).getAsJsonObject();
            place = p.get("name").getAsString() + " (" + p.get("count").getAsInt() + " lần)";
        } else {
            JsonArray cats = h.getAsJsonArray("top_categories");
            if (cats != null && cats.size() > 0) place = cats.get(0).getAsJsonObject().get("name").getAsString();
        }
        tile(b.habitPlace, places != null && places.size() > 0 ? "Ghé nhiều nhất" : "Danh mục chính", place);

        List<BarEntry> entries = new ArrayList<>();
        String[] labels = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
        long[] amounts = new long[7];
        int top = -1;
        for (JsonElement e : days) {
            JsonObject d = e.getAsJsonObject();
            amounts[d.get("dow").getAsInt() - 1] = d.get("amount").getAsLong();
        }
        for (int i = 0; i < 7; i++) {
            entries.add(new BarEntry(i, amounts[i]));
            if (top < 0 || amounts[i] > amounts[top]) top = i;
        }
        BarDataSet set = new BarDataSet(entries, "Chi theo thứ");
        // Một màu nhấn cho ngày chi nhiều nhất, các ngày khác trung tính.
        List<Integer> colors = new ArrayList<>();
        for (int i = 0; i < 7; i++) colors.add(ContextCompat.getColor(requireContext(), i == top ? R.color.chart_expense : R.color.chart_idle));
        set.setColors(colors);
        set.setDrawValues(false);
        b.weekdayChart.setData(new BarData(set));
        b.weekdayChart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        b.weekdayChart.invalidate();
    }

    private static void tile(ItemHabitTileBinding t, String label, String value) {
        t.label.setText(label);
        t.value.setText(value);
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
