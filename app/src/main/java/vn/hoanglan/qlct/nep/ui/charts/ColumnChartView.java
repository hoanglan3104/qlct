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

public class ColumnChartView extends View {

    public enum Style { RHYTHM, MONTH }

    public interface OnBarClickListener {
        void onBarClick(int index, String label, long value);
    }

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
    private OnBarClickListener onBarClickListener;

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

    public void setOnBarClickListener(OnBarClickListener listener) {
        this.onBarClickListener = listener;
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
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP && labels.length > 0) {
            float gap = dp(6);
            float columnWidth = (getWidth() - gap * (labels.length - 1)) / labels.length;
            int index = (int) (event.getX() / (columnWidth + gap));
            if (index >= 0 && index < labels.length) {
                highlight = index;
                invalidate();
                if (onBarClickListener != null) {
                    onBarClickListener.onBarClick(index, labels[index], values[index]);
                }
                return true;
            }
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (labels.length == 0) {
            return;
        }
        boolean showValues = style == Style.MONTH;
        float bottomMargin = dp(showValues ? 38 : 24);
        float columnHeight = getHeight() - bottomMargin;
        float gap = dp(6);
        float columnWidth = (getWidth() - gap * (labels.length - 1)) / labels.length;
        float max = 1;
        for (long value : values) {
            max = Math.max(max, value);
        }
        labelPaint.setTextSize(dp(11.5f));
        valuePaint.setTextSize(dp(9.5f));

        for (int i = 0; i < labels.length; i++) {
            float left = i * (columnWidth + gap);
            float trackWidth = Math.min(columnWidth, dp(style == Style.MONTH ? 28 : 28));
            float trackLeft = left + (columnWidth - trackWidth) / 2f;
            float radius = dp(6);
            rect.set(trackLeft, dp(4), trackLeft + trackWidth, columnHeight);
            canvas.drawRoundRect(rect, radius, radius, trackPaint);

            long value = values[i];
            float percent = value > 0 ? Math.max(0.08f, value / max) : 0.04f;
            float barHeight = Math.max(dp(5), (columnHeight - dp(4)) * percent);
            rect.set(trackLeft, columnHeight - barHeight, trackLeft + trackWidth, columnHeight);
            boolean active = i == highlight || (style == Style.RHYTHM && value > 0 && value == max);
            canvas.drawRoundRect(rect, radius, radius, active ? activeBarPaint : barPaint);

            boolean isActiveLabel = active || (i == highlight);
            labelPaint.setColor(ContextCompat.getColor(getContext(), isActiveLabel ? R.color.ink : R.color.muted));
            float labelY = showValues ? (getHeight() - dp(20)) : (getHeight() - dp(6));
            canvas.drawText(labels[i], left + columnWidth / 2f, labelY, labelPaint);

            if (showValues) {
                valuePaint.setColor(ContextCompat.getColor(getContext(), i == highlight ? R.color.gold : R.color.ink_2));
                String text;
                if (value >= 1_000_000L) {
                    text = String.format(Locale.getDefault(), "%.1ftr", value / 1_000_000d);
                } else if (value >= 1000L) {
                    text = (value / 1000L) + "k";
                } else if (value > 0) {
                    text = String.valueOf(value);
                } else {
                    text = "0";
                }
                canvas.drawText(text, left + columnWidth / 2f, getHeight() - dp(5), valuePaint);
            }
        }
    }
}
