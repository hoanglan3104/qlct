package vn.hoanglan.qlct.nep.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import vn.hoanglan.qlct.R;

import java.util.ArrayList;
import java.util.List;

public class DonutChartView extends View {

    public static final class Segment {
        public final long value;
        public final int color;

        public Segment(long value, int color) {
            this.value = value;
            this.color = color;
        }
    }

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final List<Segment> segments = new ArrayList<>();
    private long total;

    public DonutChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.BUTT);
        trackPaint.setColor(ContextCompat.getColor(context, R.color.donut_track));
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.BUTT);
    }

    public void setSegments(List<Segment> newSegments, long newTotal) {
        segments.clear();
        segments.addAll(newSegments);
        total = newTotal;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        float stroke = size * 16f / 128f;
        float radius = size * 52f / 128f;
        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;

        trackPaint.setStrokeWidth(stroke);
        arcPaint.setStrokeWidth(stroke);
        bounds.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius);
        canvas.drawArc(bounds, 0f, 360f, false, trackPaint);

        if (total <= 0) {
            return;
        }
        float gapDegrees = (float) Math.toDegrees(2.6 / radius);
        float start = -90f;
        for (Segment segment : segments) {
            float sweep = segment.value * 360f / total;
            float visible = Math.max(sweep - gapDegrees, 0.6f);
            arcPaint.setColor(segment.color);
            canvas.drawArc(bounds, start, visible, false, arcPaint);
            start += sweep;
        }
    }
}
