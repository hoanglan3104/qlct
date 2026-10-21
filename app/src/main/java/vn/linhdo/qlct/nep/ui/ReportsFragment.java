package vn.linhdo.qlct.nep.ui;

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

import vn.linhdo.qlct.nep.MainActivity;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.nep.data.Repo;
import vn.linhdo.qlct.nep.ui.charts.ColumnChartView;
import vn.linhdo.qlct.nep.ui.charts.DonutChartView;
import vn.linhdo.qlct.nep.ui.charts.ForecastChartView;
import vn.linhdo.qlct.nep.ui.charts.FlowChartView;
import vn.linhdo.qlct.nep.util.Dates;
import vn.linhdo.qlct.nep.util.Money;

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
    private TextView kicker;
    private TextView title;
    private TextView delta;
    private TextView amount;
    private TextView amountLabel;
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
        kicker = view.findViewById(R.id.reportKicker);
        title = view.findViewById(R.id.reportTitle);
        delta = view.findViewById(R.id.reportDelta);
        amount = view.findViewById(R.id.reportAmount);
        amountLabel = view.findViewById(R.id.reportAmountLabel);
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

        periodDay.setOnClickListener(v -> setPeriod("day"));
        periodWeek.setOnClickListener(v -> setPeriod("week"));
        periodMonth.setOnClickListener(v -> setPeriod("month"));
        periodYear.setOnClickListener(v -> setPeriod("year"));
        view.findViewById(R.id.reportAiLink).setOnClickListener(v -> openAi());
        view.findViewById(R.id.reportAnalysisLink).setOnClickListener(v -> openAi());

        refresh();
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
        TextView[] tabs = {periodDay, periodWeek, periodMonth, periodYear};
        String[] keys = {"day", "week", "month", "year"};
        int selectedColor = ContextCompat.getColor(requireContext(), R.color.surface); // nền tab chọn là màu ink, chữ đảo theo chế độ sáng / tối
        int normalColor = ContextCompat.getColor(requireContext(), R.color.muted);
        for (int i = 0; i < tabs.length; i++) {
            boolean active = keys[i].equals(period);
            tabs[i].setSelected(active);
            tabs[i].setTextColor(active ? selectedColor : normalColor);
            tabs[i].setContentDescription(getString(i == 0 ? R.string.period_day : i == 1 ? R.string.period_week
                    : i == 2 ? R.string.period_month : R.string.period_year) + (active ? ", đang chọn" : ""));
        }
    }

    private void refresh() {
        if (getView() == null) {
            return;
        }
        updateTabs();
        Repo.PeriodData data = repo.period(period);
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
        amountLabel.setText(getString(R.string.report_amount_range, data.rangeLabel));
        chart.setData(data.labels, data.income, data.expense);

        List<Repo.Slice> slices = repo.breakdown();
        List<DonutChartView.Segment> segments = new ArrayList<>();
        for (Repo.Slice slice : slices) {
            segments.add(new DonutChartView.Segment(slice.value,
                    ContextCompat.getColor(requireContext(), slice.info.colorRes)));
        }
        donut.setSegments(segments, repo.monthSpent());
        donutTotal.setText(Money.compact(repo.monthSpent()));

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
                ((TextView) row.findViewById(R.id.legendValue)).setText(Money.compact(slice.value));
                legend.addView(row);
            }
        }

        // 6 tháng gần nhất (T-5 … tháng này) từ thống kê theo tháng của server.
        java.time.LocalDate today = vn.linhdo.qlct.core.DateUtils.today();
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
            // Như thiết kế: so tổng tháng này (đến hôm nay) với cả tháng trước, câu chữ ghi rõ "đến ngày".
            long pct = Math.round(Math.abs(now - prev) * 100d / prev);
            compareHelper.setText(getString(R.string.report_compare_fmt, month, Dates.dayMonth(Dates.today()),
                    now >= prev ? getString(R.string.ai_higher) : getString(R.string.ai_lower), prevMonth, pct + "%"));
        } else {
            compareHelper.setText(R.string.report_compare_first);
        }

        // Dự báo 3 mốc của server (forecast_months); chưa có thì ước theo nhịp tháng này.
        long forecast = repo.forecast();
        List<vn.linhdo.qlct.data.model.ForecastMonth> fm = repo.forecastMonths();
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
    }
}
