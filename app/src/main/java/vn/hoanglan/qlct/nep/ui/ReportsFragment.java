package vn.hoanglan.qlct.nep.ui;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import vn.hoanglan.qlct.nep.MainActivity;
import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.ui.charts.ColumnChartView;
import vn.hoanglan.qlct.nep.ui.charts.DonutChartView;
import vn.hoanglan.qlct.nep.ui.charts.ForecastChartView;
import vn.hoanglan.qlct.nep.ui.charts.FlowChartView;
import vn.hoanglan.qlct.nep.util.Dates;
import vn.hoanglan.qlct.nep.util.Money;

import android.app.DatePickerDialog;
import android.widget.ImageView;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ReportsFragment extends Fragment {

    private Repo repo;
    private final Runnable refreshListener = this::refresh;

    private TextView periodDay;
    private TextView periodWeek;
    private TextView periodMonth;
    private TextView periodYear;
    private TextView periodCustom;
    private View customDateBar;
    private TextView customDateText;
    private TextView customDateEditBtn;

    private TextView kicker;
    private TextView title;
    private TextView delta;
    private TextView amount;
    private TextView amountLabel;
    private TextView reportIncome;
    private TextView reportBalance;
    private TextView reportBalanceTitle;
    private LinearLayout reportMonthlyCalendarList;
    private FlowChartView chart;
    private DonutChartView donut;
    private TextView donutTotal;
    private LinearLayout legend;
    private ColumnChartView monthBars;
    private ForecastChartView forecastChart;
    private TextView forecast1;
    private TextView forecast2;
    private TextView forecast3;
    private TextView analysisTitle;
    private TextView analysisBody;
    private TextView compareHelper;
    private TextView forecastLabel1;
    private TextView forecastLabel2;
    private TextView forecastLabel3;
    private TextView footnote;
    private TextView trendPill;

    private String period = "month";
    private int selectedYear = LocalDate.now().getYear();
    private int selectedMonth = LocalDate.now().getMonthValue();
    private String customStartIso = LocalDate.now().withDayOfMonth(1).toString();
    private String customEndIso = LocalDate.now().toString();

    public ReportsFragment() {
        super(R.layout.fragment_reports);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        repo = Repo.get(requireContext());
        periodDay = view.findViewById(R.id.periodDay);
        periodWeek = view.findViewById(R.id.periodWeek);
        periodMonth = view.findViewById(R.id.periodMonth);
        periodYear = view.findViewById(R.id.periodYear);
        periodCustom = view.findViewById(R.id.periodCustom);
        customDateBar = view.findViewById(R.id.customDateBar);
        customDateText = view.findViewById(R.id.customDateText);
        customDateEditBtn = view.findViewById(R.id.customDateEditBtn);

        kicker = view.findViewById(R.id.reportKicker);
        title = view.findViewById(R.id.reportTitle);
        delta = view.findViewById(R.id.reportDelta);
        amount = view.findViewById(R.id.reportAmount);
        amountLabel = view.findViewById(R.id.reportAmountLabel);
        reportIncome = view.findViewById(R.id.reportIncome);
        reportBalance = view.findViewById(R.id.reportBalance);
        reportBalanceTitle = view.findViewById(R.id.reportBalanceTitle);
        reportMonthlyCalendarList = view.findViewById(R.id.reportMonthlyCalendarList);

        if (monthBars != null) {
            monthBars.setOnBarClickListener((idx, label, val) -> {
                int ago = 5 - idx;
                java.time.LocalDate target = java.time.LocalDate.now().minusMonths(ago);
                selectedYear = target.getYear();
                selectedMonth = target.getMonthValue();
                setPeriod("month");
            });
        }
        chart = view.findViewById(R.id.reportChart);
        donut = view.findViewById(R.id.reportDonut);
        donutTotal = view.findViewById(R.id.reportDonutTotal);
        legend = view.findViewById(R.id.reportLegend);
        monthBars = view.findViewById(R.id.monthBars);
        forecastChart = view.findViewById(R.id.forecastChart);
        forecast1 = view.findViewById(R.id.forecast1);
        forecast2 = view.findViewById(R.id.forecast2);
        forecast3 = view.findViewById(R.id.forecast3);
        analysisTitle = view.findViewById(R.id.reportAnalysisTitle);
        analysisBody = view.findViewById(R.id.reportAnalysisBody);
        compareHelper = view.findViewById(R.id.reportCompareHelper);
        forecastLabel1 = view.findViewById(R.id.forecastLabel1);
        forecastLabel2 = view.findViewById(R.id.forecastLabel2);
        forecastLabel3 = view.findViewById(R.id.forecastLabel3);
        footnote = view.findViewById(R.id.reportFootnote);
        trendPill = view.findViewById(R.id.reportTrendPill);

        selectedYear = repo.selectedYear;
        selectedMonth = repo.selectedMonth;
        period = "month";

        ImageView prevMonthBtn = view.findViewById(R.id.reportPrevMonthBtn);
        ImageView nextMonthBtn = view.findViewById(R.id.reportNextMonthBtn);
        ImageView titleArrow = view.findViewById(R.id.reportTitleArrow);

        if (prevMonthBtn != null) {
            prevMonthBtn.setOnClickListener(v -> {
                java.time.YearMonth ym = java.time.YearMonth.of(selectedYear, selectedMonth).minusMonths(1);
                selectedYear = ym.getYear();
                selectedMonth = ym.getMonthValue();
                repo.setSelectedMonth(selectedYear, selectedMonth);
                setPeriod("month");
            });
        }
        if (nextMonthBtn != null) {
            nextMonthBtn.setOnClickListener(v -> {
                java.time.YearMonth ym = java.time.YearMonth.of(selectedYear, selectedMonth).plusMonths(1);
                selectedYear = ym.getYear();
                selectedMonth = ym.getMonthValue();
                repo.setSelectedMonth(selectedYear, selectedMonth);
                setPeriod("month");
            });
        }

        title.setOnClickListener(v -> {
            if ("month".equals(period)) showMonthPickerDialog();
            else showTitleDatePicker();
        });
        if (titleArrow != null) {
            titleArrow.setOnClickListener(v -> {
                if ("month".equals(period)) showMonthPickerDialog();
                else showTitleDatePicker();
            });
        }

        periodDay.setOnClickListener(v -> setPeriod("day"));
        periodWeek.setOnClickListener(v -> setPeriod("week"));
        periodMonth.setOnClickListener(v -> {
            if ("month".equals(period)) {
                showMonthPickerDialog();
            } else {
                selectedYear = repo.selectedYear;
                selectedMonth = repo.selectedMonth;
                setPeriod("month");
            }
        });
        periodYear.setOnClickListener(v -> setPeriod("year"));
        periodCustom.setOnClickListener(v -> {
            if ("custom".equals(period)) {
                showCustomDateDialog();
            } else {
                setPeriod("custom");
            }
        });

        if (customDateBar != null) {
            customDateBar.setOnClickListener(v -> showCustomDateDialog());
        }
        if (customDateEditBtn != null) {
            customDateEditBtn.setOnClickListener(v -> showCustomDateDialog());
        }

        view.findViewById(R.id.reportAiLink).setOnClickListener(v -> openAi());
        view.findViewById(R.id.reportAnalysisLink).setOnClickListener(v -> openAi());

        refresh();
    }

    private void showMonthPickerDialog() {
        if (getContext() == null) return;
        List<Repo.MonthlyCalendarItem> calItems = repo.monthlyCalendarHistory(12);
        if (calItems.isEmpty()) return;

        com.google.android.material.bottomsheet.BottomSheetDialog dialog =
                new com.google.android.material.bottomsheet.BottomSheetDialog(requireContext());
        View sheet = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_month_picker_sheet, null);
        dialog.setContentView(sheet);

        LinearLayout list = sheet.findViewById(R.id.monthPickerList);
        View closeBtn = sheet.findViewById(R.id.monthPickerClose);
        if (closeBtn != null) {
            closeBtn.setOnClickListener(v -> dialog.dismiss());
        }

        LayoutInflater inflater = LayoutInflater.from(requireContext());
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
            calBalance.setTextColor(ContextCompat.getColor(requireContext(),
                    item.balance >= 0 ? R.color.jade : R.color.chart_expense));
            String changeStr = (item.net >= 0 ? "+" : "") + Money.compact(item.net);
            calDetail.setText("Thay đổi: " + changeStr + " (Thu " + Money.compact(item.income) + " · Chi " + Money.compact(item.expense) + ")");

            if (selectedYear == item.year && selectedMonth == item.month) {
                calRow.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_2));
            }

            calRow.setOnClickListener(v -> {
                repo.setSelectedMonth(item.year, item.month);
                selectedYear = item.year;
                selectedMonth = item.month;
                setPeriod("month");
                dialog.dismiss();
            });

            list.addView(calRow);
        }

        dialog.show();
    }

    private void showTitleDatePicker() {
        if (getContext() == null) return;
        if ("custom".equals(period)) {
            showCustomDateDialog();
            return;
        }

        // Mở trực tiếp DatePickerDialog chọn ngày / tháng ngay ở tiêu đề
        new DatePickerDialog(requireContext(), (view, year, month, dayOfMonth) -> {
            selectedYear = year;
            selectedMonth = month + 1;
            if ("day".equals(period)) {
                LocalDate picked = LocalDate.of(year, month + 1, dayOfMonth);
                customStartIso = picked.toString();
                customEndIso = picked.toString();
                period = "custom";
            } else {
                period = "month";
            }
            refresh();
        }, selectedYear, selectedMonth - 1, 1).show();
    }

    private void showCustomDateDialog() {
        if (getContext() == null) return;
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_date_range_picker, null);
        TextView fromDateView = dialogView.findViewById(R.id.rangeFromDate);
        TextView toDateView = dialogView.findViewById(R.id.rangeToDate);
        View preset7Days = dialogView.findViewById(R.id.preset7Days);
        View preset30Days = dialogView.findViewById(R.id.preset30Days);
        View presetThisMonth = dialogView.findViewById(R.id.presetThisMonth);
        View presetLastMonth = dialogView.findViewById(R.id.presetLastMonth);

        final String[] tempStart = {customStartIso};
        final String[] tempEnd = {customEndIso};

        Runnable updateLabels = () -> {
            fromDateView.setText(Dates.full(tempStart[0]));
            toDateView.setText(Dates.full(tempEnd[0]));
        };
        updateLabels.run();

        fromDateView.setOnClickListener(v -> {
            LocalDate d = LocalDate.parse(tempStart[0]);
            new DatePickerDialog(requireContext(), (p, y, m, day) -> {
                tempStart[0] = Dates.toIso(day, m + 1, y);
                if (tempStart[0].compareTo(tempEnd[0]) > 0) tempEnd[0] = tempStart[0];
                updateLabels.run();
            }, d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth()).show();
        });

        toDateView.setOnClickListener(v -> {
            LocalDate d = LocalDate.parse(tempEnd[0]);
            new DatePickerDialog(requireContext(), (p, y, m, day) -> {
                tempEnd[0] = Dates.toIso(day, m + 1, y);
                if (tempEnd[0].compareTo(tempStart[0]) < 0) tempStart[0] = tempEnd[0];
                updateLabels.run();
            }, d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth()).show();
        });

        LocalDate today = LocalDate.now();
        preset7Days.setOnClickListener(v -> {
            tempStart[0] = today.minusDays(6).toString();
            tempEnd[0] = today.toString();
            updateLabels.run();
        });
        preset30Days.setOnClickListener(v -> {
            tempStart[0] = today.minusDays(29).toString();
            tempEnd[0] = today.toString();
            updateLabels.run();
        });
        presetThisMonth.setOnClickListener(v -> {
            tempStart[0] = today.withDayOfMonth(1).toString();
            tempEnd[0] = today.toString();
            updateLabels.run();
        });
        presetLastMonth.setOnClickListener(v -> {
            LocalDate lm = today.minusMonths(1);
            tempStart[0] = lm.withDayOfMonth(1).toString();
            tempEnd[0] = lm.withDayOfMonth(lm.lengthOfMonth()).toString();
            updateLabels.run();
        });

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setView(dialogView)
                .setPositiveButton("Áp dụng", (d, w) -> {
                    customStartIso = tempStart[0];
                    customEndIso = tempEnd[0];
                    setPeriod("custom");
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (selectedYear != repo.selectedYear || selectedMonth != repo.selectedMonth) {
            selectedYear = repo.selectedYear;
            selectedMonth = repo.selectedMonth;
            refresh();
        }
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

    private void openAi() {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).goToTab(MainActivity.TAB_AI);
        }
    }

    private void setPeriod(String next) {
        period = next;
        refresh();
    }

    private void updateTabs() {
        TextView[] tabs = {periodDay, periodWeek, periodMonth, periodYear, periodCustom};
        String[] keys = {"day", "week", "month", "year", "custom"};
        int selectedColor = ContextCompat.getColor(requireContext(), R.color.surface);
        int normalColor = ContextCompat.getColor(requireContext(), R.color.muted);
        for (int i = 0; i < tabs.length; i++) {
            if (tabs[i] == null) continue;
            boolean active = keys[i].equals(period);
            tabs[i].setSelected(active);
            tabs[i].setTextColor(active ? selectedColor : normalColor);
        }

        if (customDateBar != null) {
            customDateBar.setVisibility("custom".equals(period) ? View.VISIBLE : View.GONE);
            if ("custom".equals(period) && customStartIso != null && customEndIso != null) {
                String sYear = customStartIso.length() >= 4 ? customStartIso.substring(0, 4) : "";
                String eYear = customEndIso.length() >= 4 ? customEndIso.substring(0, 4) : "";
                if (sYear.equals(eYear) && !sYear.isEmpty()) {
                    customDateText.setText(Dates.dayMonth(customStartIso) + "/" + sYear + " – " + Dates.dayMonth(customEndIso) + "/" + eYear);
                } else {
                    customDateText.setText(Dates.dayMonth(customStartIso) + "/" + sYear + " – " + Dates.dayMonth(customEndIso) + "/" + eYear);
                }
            }
        }
    }

    private void refresh() {
        if (getView() == null) {
            return;
        }
        updateTabs();

        Repo.PeriodData data;
        List<Repo.Slice> slices;
        long totalSpent;

        if ("custom".equals(period)) {
            data = repo.customPeriod(customStartIso, customEndIso);
            slices = repo.breakdownForRange(customStartIso, customEndIso);
            totalSpent = repo.rangeSpent(customStartIso, customEndIso);
        } else if ("month".equals(period)) {
            data = repo.monthPeriod(selectedYear, selectedMonth);
            slices = repo.breakdownForMonth(selectedYear, selectedMonth);
            totalSpent = repo.monthSpent(selectedYear, selectedMonth);
        } else {
            data = repo.period(period);
            slices = repo.breakdown();
            totalSpent = repo.monthSpent();
        }

        long spent = 0;
        long income = 0;
        for (long value : data.expense) {
            spent += value;
        }
        for (long value : data.income) {
            income += value;
        }

        kicker.setText(data.kicker);
        title.setText(data.title);
        delta.setText(data.delta);
        amount.setText(Money.format(spent));
        if (reportIncome != null) reportIncome.setText(Money.format(income));
        if (reportBalance != null) {
            long bal = income - spent;
            if ("month".equals(period)) {
                long cumulative = repo.cumulativeBalance(selectedYear, selectedMonth);
                reportBalance.setText(Money.format(cumulative));
                reportBalance.setTextColor(ContextCompat.getColor(requireContext(),
                        cumulative >= 0 ? R.color.jade : R.color.chart_expense));
                if (reportBalanceTitle != null) {
                    reportBalanceTitle.setText("Số dư ví cuối T" + selectedMonth);
                }
            } else {
                reportBalance.setText((bal >= 0 ? "+" : "") + Money.format(bal));
                reportBalance.setTextColor(ContextCompat.getColor(requireContext(),
                        bal >= 0 ? R.color.jade : R.color.chart_expense));
                if (reportBalanceTitle != null) {
                    reportBalanceTitle.setText("Chênh lệch thu chi");
                }
            }
        }

        if (getView() != null) {
            ImageView prevBtn = getView().findViewById(R.id.reportPrevMonthBtn);
            ImageView nextBtn = getView().findViewById(R.id.reportNextMonthBtn);
            boolean isMonth = "month".equals(period);
            if (prevBtn != null) prevBtn.setVisibility(isMonth ? View.VISIBLE : View.GONE);
            if (nextBtn != null) {
                nextBtn.setVisibility(isMonth ? View.VISIBLE : View.GONE);
                LocalDate today = LocalDate.now();
                boolean isCurrentMonth = (selectedYear == today.getYear() && selectedMonth == today.getMonthValue());
                nextBtn.setEnabled(!isCurrentMonth);
                nextBtn.setAlpha(isCurrentMonth ? 0.35f : 1.0f);
            }
        }
        amountLabel.setText(getString(R.string.report_amount_range, data.rangeLabel));
        chart.setData(data.labels, data.income, data.expense);

        List<DonutChartView.Segment> segments = new ArrayList<>();
        for (Repo.Slice slice : slices) {
            segments.add(new DonutChartView.Segment(slice.value,
                    ContextCompat.getColor(requireContext(), slice.info.colorRes)));
        }
        donut.setSegments(segments, totalSpent);
        donutTotal.setText(Money.compact(totalSpent));

        legend.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        if (slices.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText("Chưa có chi tiêu trong tháng.");
            empty.setTextColor(ContextCompat.getColor(requireContext(), R.color.muted));
            empty.setTextSize(12.5f);
            legend.addView(empty);
        } else {
            for (Repo.Slice slice : slices) {
                View row = inflater.inflate(R.layout.item_legend, legend, false);
                row.findViewById(R.id.legendSwatch).setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), slice.info.colorRes)));
                ((TextView) row.findViewById(R.id.legendName)).setText(slice.name);
                TextView percentView = row.findViewById(R.id.legendPercent);
                if (percentView != null) {
                    long pct = totalSpent > 0 ? Math.round(slice.value * 100d / totalSpent) : 0;
                    percentView.setText(pct + "%");
                }
                ((TextView) row.findViewById(R.id.legendValue)).setText(Money.format(slice.value));
                legend.addView(row);
            }
        }

        // 6 tháng gần nhất (T-5 … tháng này) từ thống kê theo tháng của server.
        java.time.LocalDate today = vn.hoanglan.qlct.core.DateUtils.today();
        long[] monthValues = new long[6];
        String[] monthLabels = new String[6];
        for (int i = 0; i < 6; i++) {
            int ago = 5 - i;
            monthValues[i] = repo.monthExpense(ago);
            monthLabels[i] = "T" + today.minusMonths(ago).getMonthValue();
        }
        monthBars.setData(monthLabels, monthValues, ColumnChartView.Style.MONTH, 5);
        int month = today.getMonthValue();
        int prevMonth = today.minusMonths(1).getMonthValue();
        long now = repo.monthSpent();
        long prev = repo.monthExpense(1);
        if (repo.hasMonth(1) && prev > 0) {
            long diff = Math.abs(now - prev);
            long pct = Math.round(diff * 100d / prev);
            // Tránh lỗi mẫu số quá nhỏ sinh ra tỉ lệ phần trăm vô lý như 5847%
            String deltaStr = (pct > 200 || prev < 100_000) ? Money.compact(diff) : (pct + "%");
            compareHelper.setText(getString(R.string.report_compare_fmt, month, Dates.dayMonth(Dates.today()),
                    now >= prev ? getString(R.string.ai_higher) : getString(R.string.ai_lower), prevMonth, deltaStr));
        } else {
            compareHelper.setText(R.string.report_compare_first);
        }

        // Dự báo 3 mốc của server (forecast_months); chưa có thì ước theo nhịp tháng này.
        long forecast = repo.forecast();
        List<vn.hoanglan.qlct.data.model.ForecastMonth> fm = repo.forecastMonths();
        long[] forecastValues = new long[4];
        String[] forecastLabels = new String[4];
        forecastValues[0] = now;
        forecastLabels[0] = Dates.dayMonth(Dates.today());
        TextView[] values = {forecast1, forecast2, forecast3};
        TextView[] labels = {forecastLabel1, forecastLabel2, forecastLabel3};
        for (int i = 0; i < 3; i++) {
            long v;
            String end;
            if (i < fm.size()) {
                v = fm.get(i).mid;
                end = fm.get(i).monthEnd;
            } else {
                java.time.LocalDate e = today.plusMonths(i);
                v = forecast;
                end = e.withDayOfMonth(e.lengthOfMonth()).toString();
            }
            forecastValues[i + 1] = v;
            forecastLabels[i + 1] = Dates.dayMonth(end);
            values[i].setText(Money.compact(v));
            labels[i].setText(Dates.dayMonth(end));
        }
        forecastChart.setData(forecastValues, forecastLabels);
        trendPill.setText(Ui.trendLabel(requireContext(), forecastValues[3], forecastValues[1]));
        if (!fm.isEmpty()) forecast = fm.get(0).mid;
        footnote.setText(R.string.report_footnote_real);

        long forecastGap = repo.budget - forecast;
        analysisTitle.setText(forecastGap >= 0
                ? R.string.report_insight_title_safe
                : R.string.report_insight_title_over);

        StringBuilder body = new StringBuilder(!repo.hasMonth(1) || prev <= 0 ? getString(R.string.report_lead_none)
                : now >= prev ? getString(R.string.report_lead_up_fmt, prevMonth)
                : getString(R.string.report_lead_down_fmt, prevMonth)).append(' ');
        if (slices.size() >= 2) {
            body.append(getString(R.string.report_analysis_top_two,
                    slices.get(0).name.toLowerCase(new Locale("vi", "VN")) + " " + Money.format(slices.get(0).value),
                    slices.get(1).name.toLowerCase(new Locale("vi", "VN")) + " " + Money.format(slices.get(1).value)));
        } else if (slices.size() == 1) {
            body.append(getString(R.string.report_analysis_top_one,
                    slices.get(0).name.toLowerCase(new Locale("vi", "VN")) + " " + Money.format(slices.get(0).value)));
        } else {
            body.append(getString(R.string.report_analysis_none));
        }
        body.append(' ').append(forecastGap >= 0
                ? getString(R.string.report_analysis_safe, Money.format(forecastGap))
                : getString(R.string.report_analysis_over, Money.format(-forecastGap)));
        analysisBody.setText(body.toString());

        StringBuilder chartDescription = new StringBuilder(data.title);
        for (int i = 0; i < data.labels.length; i++) {
            chartDescription.append(", ").append(data.labels[i])
                    .append(" thu ").append(Money.format(data.income[i]))
                    .append(" chi ").append(Money.format(data.expense[i]));
        }
        chart.setContentDescription(chartDescription.toString());

        // Cập nhật Danh sách Thống kê số dư theo lịch hàng tháng (12 tháng gần nhất)
        if (reportMonthlyCalendarList != null) {
            reportMonthlyCalendarList.removeAllViews();
            java.util.List<vn.hoanglan.qlct.nep.data.Repo.MonthlyCalendarItem> calItems = repo.monthlyCalendarHistory(12);
            for (vn.hoanglan.qlct.nep.data.Repo.MonthlyCalendarItem item : calItems) {
                View calRow = inflater.inflate(R.layout.item_monthly_calendar, reportMonthlyCalendarList, false);
                TextView calLabel = calRow.findViewById(R.id.monthCalLabel);
                TextView calTxCount = calRow.findViewById(R.id.monthCalTxCount);
                TextView calBalance = calRow.findViewById(R.id.monthCalBalance);
                TextView calDetail = calRow.findViewById(R.id.monthCalDetail);

                boolean isCurrent = (item.year == vn.hoanglan.qlct.core.DateUtils.today().getYear()
                        && item.month == vn.hoanglan.qlct.core.DateUtils.today().getMonthValue());
                calLabel.setText("Tháng " + item.month + "/" + item.year + (isCurrent ? " (Hiện tại)" : ""));
                calTxCount.setText(item.txCount + " giao dịch");
                calBalance.setText(Money.format(item.balance));
                calBalance.setTextColor(ContextCompat.getColor(requireContext(),
                        item.balance >= 0 ? R.color.jade : R.color.chart_expense));
                String changeStr = (item.net >= 0 ? "+" : "") + Money.compact(item.net);
                calDetail.setText("Thay đổi: " + changeStr + " (Thu " + Money.compact(item.income) + " · Chi " + Money.compact(item.expense) + ")");

                calRow.setOnClickListener(v -> {
                    selectedYear = item.year;
                    selectedMonth = item.month;
                    repo.setSelectedMonth(selectedYear, selectedMonth);
                    setPeriod("month");
                });

                // Highlight tháng đang chọn
                if ("month".equals(period) && selectedYear == item.year && selectedMonth == item.month) {
                    calRow.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_2));
                }

                reportMonthlyCalendarList.addView(calRow);
            }
        }
    }
}
