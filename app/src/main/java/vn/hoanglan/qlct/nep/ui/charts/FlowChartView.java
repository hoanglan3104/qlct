package vn.hoanglan.qlct.nep.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import vn.hoanglan.qlct.R;

import java.util.Locale;

public class FlowChartView extends View {

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint incomePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint expensePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private final RectF tooltipRect = new RectF();

    private String[] labels = new String[0];
    private long[] income = new long[0];
    private long[] expense = new long[0];
    private int selectedIndex = -1;

    public FlowChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        gridPaint.setColor(ContextCompat.getColor(context, R.color.chart_grid));
        gridPaint.setStrokeWidth(dp(1));
        incomePaint.setColor(ContextCompat.getColor(context, R.color.jade));
        expensePaint.setColor(ContextCompat.getColor(context, R.color.chart_expense));
        labelPaint.setColor(ContextCompat.getColor(context, R.color.muted));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context, R.font.ibm_plex_sans_regular));

        valuePaint.setColor(ContextCompat.getColor(context, R.color.ink_2));
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setTextSize(dp(8.5f));
        valuePaint.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context, R.font.ibm_plex_sans_semibold));

        axisPaint.setColor(ContextCompat.getColor(context, R.color.muted));
        axisPaint.setTextAlign(Paint.Align.RIGHT);
        axisPaint.setTextSize(dp(8.5f));
        axisPaint.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context, R.font.ibm_plex_sans_regular));

        tooltipPaint.setColor(ContextCompat.getColor(context, R.color.ink));
        tooltipPaint.setStyle(Paint.Style.FILL);
        tooltipTextPaint.setColor(ContextCompat.getColor(context, R.color.white));
        tooltipTextPaint.setTextAlign(Paint.Align.CENTER);
        tooltipTextPaint.setTextSize(dp(9.5f));
        tooltipTextPaint.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context, R.font.ibm_plex_sans_semibold));
    }

    public void setData(String[] labels, long[] income, long[] expense) {
        this.labels = labels;
        this.income = income;
        this.expense = expense;
        this.selectedIndex = -1;
        invalidate();
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private String formatCompact(long value) {
        if (value <= 0) return "";
        if (value >= 1_000_000_000L) {
            return String.format(Locale.getDefault(), "%.1fB", value / 1_000_000_000d);
        } else if (value >= 1_000_000L) {
            return String.format(Locale.getDefault(), "%.1ftr", value / 1_000_000d);
        } else if (value >= 1000L) {
            return (value / 1000L) + "k";
        }
        return String.valueOf(value);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (labels.length == 0) return super.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
            float axisMarginRight = dp(32);
            float left = dp(6);
            float right = getWidth() - axisMarginRight;
            float groupWidth = (right - left) / labels.length;
            int idx = (int) ((event.getX() - left) / groupWidth);
            if (idx >= 0 && idx < labels.length) {
                if (selectedIndex != idx) {
                    selectedIndex = idx;
                    invalidate();
                }
                return true;
            }
        } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
            // Keep selected or reset on tap
            invalidate();
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (labels.length == 0) {
            return;
        }
        float axisMarginRight = dp(32);
        float left = dp(6);
        float right = getWidth() - axisMarginRight;
        float top = dp(16);
        float bottom = getHeight() - dp(24);
        float plotHeight = bottom - top;

        long max = 1;
        for (long value : income) {
            max = Math.max(max, value);
        }
        for (long value : expense) {
            max = Math.max(max, value);
        }
        float scaleMax = max * 1.15f;

        // Vẽ 4 đường lưới ngang kèm số đo Y-axis bên phải
        for (int i = 0; i <= 3; i++) {
            float y = top + plotHeight * i / 3f;
            canvas.drawLine(left, y, right, y, gridPaint);

            long valAtLine = Math.round(scaleMax * (3 - i) / 3.0);
            String axisText = formatCompact(valAtLine);
            if (i == 3) axisText = "0";
            canvas.drawText(axisText, getWidth() - dp(2), y + dp(3), axisPaint);
        }

        float groupWidth = (right - left) / labels.length;
        float barWidth = Math.max(dp(3), Math.min(dp(11), groupWidth * 0.26f));
        labelPaint.setTextSize(labels.length > 8 ? dp(8.5f) : dp(10f));
        float radius = dp(3);

        for (int index = 0; index < labels.length; index++) {
            float centerX = left + groupWidth * index + groupWidth / 2f;
            float incH = scaleMax > 0 ? (income[index] / scaleMax * plotHeight) : 0;
            float expH = scaleMax > 0 ? (expense[index] / scaleMax * plotHeight) : 0;

            // Bar Thu nhập (Xanh)
            bar.set(centerX - barWidth - dp(1.5f), bottom - incH,
                    centerX - dp(1.5f), bottom);
            canvas.drawRoundRect(bar, radius, radius, incomePaint);

            // Bar Chi tiêu (Cam đỏ)
            bar.set(centerX + dp(1.5f), bottom - expH,
                    centerX + barWidth + dp(1.5f), bottom);
            canvas.drawRoundRect(bar, radius, radius, expensePaint);

            // Nhãn số liệu chi tiết phía trên các cột nếu có giá trị
            if (incH > dp(14)) {
                valuePaint.setColor(ContextCompat.getColor(getContext(), R.color.jade));
                canvas.drawText(formatCompact(income[index]), centerX - barWidth / 2f - dp(1.5f), bottom - incH - dp(2), valuePaint);
            }
            if (expH > dp(14)) {
                valuePaint.setColor(ContextCompat.getColor(getContext(), R.color.chart_expense));
                canvas.drawText(formatCompact(expense[index]), centerX + barWidth / 2f + dp(1.5f), bottom - expH - dp(2), valuePaint);
            }

            // Nhãn trục X (Tuần 1, Tuần 2... hoặc ngày)
            boolean isSel = (index == selectedIndex);
            labelPaint.setColor(ContextCompat.getColor(getContext(), isSel ? R.color.ink : R.color.muted));
            canvas.drawText(labels[index], centerX, getHeight() - dp(6), labelPaint);
        }

        // Nếu có cột đang được chọn/chạm, vẽ tooltip nổi bật số tiền thu và chi
        if (selectedIndex >= 0 && selectedIndex < labels.length) {
            float centerX = left + groupWidth * selectedIndex + groupWidth / 2f;
            String tip = labels[selectedIndex] + ": Thu " + formatCompact(income[selectedIndex]) + " | Chi " + formatCompact(expense[selectedIndex]);
            float tipWidth = tooltipTextPaint.measureText(tip) + dp(16);
            float tipLeft = Math.max(dp(8), Math.min(getWidth() - tipWidth - dp(8), centerX - tipWidth / 2f));
            tooltipRect.set(tipLeft, dp(1), tipLeft + tipWidth, dp(18));
            canvas.drawRoundRect(tooltipRect, dp(4), dp(4), tooltipPaint);
            canvas.drawText(tip, tipLeft + tipWidth / 2f, dp(13), tooltipTextPaint);
        }
    }
}
