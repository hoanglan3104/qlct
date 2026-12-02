package vn.hoanglan.qlct.nep.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.core.DateUtils;
import vn.hoanglan.qlct.data.model.Anomaly;
import vn.hoanglan.qlct.data.model.Insight;
import vn.hoanglan.qlct.nep.MainActivity;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.ui.charts.ColumnChartView;
import vn.hoanglan.qlct.nep.util.Dates;
import vn.hoanglan.qlct.nep.util.Money;

/**
 * Tab Nếp AI (F4.3–F4.5) — mọi câu chữ dựng từ số liệu thật (NEW-DESIGN-PLAN N3.3): dự báo, nhịp 7 ngày, nhóm tăng nhanh,
 * khoản bất thường ({@code detect_anomalies}), gợi ý từ nhận xét tháng của AI nếu có, không thì từ số liệu;
 * bổ sung ô nhập câu hỏi chat tương tác trực tiếp với Nếp AI.
 */
public class AiFragment extends Fragment {

    private Repo repo;
    private final Runnable refreshListener = this::refresh;
    @Nullable
    private Repo.AiData ai;

    private TextView kicker;
    private TextView headline;
    private TextView summary;
    private TextView budgetGap;
    private TextView forecastValue;
    private TextView rhythmHelper;
    private TextView attentionTitle;
    private TextView anomalyText;
    private TextView routeMeta;
    private TextView suggest1;
    private TextView suggest2;
    private TextView suggest3;
    private TextView answer;
    private ColumnChartView chart;
    private TextView trendPill;

    private int selectedYear = vn.hoanglan.qlct.core.DateUtils.today().getYear();
    private int selectedMonth = vn.hoanglan.qlct.core.DateUtils.today().getMonthValue();
    private android.widget.ImageView aiPrevMonthBtn;
    private android.widget.ImageView aiNextMonthBtn;
    private View aiMonthSelectBtn;
    private TextView aiSelectedMonthText;
    private TextView aiBudgetGapLabel;
    private TextView aiForecastLabel;
    private TextView aiWeekKicker;

    private EditText customQuestionInput;
    private View sendQuestionBtn;

    public AiFragment() {
        super(R.layout.fragment_ai);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        repo = Repo.get(requireContext());
        kicker = view.findViewById(R.id.aiKicker);
        headline = view.findViewById(R.id.aiHeadline);
        summary = view.findViewById(R.id.aiSummary);
        budgetGap = view.findViewById(R.id.aiBudgetGap);
        forecastValue = view.findViewById(R.id.aiForecastValue);
        rhythmHelper = view.findViewById(R.id.aiRhythmHelper);
        attentionTitle = view.findViewById(R.id.aiAttentionTitle);
        anomalyText = view.findViewById(R.id.aiAnomalyText);
        routeMeta = view.findViewById(R.id.aiRouteMeta);
        suggest1 = view.findViewById(R.id.aiSuggest1);
        suggest2 = view.findViewById(R.id.aiSuggest2);
        suggest3 = view.findViewById(R.id.aiSuggest3);
        answer = view.findViewById(R.id.aiAnswerText);
        chart = view.findViewById(R.id.rhythmChart);
        trendPill = view.findViewById(R.id.aiTrendPill);

        selectedYear = repo.selectedYear;
        selectedMonth = repo.selectedMonth;
        aiPrevMonthBtn = view.findViewById(R.id.aiPrevMonthBtn);
        aiNextMonthBtn = view.findViewById(R.id.aiNextMonthBtn);
        aiMonthSelectBtn = view.findViewById(R.id.aiMonthSelectBtn);
        aiSelectedMonthText = view.findViewById(R.id.aiSelectedMonthText);
        aiBudgetGapLabel = view.findViewById(R.id.aiBudgetGapLabel);
        aiForecastLabel = view.findViewById(R.id.aiForecastLabel);
        aiWeekKicker = view.findViewById(R.id.aiWeekKicker);

        if (aiPrevMonthBtn != null) {
            aiPrevMonthBtn.setOnClickListener(v -> {
                java.time.LocalDate cur = java.time.LocalDate.of(selectedYear, selectedMonth, 1).minusMonths(1);
                repo.setSelectedMonth(cur.getYear(), cur.getMonthValue());
                selectedYear = cur.getYear();
                selectedMonth = cur.getMonthValue();
                refresh();
            });
        }
        if (aiNextMonthBtn != null) {
            aiNextMonthBtn.setOnClickListener(v -> {
                java.time.LocalDate cur = java.time.LocalDate.of(selectedYear, selectedMonth, 1).plusMonths(1);
                java.time.LocalDate today = DateUtils.today();
                if (cur.isAfter(today.withDayOfMonth(1))) return;
                repo.setSelectedMonth(cur.getYear(), cur.getMonthValue());
                selectedYear = cur.getYear();
                selectedMonth = cur.getMonthValue();
                refresh();
            });
        }
        View.OnClickListener openPicker = v -> showMonthPickerDialog();
        if (aiMonthSelectBtn != null) aiMonthSelectBtn.setOnClickListener(openPicker);
        if (aiSelectedMonthText != null) aiSelectedMonthText.setOnClickListener(openPicker);

        answer.setText(getString(R.string.ai_answer_idle_fmt, DateUtils.today().getMonthValue()));
        View.OnClickListener onPresetClick = v -> {
            String qText = "";
            if (v instanceof com.google.android.material.button.MaterialButton) {
                qText = ((com.google.android.material.button.MaterialButton) v).getText().toString();
            }
            if (customQuestionInput != null && !qText.isEmpty()) {
                customQuestionInput.setText(qText);
                customQuestionInput.setSelection(qText.length());
            }

            int id = v.getId();
            if (id == R.id.askSave) {
                askAiWithContext("Tư vấn phương án tiết kiệm và điều chỉnh ngân sách thông minh nhất cho tôi trong tháng này", answerSave());
            } else if (id == R.id.askTrend) {
                askAiWithContext("Phân tích xu hướng chi tiêu 7 ngày qua và nhận xét thói quen sinh hoạt của tôi", answerTrend());
            } else if (id == R.id.askAnomaly) {
                askAiWithContext("Đánh giá các khoản chi tiêu bất thường gần đây và cảnh báo nguy cơ tài chính", answerAnomaly());
            } else if (id == R.id.askShopping) {
                askAiWithContext("Gợi ý thực đơn và kế hoạch đi chợ tối ưu chi phí, ngon bổ rẻ cho gia đình",
                        vn.hoanglan.qlct.nep.util.AiChatAssistant.answer("tối ưu đi chợ", repo, ai));
            }
        };

        view.findViewById(R.id.askSave).setOnClickListener(onPresetClick);
        view.findViewById(R.id.askTrend).setOnClickListener(onPresetClick);
        view.findViewById(R.id.askAnomaly).setOnClickListener(onPresetClick);
        View askShopping = view.findViewById(R.id.askShopping);
        if (askShopping != null) {
            askShopping.setOnClickListener(onPresetClick);
        }

        customQuestionInput = view.findViewById(R.id.aiCustomQuestionInput);
        sendQuestionBtn = view.findViewById(R.id.aiSendQuestionBtn);
        if (sendQuestionBtn != null && customQuestionInput != null) {
            sendQuestionBtn.setOnClickListener(v -> handleCustomQuestion());
            customQuestionInput.setOnEditorActionListener((v, actionId, event) -> {
                handleCustomQuestion();
                return true;
            });
        }

        view.findViewById(R.id.aiAdjustButton).setOnClickListener(v -> openBudget());
        view.findViewById(R.id.aiBudgetButton).setOnClickListener(v -> openBudget());
        view.findViewById(R.id.routeTeaser).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ShoppingOptimizerActivity.class)));

        refresh();
        repo.loadAi(data -> {
            ai = data;
            refresh();
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        repo.addListener(refreshListener);
    }

    @Override
    public void onStop() {
        super.onStop();
        repo.removeListener(refreshListener);
    }

    private void openBudget() {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).openBudgetSheet();
        }
    }

    private void showMonthPickerDialog() {
        if (getContext() == null) return;
        List<Repo.MonthlyCalendarItem> calItems = repo.monthlyCalendarHistory(12);
        if (calItems.isEmpty()) return;

        com.google.android.material.bottomsheet.BottomSheetDialog dialog = new com.google.android.material.bottomsheet.BottomSheetDialog(requireContext());
        View sheet = android.view.LayoutInflater.from(requireContext()).inflate(R.layout.dialog_month_picker_sheet, null);
        dialog.setContentView(sheet);

        android.widget.LinearLayout list = sheet.findViewById(R.id.monthPickerList);
        View closeBtn = sheet.findViewById(R.id.monthPickerClose);
        if (closeBtn != null) {
            closeBtn.setOnClickListener(v -> dialog.dismiss());
        }

        android.view.LayoutInflater inflater = android.view.LayoutInflater.from(requireContext());
        for (Repo.MonthlyCalendarItem item : calItems) {
            View calRow = inflater.inflate(R.layout.item_monthly_calendar, list, false);
            TextView calLabel = calRow.findViewById(R.id.monthCalLabel);
            TextView calTxCount = calRow.findViewById(R.id.monthCalTxCount);
            TextView calBalance = calRow.findViewById(R.id.monthCalBalance);
            TextView calDetail = calRow.findViewById(R.id.monthCalDetail);

            boolean isCurrent = (item.year == vn.hoanglan.qlct.core.DateUtils.today().getYear()
                    && item.month == vn.hoanglan.qlct.core.DateUtils.today().getMonthValue());
            calLabel.setText("Tháng " + item.month + "/" + item.year + (isCurrent ? " (Hiện tại)" : ""));
            calTxCount.setText(item.txCount + " giao dịch");
            calBalance.setText(Money.format(item.balance));
            calBalance.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(),
                    item.balance >= 0 ? R.color.jade : R.color.chart_expense));
            String changeStr = (item.net >= 0 ? "+" : "") + Money.compact(item.net);
            calDetail.setText("Thay đổi: " + changeStr + " (Thu " + Money.compact(item.income) + " · Chi " + Money.compact(item.expense) + ")");

            if (selectedYear == item.year && selectedMonth == item.month) {
                calRow.setBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.surface_2));
            }

            calRow.setOnClickListener(v -> {
                repo.setSelectedMonth(item.year, item.month);
                selectedYear = item.year;
                selectedMonth = item.month;
                dialog.dismiss();
                refresh();
            });

            list.addView(calRow);
        }

        dialog.show();
    }

    private void refresh() {
        if (getView() == null) {
            return;
        }
        selectedYear = repo.selectedYear;
        selectedMonth = repo.selectedMonth;
        LocalDate today = DateUtils.today();
        boolean isCurrentMonth = (selectedYear == today.getYear() && selectedMonth == today.getMonthValue());

        if (aiSelectedMonthText != null) {
            aiSelectedMonthText.setText("Tháng " + selectedMonth + "/" + selectedYear + (isCurrentMonth ? " (Hiện tại)" : ""));
        }
        if (aiNextMonthBtn != null) {
            aiNextMonthBtn.setEnabled(!isCurrentMonth);
            aiNextMonthBtn.setAlpha(isCurrentMonth ? 0.35f : 1.0f);
        }

        kicker.setText("PHÂN TÍCH THÁNG " + selectedMonth + (isCurrentMonth ? "" : "/" + selectedYear));

        long spent = repo.monthSpent(selectedYear, selectedMonth);
        long income = repo.monthIncome(selectedYear, selectedMonth);
        long budget = repo.getBudgetForMonth(selectedYear, selectedMonth);
        long gap = budget - spent;
        Repo.Slice top = repo.topCategory(selectedYear, selectedMonth);
        Repo.Growth growth = isCurrentMonth ? repo.weekGrowth() : null;

        if (isCurrentMonth) {
            long forecast = repo.forecast();
            long forecastGap = budget - forecast;
            if (aiBudgetGapLabel != null) aiBudgetGapLabel.setText(R.string.ai_budget_left);
            if (aiForecastLabel != null) aiForecastLabel.setText(R.string.ai_forecast);
            budgetGap.setText(Money.format(Math.max(0, gap)));
            forecastValue.setText(Money.format(forecast));
            headline.setText(budget <= 0 || forecastGap >= 0 ? R.string.ai_headline : R.string.ai_hero_over);

            String gapText = budget <= 0 ? getString(R.string.ai_no_budget)
                    : forecastGap >= 0
                    ? getString(R.string.forecast_under, Money.format(forecastGap))
                    : getString(R.string.forecast_over, Money.format(-forecastGap));
            String topText = top == null
                    ? getString(R.string.ai_no_top)
                    : getString(R.string.ai_top_category, top.name, (int) Math.round(top.value * 100d / Math.max(1, spent)));
            summary.setText(growth == null
                    ? getString(R.string.ai_summary_fmt, Money.format(forecast), gapText, topText)
                    : getString(R.string.ai_summary_growth_fmt, Money.format(forecast), gapText, topText, growth.category));
        } else {
            // Xem tháng quá khứ
            if (aiBudgetGapLabel != null) aiBudgetGapLabel.setText("Ngân sách còn lại");
            if (aiForecastLabel != null) aiForecastLabel.setText("Tổng chi tháng");
            forecastValue.setText(Money.format(spent));
            budgetGap.setText(budget > 0 ? (gap >= 0 ? Money.format(gap) : "-" + Money.format(-gap)) : "Chưa đặt");

            if (budget > 0 && spent > budget) {
                headline.setText("Tháng " + selectedMonth + " đã chi tiêu vượt ngân sách.");
            } else if (income > spent) {
                headline.setText("Tháng " + selectedMonth + " chi tiêu tích cực, có thặng dư.");
            } else {
                headline.setText("Tổng kết chi tiêu tháng " + selectedMonth + "/" + selectedYear + ".");
            }

            String topText = top == null ? "chưa có khoản chi" : top.name + " (" + (int) Math.round(top.value * 100d / Math.max(1, spent)) + "%)";
            String netText = (income >= spent ? "thặng dư +" : "thâm hụt ") + Money.format(Math.abs(income - spent));
            String budgetComment = budget > 0 
                ? (spent <= budget ? "nằm trong ngân sách " + Money.format(budget) : "vượt ngân sách " + Money.format(spent - budget))
                : "chưa thiết lập hạn mức";
            summary.setText("Trong tháng " + selectedMonth + "/" + selectedYear + ", bạn đã chi tiêu tổng cộng " 
                + Money.format(spent) + " (" + budgetComment + "). Tổng thu nhập đạt " 
                + Money.format(income) + ", " + netText + ". Nhóm chi lớn nhất: " + topText + ".");
        }

        bindRhythm(isCurrentMonth);
        bindAttention(growth);
        routeMeta.setText(R.string.ai_route_meta_real);
        bindSuggestions(top, growth, today);
    }

    private void bindRhythm(boolean isCurrentMonth) {
        Repo.WeekData week = repo.weekForMonth(selectedYear, selectedMonth);
        int peak = 0;
        long total = 0;
        for (int i = 0; i < week.expenses.length; i++) {
            total += week.expenses[i];
            if (week.expenses[i] > week.expenses[peak]) {
                peak = i;
            }
        }
        if (aiWeekKicker != null) {
            aiWeekKicker.setText(isCurrentMonth ? getString(R.string.ai_week_kicker) : ("NHỊP CHI TIÊU THÁNG " + selectedMonth));
        }
        chart.setData(week.labels.toArray(new String[0]), week.expenses, ColumnChartView.Style.RHYTHM, peak);
        long prevSpent = repo.previousWeekSpentForMonth(selectedYear, selectedMonth);
        trendPill.setText(Ui.trendLabel(requireContext(), total, prevSpent));
        if (total == 0) {
            rhythmHelper.setText("Không có giao dịch chi tiêu trong giai đoạn này.");
        } else {
            String day = DateUtils.weekday(LocalDate.parse(week.isos.get(peak)).getDayOfWeek());
            rhythmHelper.setText(day + " chi nhiều nhất (" + Money.format(week.expenses[peak]) + "). Tổng chu kỳ: " + Money.format(total) + ".");
        }
        StringBuilder description = new StringBuilder(getString(R.string.chart_description));
        for (int i = 0; i < week.labels.size(); i++) {
            description.append(", ").append(week.labels.get(i)).append(" ").append(Money.format(week.expenses[i]));
        }
        chart.setContentDescription(description.toString());
    }

    /** Thẻ "Cần chú ý": nhóm tăng nhanh nhất; không có thì khoản bất thường lớn nhất; không có nữa thì báo bình thường. */
    private void bindAttention(@Nullable Repo.Growth growth) {
        if (growth != null) {
            int pct = growth.percent();
            attentionTitle.setText(pct < 0 ? getString(R.string.ai_growth_title_new_fmt, growth.category)
                    : getString(R.string.ai_growth_title_fmt, growth.category, pct));
            anomalyText.setText(getString(R.string.ai_growth_body_fmt, Money.format(growth.now),
                    growth.category.toLowerCase(java.util.Locale.forLanguageTag("vi")), Money.format(growth.now - growth.before)));
            return;
        }
        Anomaly a = biggestAnomaly();
        if (a != null) {
            attentionTitle.setText(R.string.ai_anomaly_title);
            anomalyText.setText(describe(a));
            return;
        }
        attentionTitle.setText(R.string.ai_calm_title);
        anomalyText.setText(R.string.ai_calm_body);
    }

    /** Gợi ý: đề xuất ngân sách của nhận xét AI tháng này nếu có; không thì 3 gợi ý dựng từ số liệu. */
    private void bindSuggestions(@Nullable Repo.Slice top, @Nullable Repo.Growth growth, LocalDate today) {
        TextView[] rows = {suggest1, suggest2, suggest3};
        String[] texts = new String[3];
        int n = 0;
        Insight insight = ai != null && ai.insight != null ? ai.insight.insight : null;
        if (insight != null && insight.suggestions != null) {
            for (Insight.Suggestion s : insight.suggestions) {
                if (n == 3) break;
                texts[n++] = getString(R.string.ai_suggest_budget_fmt, s.categoryName, Money.format(s.suggestedBudget),
                        s.reason == null ? "" : s.reason);
            }
        }
        int daysLeft = today.lengthOfMonth() - today.getDayOfMonth() + 1;
        if (n < 3) {
            if (repo.budget <= 0) {
                texts[n++] = getString(R.string.ai_suggest_no_budget);
            } else if (repo.forecast() > repo.budget) {
                long overPerDay = (repo.forecast() - repo.budget) / Math.max(1, daysLeft);
                texts[n++] = getString(R.string.ai_suggest_over_fmt, Money.format(overPerDay));
            } else {
                texts[n++] = getString(R.string.ai_suggest_under_fmt, Money.format(Math.max(0, repo.budgetRemaining())), daysLeft);
            }
        }
        if (n < 3 && top != null && repo.monthSpent() > 0) {
            texts[n++] = getString(R.string.ai_suggest_top_fmt, top.name, (int) Math.round(top.value * 100d / repo.monthSpent()));
        }
        if (n < 3 && growth != null) {
            texts[n++] = getString(R.string.ai_suggest_growth_fmt, growth.category);
        }
        if (n < 3) {
            texts[n++] = getString(R.string.ai_suggest_alert_fmt, repo.threshold);
        }
        for (int i = 0; i < rows.length; i++) {
            rows[i].setText(texts[i] == null ? "" : texts[i]);
        }
    }

    private String answerSave() {
        List<Repo.Slice> slices = repo.breakdown();
        if (slices.isEmpty()) return getString(R.string.ai_answer_save_empty);
        Repo.Slice a = slices.get(0);
        Repo.Slice b = slices.size() > 1 ? slices.get(1) : null;
        long monthTotalA = scaleToMonth(a.value);
        long monthTotalB = b == null ? 0 : scaleToMonth(b.value);
        String names = b == null ? a.name : a.name + ", " + b.name;
        return getString(R.string.ai_answer_save_fmt, names, Money.format(Math.round((monthTotalA + monthTotalB) * 0.1)));
    }

    /** Chi đến hôm nay → ước cả tháng theo nhịp hiện tại. */
    private static long scaleToMonth(long soFar) {
        return vn.hoanglan.qlct.domain.BudgetMath.projectMonth(soFar, DateUtils.today());
    }

    private String answerTrend() {
        Repo.WeekData week = repo.week();
        long total = 0;
        for (long value : week.expenses) total += value;
        long before = repo.previousWeekSpent();
        String direction = total >= before ? getString(R.string.ai_higher) : getString(R.string.ai_lower);
        String pct = before > 0 ? Math.abs(Math.round((total - before) * 100d / before)) + "%" : Money.format(Math.abs(total - before));
        Repo.Growth growth = repo.weekGrowth();
        String growthText = growth == null ? "" : getString(R.string.ai_answer_trend_growth_fmt, growth.category);
        return getString(R.string.ai_answer_trend_fmt, Money.format(total), direction, pct, growthText);
    }

    private String answerAnomaly() {
        if (ai == null) return getString(R.string.ai_loading);
        Anomaly a = biggestAnomaly();
        if (a == null) return getString(R.string.ai_answer_anomaly_none);
        return getString(R.string.ai_answer_anomaly_fmt, ai.anomalies.size(), describe(a));
    }

    @Nullable
    private Anomaly biggestAnomaly() {
        if (ai == null || ai.anomalies == null || ai.anomalies.isEmpty()) return null;
        Anomaly best = ai.anomalies.get(0);
        for (Anomaly a : ai.anomalies) if (a.amount > best.amount) best = a;
        return best;
    }

    private String describe(Anomaly a) {
        String what = a.merchantName != null && !a.merchantName.trim().isEmpty() ? a.merchantName
                : a.note != null && !a.note.trim().isEmpty() ? a.note : a.categoryName;
        String ratio = String.format(java.util.Locale.forLanguageTag("vi"), "%.1f", a.ratio).replace('.', ',');
        return getString(R.string.ai_anomaly_item_fmt, Money.format(a.amount), what, Dates.dayMonth(a.occurredOn),
                ratio, Money.format(a.median));
    }

    private vn.hoanglan.qlct.nep.util.GeminiApiClient.FinancialContext buildFinancialContext() {
        vn.hoanglan.qlct.nep.util.GeminiApiClient.FinancialContext ctx = new vn.hoanglan.qlct.nep.util.GeminiApiClient.FinancialContext();
        ctx.budget = repo.budget;
        ctx.spent = repo.monthSpent();
        ctx.forecast = repo.forecast();
        Repo.Slice top = repo.topCategory();
        if (top != null) {
            ctx.topCategory = top.name;
            ctx.topCategoryPercent = (int) Math.round(top.value * 100d / Math.max(1, ctx.spent));
        }
        Repo.WeekData week = repo.week();
        long totalWeek = 0;
        for (long v : week.expenses) totalWeek += v;
        ctx.thisWeekSpent = totalWeek;
        ctx.previousWeekSpent = repo.previousWeekSpent();
        Anomaly a = biggestAnomaly();
        if (a != null) {
            ctx.recentAnomalies = describe(a);
        }
        ctx.topPlaces = repo.topPlacesHabit();
        if (ctx.topPlaces != null && !ctx.topPlaces.isEmpty()) {
            ctx.spendingHabitsSummary = "Các địa điểm mua sắm thường xuyên nhất: " + ctx.topPlaces;
        }
        return ctx;
    }

    private void askAiWithContext(String prompt, String defaultFallback) {
        if (answer == null) return;
        answer.setText("✨ Nếp AI đang phân tích dữ liệu thực tế...");
        scrollToAnswer();
        vn.hoanglan.qlct.nep.util.GeminiApiClient.FinancialContext ctx = buildFinancialContext();
        vn.hoanglan.qlct.nep.util.GeminiApiClient.askFinancialAdvisor(prompt, ctx, new vn.hoanglan.qlct.nep.util.GeminiApiClient.ResponseCallback() {
            @Override
            public void onSuccess(String rawAnswer) {
                if (isAdded()) {
                    answer.setText(rawAnswer);
                    scrollToAnswer();
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (isAdded()) {
                    answer.setText(defaultFallback);
                    scrollToAnswer();
                }
            }
        });
    }

    private void handleCustomQuestion() {
        if (customQuestionInput == null || answer == null) return;
        String q = customQuestionInput.getText().toString().trim();
        if (q.isEmpty()) {
            Toast.makeText(requireContext(), "Vui lòng nhập câu hỏi cho Nếp AI", Toast.LENGTH_SHORT).show();
            return;
        }

        // Ẩn bàn phím mềm
        try {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(customQuestionInput.getWindowToken(), 0);
            }
        } catch (Exception ignored) {}

        answer.setText("✨ Nếp AI đang phân tích & trả lời...");
        scrollToAnswer();
        vn.hoanglan.qlct.nep.util.GeminiApiClient.FinancialContext ctx = buildFinancialContext();
        vn.hoanglan.qlct.nep.util.GeminiApiClient.askFinancialAdvisor(q, ctx, new vn.hoanglan.qlct.nep.util.GeminiApiClient.ResponseCallback() {
            @Override
            public void onSuccess(String rawAnswer) {
                if (isAdded()) {
                    answer.setText(rawAnswer);
                    scrollToAnswer();
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (isAdded()) {
                    String fallback = vn.hoanglan.qlct.nep.util.AiChatAssistant.answer(q, repo, ai);
                    answer.setText(fallback);
                    scrollToAnswer();
                }
            }
        });
    }

    private void scrollToAnswer() {
        if (answer == null) return;
        answer.post(() -> {
            View root = getView();
            if (root instanceof androidx.core.widget.NestedScrollView) {
                ((androidx.core.widget.NestedScrollView) root).fullScroll(android.view.View.FOCUS_DOWN);
            }
        });
    }
}
