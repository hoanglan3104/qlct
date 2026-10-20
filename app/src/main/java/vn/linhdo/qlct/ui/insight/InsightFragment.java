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
        Charts.styleBar(b.rhythmChart);
        b.rhythmChart.getXAxis().setCenterAxisLabels(false);
        b.rhythmChart.getLegend().setEnabled(false);
        b.rhythmChart.setTouchEnabled(false);
        b.shoppingCard.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(R.id.shoppingFragment));
        b.attentionAdjust.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(R.id.budgetFragment));
        b.openBudget.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(R.id.budgetFragment));
        b.askChips.setOnCheckedStateChangeListener((g, ids) -> answer(ids.isEmpty() ? View.NO_ID : ids.get(0)));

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
        vm.status().observe(getViewLifecycleOwner(), this::showStatus);
        vm.rhythm().observe(getViewLifecycleOwner(), this::showRhythm);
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
        Ui.visible(b.suggestionsCard, false);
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
                ? "Viết bởi Nếp AI · mọi con số đã được đối chiếu với số liệu thống kê"
                : "Tóm tắt tự động từ số liệu thống kê");
        Ui.visible(b.suggestionsCard, in.suggestions != null && !in.suggestions.isEmpty());
        if (in.suggestions == null) return;
        int n = 0;
        for (Insight.Suggestion s : in.suggestions) {
            n++;
            // "01  Ăn uống: 3.000.000 đ/tháng · lý do" + nút Áp dụng (F2.2 AC2).
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(10), 0, dp(4));
            TextView num = new TextView(requireContext());
            num.setText(String.format(java.util.Locale.ROOT, "%02d", n));
            num.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.outfit_bold));
            num.setTextSize(16);
            num.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand));
            row.addView(num, new LinearLayout.LayoutParams(dp(32), LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout col = new LinearLayout(requireContext());
            col.setOrientation(LinearLayout.VERTICAL);
            TextView text = new TextView(requireContext());
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
            sb.append(s.categoryName).append(": ").append(Money.format(s.suggestedBudget)).append("/tháng");
            sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, sb.length(), 0);
            sb.append("\n").append(s.reason);
            text.setText(sb);
            text.setTextColor(ContextCompat.getColor(requireContext(), R.color.text));
            text.setTextSize(13);
            col.addView(text);
            if (vm.canApplyBudget()) {
                MaterialButton apply = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                apply.setText("Áp dụng");
                apply.setMinHeight(dp(40));
                apply.setOnClickListener(v -> {
                    vm.applySuggestion(s);
                    apply.setEnabled(false);
                });
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                bp.topMargin = dp(4);
                col.addView(apply, bp);
            }
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            b.suggestions.addView(row);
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
                b.forecastTotal.setText(Money.format(f.mid));
                Ui.visible(b.forecastRange, true);
                b.forecastRange.set(f.low, f.mid, f.high, Math.round(f.high * 1.15));
                b.forecastRangeLabel.setText("Thấp " + Money.format(f.low) + " · cao " + Money.format(f.high)
                        + " · tính từ " + f.monthsUsed + " tháng gần nhất");
            } else {
                ItemForecastBinding row = ItemForecastBinding.inflate(getLayoutInflater(), b.forecastList, false);
                row.name.setText(f.categoryName);
                row.value.setText(Money.compact(f.mid));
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

    /** Tiêu đề trạng thái tháng + 2 ô (U4.1), chọn câu theo số liệu. */
    private void showStatus(InsightViewModel.Status st) {
        if (b == null || st == null) return;
        java.time.LocalDate m = vm.month().getValue();
        boolean current = vm.isCurrentMonth();
        b.statusEyebrow.setText("PHÂN TÍCH THÁNG " + m.getMonthValue());
        b.tileProjectedLabel.setText(current ? "Dự báo cuối tháng" : "Đã chi cả tháng");
        b.tileProjected.setText(Money.format(st.projected));
        if (st.budget > 0) {
            long left = st.budget - st.spent;
            b.tileLeftLabel.setText(left >= 0 ? "Còn ngân sách" : "Đã vượt ngân sách");
            b.tileLeft.setText(Money.format(Math.abs(left)));
            b.tileLeft.setTextColor(ContextCompat.getColor(requireContext(), left >= 0 ? R.color.text : R.color.danger));
            long diff = st.budget - st.projected;
            if (current) {
                b.statusTitle.setText(diff >= 0 ? "Chi tiêu vẫn trong tầm kiểm soát." : "Chi tiêu đang vượt nhịp ngân sách.");
                b.statusBody.setText("Nếu giữ nhịp hiện tại, cuối tháng chi khoảng " + Money.format(st.projected)
                        + (diff >= 0 ? ", thấp hơn ngân sách " + Money.format(diff) : ", cao hơn ngân sách " + Money.format(-diff)) + ".");
            } else {
                b.statusTitle.setText(diff >= 0 ? "Tháng này nằm trong ngân sách." : "Tháng này vượt ngân sách.");
                b.statusBody.setText("Đã chi " + Money.format(st.projected) + " trên ngân sách " + Money.format(st.budget) + ".");
            }
        } else {
            b.tileLeftLabel.setText("Ngân sách");
            b.tileLeft.setText("Chưa đặt");
            b.tileLeft.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_2));
            b.statusTitle.setText((current ? "Tháng này đến nay chi " : "Tháng này chi ") + Money.format(st.monthExpense) + ".");
            b.statusBody.setText(current ? "Đặt ngân sách để Nếp báo khi nào chi tiêu sắp vượt mức." : "");
        }
        answer(b.askChips.getCheckedChipId());
    }

    /** 7 cột chi theo ngày, tô ngày cao nhất; "Cần chú ý" = danh mục tăng nhiều nhất so 7 ngày trước (U4.2). */
    private void showRhythm(List<vn.linhdo.qlct.data.model.RhythmRow> rows) {
        if (b == null) return;
        List<vn.linhdo.qlct.data.model.RhythmRow> days = new ArrayList<>();
        long week = 0, prevWeek = 0;
        vn.linhdo.qlct.data.model.RhythmRow rise = null;
        long riseDiff = 0;
        for (vn.linhdo.qlct.data.model.RhythmRow r : rows) {
            if ("day".equals(r.kind)) {
                days.add(r);
                continue;
            }
            week += r.amount;
            long prev = r.prevAmount == null ? 0 : r.prevAmount;
            prevWeek += prev;
            long diff = r.amount - prev;
            // Đủ đáng kể: tăng ≥ 20.000 đ và ≥ 15% so với 7 ngày trước.
            if (prev > 0 && diff >= 20_000 && diff * 100 >= prev * 15 && diff > riseDiff) {
                rise = r;
                riseDiff = diff;
            }
        }
        Ui.visible(b.rhythmCard, !days.isEmpty());
        if (!days.isEmpty()) {
            List<BarEntry> entries = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            int top = 0;
            for (int i = 0; i < days.size(); i++) {
                entries.add(new BarEntry(i, days.get(i).amount));
                java.time.LocalDate d = java.time.LocalDate.parse(days.get(i).day.substring(0, 10));
                labels.add(d.getDayOfWeek() == java.time.DayOfWeek.SUNDAY ? "CN" : "T" + (d.getDayOfWeek().getValue() + 1));
                if (days.get(i).amount > days.get(top).amount) top = i;
            }
            BarDataSet set = new BarDataSet(entries, "Chi theo ngày");
            List<Integer> colors = new ArrayList<>();
            for (int i = 0; i < days.size(); i++) colors.add(ContextCompat.getColor(requireContext(), i == top ? R.color.chart_expense : R.color.chart_idle));
            set.setColors(colors);
            set.setDrawValues(false);
            BarData data = new BarData(set);
            data.setBarWidth(0.55f);
            b.rhythmChart.setData(data);
            b.rhythmChart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
            b.rhythmChart.getXAxis().setLabelCount(labels.size());
            b.rhythmChart.invalidate();
            java.time.LocalDate topDay = java.time.LocalDate.parse(days.get(top).day.substring(0, 10));
            b.rhythmNote.setText(DateUtils.weekday(topDay.getDayOfWeek()) + " " + DateUtils.display(topDay).substring(0, 5)
                    + " chi nhiều nhất (" + Money.format(days.get(top).amount) + "). 7 ngày qua chi " + Money.format(week)
                    + (prevWeek > 0 ? ", 7 ngày trước đó " + Money.format(prevWeek) + "." : "."));
            if (prevWeek > 0) {
                long pct = Math.round((week - prevWeek) * 100.0 / prevWeek);
                b.rhythmTrend.setText(pct > 5 ? "Tăng " + pct + "%" : pct < -5 ? "Giảm " + (-pct) + "%" : "Ổn định");
            } else {
                b.rhythmTrend.setText("Mới");
            }
        }
        Ui.visible(b.attentionCard, rise != null);
        if (rise != null) {
            long prev = rise.prevAmount;
            b.attentionTitle.setText(rise.categoryName + " tăng " + Math.round(riseDiff * 100.0 / prev) + "% trong 7 ngày");
            b.attentionBody.setText("Cao hơn 7 ngày trước " + Money.format(riseDiff) + " (" + Money.format(prev) + " → "
                    + Money.format(rise.amount) + "). Đặt ngân sách cho " + rise.categoryName + " để Nếp báo khi sắp chạm mức.");
        }
        answer(b.askChips.getCheckedChipId());
    }

    /** Hỏi nhanh (U4.4): mọi con số lấy từ dữ liệu đã tải (thống kê, dự báo, bất thường) — không gọi AI. */
    private void answer(int chipId) {
        if (b == null) return;
        if (chipId == R.id.ask_save) {
            List<Forecast> fc = vm.forecast().getValue();
            List<Forecast> cats = new ArrayList<>();
            // Bỏ qua khoản gần như cố định (tiền nhà, học phí…): khoảng thấp–cao < 5% mức giữa thì khó cắt giảm.
            if (fc != null) for (Forecast f : fc) if (f.categoryId != null && f.high - f.low >= f.mid * 0.05) cats.add(f);
            if (cats.isEmpty()) {
                b.askAnswer.setText("Chưa thấy nhóm chi linh hoạt nào để gợi ý cắt giảm (cần ít nhất 2 tháng dữ liệu).");
                return;
            }
            Forecast a = cats.get(0);
            Forecast c = cats.size() > 1 ? cats.get(1) : null;
            long saving = Math.round((a.mid + (c == null ? 0 : c.mid)) * 0.1 / 1000) * 1000;
            b.askAnswer.setText("Hai nhóm chi linh hoạt lớn nhất (dự báo tháng tới) là " + a.categoryName + " (khoảng " + Money.format(a.mid) + ")"
                    + (c == null ? "" : " và " + c.categoryName + " (khoảng " + Money.format(c.mid) + ")")
                    + ". Giảm 10% ở " + (c == null ? "nhóm này" : "hai nhóm này") + " tiết kiệm khoảng " + Money.format(saving) + " mỗi tháng.");
        } else if (chipId == R.id.ask_trend) {
            InsightViewModel.Status st = vm.status().getValue();
            if (st == null) return;
            StringBuilder t = new StringBuilder();
            if (vm.isCurrentMonth()) {
                t.append("Tháng này đến nay chi ").append(Money.format(st.monthExpense))
                        .append("; theo nhịp hiện tại cả tháng khoảng ").append(Money.format(st.projected)).append('.');
            } else {
                t.append("Tháng này chi ").append(Money.format(st.monthExpense)).append('.');
            }
            if (st.lastMonthExpense > 0) {
                long base = vm.isCurrentMonth() ? st.projected : st.monthExpense;
                long pct = Math.round((base - st.lastMonthExpense) * 100.0 / st.lastMonthExpense);
                t.append(" Tháng trước chi ").append(Money.format(st.lastMonthExpense)).append(" — ")
                        .append(pct >= 0 ? "cao hơn " : "thấp hơn ").append(Math.abs(pct)).append("%.");
            }
            if (b.attentionCard.getVisibility() == View.VISIBLE) t.append(' ').append(b.attentionTitle.getText()).append('.');
            b.askAnswer.setText(t);
        } else if (chipId == R.id.ask_anomaly) {
            List<Anomaly> list = vm.anomalies().getValue();
            if (list == null || list.isEmpty()) {
                b.askAnswer.setText("Không có khoản chi nào lệch thói quen trong tháng.");
                return;
            }
            Anomaly top = list.get(0);
            for (Anomaly a : list) if (a.amount > top.amount) top = a;
            double ratio = top.ratio > 0 ? top.ratio : top.median > 0 ? (double) top.amount / top.median : 0;
            b.askAnswer.setText("Có " + list.size() + " khoản lệch thói quen. Lớn nhất: " + DateUtils.display(DateUtils.parse(top.occurredOn))
                    + " — " + Money.format(top.amount) + (top.note != null ? " (" + top.note + ")" : "")
                    + ", gấp " + String.format(java.util.Locale.ROOT, "%.1f", ratio).replace('.', ',') + " lần mức thường chi cho "
                    + top.categoryName + " (" + Money.format(top.median) + ").");
        } else {
            b.askAnswer.setText("Chọn một câu hỏi để Nếp trả lời từ số liệu của tháng.");
        }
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
