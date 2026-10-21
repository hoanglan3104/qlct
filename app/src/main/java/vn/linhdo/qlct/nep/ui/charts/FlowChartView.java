package vn.linhdo.qlct.nep.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import vn.linhdo.qlct.R;

public class FlowChartView extends View {

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint incomePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint expensePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();

    private String[] labels = new String[0];
    private long[] income = new long[0];
    private long[] expense = new long[0];

    public FlowChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        gridPaint.setColor(ContextCompat.getColor(context, R.color.chart_grid));
        gridPaint.setStrokeWidth(dp(1));
        incomePaint.setColor(ContextCompat.getColor(context, R.color.jade));
        expensePaint.setColor(ContextCompat.getColor(context, R.color.chart_expense));
        labelPaint.setColor(ContextCompat.getColor(context, R.color.muted));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context, R.font.ibm_plex_sans_regular));
    }

    public void setData(String[] labels, long[] income, long[] expense) {
        this.labels = labels;
        this.income = income;
        this.expense = expense;
        invalidate();
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (labels.length == 0) {
            return;
        }
        float left = dp(4);
        float right = getWidth() - dp(4);
        float top = dp(6);
        float bottom = getHeight() - dp(26);
        float plotHeight = bottom - top;
        long max = 1;
        for (long value : income) {
            max = Math.max(max, value);
        }
        for (long value : expense) {
            max = Math.max(max, value);
        }
        float scaleMax = max * 1.12f;

        for (int i = 0; i <= 4; i++) {
            float y = top + plotHeight * i / 4f;
            canvas.drawLine(left, y, right, y, gridPaint);
        }

        float groupWidth = (right - left) / labels.length;
        float barWidth = Math.max(dp(3), Math.min(dp(10), groupWidth * 0.24f));
        labelPaint.setTextSize(labels.length > 8 ? dp(8) : dp(10));
        float radius = dp(2);

        for (int index = 0; index < labels.length; index++) {
            float centerX = left + groupWidth * index + groupWidth / 2f;
            float incomeHeight = income[index] / scaleMax * plotHeight;
            float expenseHeight = expense[index] / scaleMax * plotHeight;

            bar.set(centerX - barWidth - dp(1.5f), bottom - incomeHeight,
                    centerX - dp(1.5f), bottom);
            canvas.drawRoundRect(bar, radius, radius, incomePaint);

            bar.set(centerX + dp(1.5f), bottom - expenseHeight,
                    centerX + barWidth + dp(1.5f), bottom);
            canvas.drawRoundRect(bar, radius, radius, expensePaint);

            canvas.drawText(labels[index], centerX, getHeight() - dp(8), labelPaint);
        }
    }
}
