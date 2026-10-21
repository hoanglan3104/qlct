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

import java.util.Locale;

public class ColumnChartView extends View {

    public enum Style { RHYTHM, MONTH }

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private String[] labels = new String[0];
    private long[] values = new long[0];
    private Style style = Style.RHYTHM;
    private int highlight = -1;

    public ColumnChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        trackPaint.setColor(ContextCompat.getColor(context, R.color.surface_3));
        barPaint.setColor(ContextCompat.getColor(context, R.color.rhythm_bar));
        activeBarPaint.setColor(ContextCompat.getColor(context, R.color.jade));
        labelPaint.setColor(ContextCompat.getColor(context, R.color.muted));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context, R.font.ibm_plex_sans_regular));
        valuePaint.setColor(ContextCompat.getColor(context, R.color.ink_2));
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context, R.font.ibm_plex_sans_regular));
    }

    public void setData(String[] labels, long[] values, Style style, int highlight) {
        this.labels = labels;
        this.values = values;
        this.style = style;
        this.highlight = highlight;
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
        boolean showValues = style == Style.MONTH;
        float bottomLabels = getHeight() - dp(showValues ? 24 : 14);
        float columnHeight = bottomLabels - dp(2);
        float gap = dp(6);
        float columnWidth = (getWidth() - gap * (labels.length - 1)) / labels.length;
        float max = 1;
        for (long value : values) {
            max = Math.max(max, value);
        }
        labelPaint.setTextSize(dp(10));
        valuePaint.setTextSize(dp(9));

        for (int i = 0; i < labels.length; i++) {
            float left = i * (columnWidth + gap);
            float trackWidth = Math.min(columnWidth, dp(style == Style.MONTH ? 28 : 30));
            float trackLeft = left + (columnWidth - trackWidth) / 2f;
            float radius = dp(style == Style.MONTH ? 6 : 7);
            rect.set(trackLeft, dp(2), trackLeft + trackWidth, columnHeight);
            canvas.drawRoundRect(rect, radius, radius, trackPaint);

            long value = values[i];
            float percent = value > 0 ? Math.max(0.07f, value / max) : 0.04f;
            float barHeight = Math.max(dp(4), columnHeight * percent);
            rect.set(trackLeft, columnHeight - barHeight, trackLeft + trackWidth, columnHeight);
            boolean active = i == highlight || (style == Style.RHYTHM && value > 0 && value == max);
            canvas.drawRoundRect(rect, radius, radius, active ? activeBarPaint : barPaint);

            labelPaint.setColor(i == highlight && style == Style.MONTH
                    ? ContextCompat.getColor(getContext(), R.color.jade_dark)
                    : ContextCompat.getColor(getContext(), R.color.muted));
            canvas.drawText(labels[i], left + columnWidth / 2f, getHeight() - dp(10), labelPaint);

            if (showValues) {
                valuePaint.setColor(i == highlight
                        ? ContextCompat.getColor(getContext(), R.color.jade_dark)
                        : ContextCompat.getColor(getContext(), R.color.ink_2));
                String text = String.format(Locale.getDefault(), "%.1f", value / 1_000_000d);
                canvas.drawText(text, left + columnWidth / 2f, getHeight() - dp(1), valuePaint);
            }
        }
    }
}
