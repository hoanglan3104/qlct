package vn.linhdo.qlct.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import vn.linhdo.qlct.R;

/** Thanh khoảng dự báo (docs/ui-redesign "Phân tích"): rãnh, đoạn thấp–cao, chấm ở giá trị giữa. */
public class RangeBarView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint span = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float low;
    private float mid;
    private float high;
    private float max = 1;

    public RangeBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        int primary = ContextCompat.getColor(context, R.color.brand);
        track.setColor(ContextCompat.getColor(context, R.color.surface_3));
        span.setColor((primary & 0x00FFFFFF) | 0x59000000);
        dot.setColor(primary);
        ring.setColor(ContextCompat.getColor(context, R.color.surface));
        setContentDescription("Khoảng dự báo");
    }

    /** Các giá trị cùng thang [0, max]. */
    public void set(long low, long mid, long high, long max) {
        this.low = low;
        this.mid = mid;
        this.high = high;
        this.max = Math.max(1, max);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int h = (int) (22 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), widthSpec), resolveSize(h, heightSpec));
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float r = 8 * d;
        float left = r;
        float width = getWidth() - 2 * r;
        float cy = getHeight() / 2f;
        rect.set(left, cy - 2 * d, left + width, cy + 2 * d);
        c.drawRoundRect(rect, 2 * d, 2 * d, track);
        float x1 = left + width * Math.min(1f, low / max);
        float x2 = left + width * Math.min(1f, high / max);
        rect.set(x1, cy - 5 * d, Math.max(x2, x1 + 2 * d), cy + 5 * d);
        c.drawRoundRect(rect, 5 * d, 5 * d, span);
        float xm = left + width * Math.min(1f, mid / max);
        c.drawCircle(xm, cy, r, ring);
        c.drawCircle(xm, cy, r - 3 * d, dot);
    }
}
