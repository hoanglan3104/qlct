package vn.hoanglan.qlct.nep.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import vn.hoanglan.qlct.R;

public class ForecastChartView extends View {

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dashedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint baselinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private long[] values = new long[0];
    private String[] labels = new String[0];

    public ForecastChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        int jade = ContextCompat.getColor(context, R.color.jade);
        linePaint.setColor(jade);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dp(2.4f));
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        dashedPaint.setColor(jade);
        dashedPaint.setStyle(Paint.Style.STROKE);
        dashedPaint.setStrokeWidth(dp(2.2f));
        dashedPaint.setStrokeCap(Paint.Cap.ROUND);
        dashedPaint.setPathEffect(new DashPathEffect(new float[]{dp(5), dp(5)}, 0));

        dotPaint.setColor(jade);
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setStrokeWidth(dp(2));
        holePaint.setColor(ContextCompat.getColor(context, R.color.surface));
        holePaint.setStyle(Paint.Style.FILL);

        labelPaint.setColor(ContextCompat.getColor(context, R.color.muted));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context, R.font.ibm_plex_sans_regular));

        baselinePaint.setColor(ContextCompat.getColor(context, R.color.chart_grid));
        baselinePaint.setStrokeWidth(dp(1));
    }

    public void setData(long[] values, String[] labels) {
        this.values = values;
        this.labels = labels;
        invalidate();
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (values.length < 2) {
            return;
        }
        float left = dp(18);
        float right = getWidth() - dp(18);
        float top = dp(12);
        float bottom = getHeight() - dp(34);
        long max = 1;
        for (long value : values) {
            max = Math.max(max, value);
        }
        float scaleMax = max * 1.12f;
        PointF[] points = new PointF[values.length];
        for (int i = 0; i < values.length; i++) {
            float x = left + (right - left) * i / (values.length - 1f);
            float y = bottom - (values[i] / scaleMax) * (bottom - top);
            points[i] = new PointF(x, y);
        }

        canvas.drawLine(left, bottom, right, bottom, baselinePaint);

        path.reset();
        path.moveTo(points[0].x, points[0].y);
        path.lineTo(points[1].x, points[1].y);
        canvas.drawPath(path, linePaint);

        path.reset();
        path.moveTo(points[1].x, points[1].y);
        for (int i = 2; i < points.length; i++) {
            path.lineTo(points[i].x, points[i].y);
        }
        canvas.drawPath(path, dashedPaint);

        labelPaint.setTextSize(dp(9));
        for (int i = 0; i < points.length; i++) {
            if (i < 2) {
                canvas.drawCircle(points[i].x, points[i].y, dp(4), dotPaint);
            } else {
                canvas.drawCircle(points[i].x, points[i].y, dp(4), dotPaint);
                canvas.drawCircle(points[i].x, points[i].y, dp(2), holePaint);
            }
            if (i < labels.length) {
                canvas.drawText(labels[i], points[i].x, getHeight() - dp(14), labelPaint);
            }
        }
    }
}
