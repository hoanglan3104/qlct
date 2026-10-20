package vn.linhdo.qlct.ui.common;

import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;

import androidx.core.content.ContextCompat;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.formatter.ValueFormatter;

import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.Money;

/** Cấu hình chung cho biểu đồ MPAndroidChart theo theme sáng / tối (NFR-9). */
public final class Charts {
    /** Bảng màu danh mục, đủ tương phản trên nền sáng và tối. */
    public static final int[] PALETTE = {
            Color.parseColor("#2E9E5B"), Color.parseColor("#E05A47"), Color.parseColor("#3B82C4"),
            Color.parseColor("#E0A030"), Color.parseColor("#8E5CC4"), Color.parseColor("#2AA5A0"),
            Color.parseColor("#D9578E"), Color.parseColor("#7A8B3A"), Color.parseColor("#9C6B4A"),
            Color.parseColor("#6B7A8F"),
    };

    private Charts() {}

    public static int textColor(Context context) {
        TypedValue tv = new TypedValue();
        context.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurface, tv, true);
        return tv.data;
    }

    public static final ValueFormatter MONEY_AXIS = new ValueFormatter() {
        @Override
        public String getFormattedValue(float value) {
            return Money.compact((long) value);
        }
    };

    public static void styleBar(BarChart chart) {
        Context c = chart.getContext();
        int text = textColor(c);
        chart.getDescription().setEnabled(false);
        chart.setNoDataText("Chưa có dữ liệu trong kỳ này");
        chart.setNoDataTextColor(text);
        chart.setPinchZoom(false);
        chart.setDoubleTapToZoomEnabled(false);
        chart.setScaleEnabled(false);
        chart.getLegend().setTextColor(text);
        chart.getAxisRight().setEnabled(false);
        chart.getAxisLeft().setTextColor(text);
        chart.getAxisLeft().setAxisMinimum(0f);
        chart.getAxisLeft().setValueFormatter(MONEY_AXIS);
        chart.getAxisLeft().setGridColor(ContextCompat.getColor(c, R.color.surface_variant));
        XAxis x = chart.getXAxis();
        x.setPosition(XAxis.XAxisPosition.BOTTOM);
        x.setTextColor(text);
        x.setDrawGridLines(false);
        x.setGranularity(1f);
        x.setCenterAxisLabels(true);
    }

    public static void stylePie(PieChart chart) {
        int text = textColor(chart.getContext());
        chart.getDescription().setEnabled(false);
        chart.setNoDataText("Chưa có khoản chi trong kỳ này");
        chart.setNoDataTextColor(text);
        chart.setHoleRadius(58f);
        chart.setTransparentCircleRadius(62f);
        chart.setHoleColor(Color.TRANSPARENT);
        chart.setDrawEntryLabels(false);
        chart.setCenterTextColor(text);
        chart.getLegend().setEnabled(false);
        chart.setUsePercentValues(false);
    }
}
