package vn.linhdo.qlct.ui.common;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import vn.linhdo.qlct.databinding.ItemThemeCardBinding;
import vn.linhdo.qlct.databinding.SheetThemeBinding;

/**
 * Sheet "Giao diện &amp; Phong cách" (docs/ui-upgrade, U6.1). Chạm một bộ: lưu lựa chọn rồi recreate() Activity
 * để áp ngay mà không khởi động lại app (màn đang xem, bộ lọc trong ViewModel vẫn giữ).
 * Ô màu mẫu là màu bản sáng trong mockup. Sage trong mockup dùng Outfit cho chữ thường, nhưng Outfit thiếu dấu
 * tiếng Việt (DESIGN D15) nên cả 3 bộ giữ Plus Jakarta Sans cho chữ, Outfit cho số tiền.
 */
public final class ThemeSheet {
    private static final String[][] THEMES = {
            {Palette.EMERALD, "Neo-Fintech Emerald",
                    "Xanh ngọc lục bảo, sắc thái fintech hiện đại, tương phản đậm nét.",
                    "#032C22", "#059669", "#6EE7B7", "#F4F8F6"},
            {Palette.INDIGO, "Modern Indigo & Mint",
                    "Tím than và chàm điện tử, điểm ánh lavender, cảm giác công nghệ cao cấp.",
                    "#1E1B4B", "#4F46E5", "#818CF8", "#F5F6FF"},
            {Palette.SAGE, "Luxury Minimalist Sage",
                    "Nền sứ ấm và xanh xô thơm Bắc Âu, nhẹ nhàng, tối giản.",
                    "#1C2720", "#2D6349", "#8FB49E", "#F7F7F4"},
    };

    private ThemeSheet() {
    }

    public static void show(Activity activity) {
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LayoutInflater inflater = LayoutInflater.from(dialog.getContext());
        SheetThemeBinding s = SheetThemeBinding.inflate(inflater);
        String current = Palette.current(activity);
        float dp = activity.getResources().getDisplayMetrics().density;
        for (String[] t : THEMES) {
            ItemThemeCardBinding c = ItemThemeCardBinding.inflate(inflater, s.list, false);
            boolean on = t[0].equals(current);
            c.name.setText(t[1]);
            c.desc.setText(t[2]);
            c.dot.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(t[4])));
            for (int i = 3; i < 7; i++) {
                View sw = new View(dialog.getContext());
                sw.setBackgroundResource(vn.linhdo.qlct.R.drawable.bg_swatch);
                sw.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(t[i])));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (34 * dp), (int) (22 * dp));
                lp.setMarginEnd((int) (6 * dp));
                c.swatches.addView(sw, lp);
            }
            c.font.setText("Chữ: Plus Jakarta Sans · Số tiền: Outfit");
            Ui.visible(c.badge, on);
            c.card.setStrokeWidth((int) ((on ? 2 : 1) * dp));
            c.card.setStrokeColor(Palette.color(dialog.getContext(), on ? vn.linhdo.qlct.R.color.brand : vn.linhdo.qlct.R.color.outline));
            c.card.setContentDescription(t[1] + (on ? ", đang dùng" : ""));
            c.card.setOnClickListener(v -> {
                dialog.dismiss();
                if (on) return;
                Palette.save(activity, t[0]);
                activity.recreate();
            });
            s.list.addView(c.getRoot());
        }
        dialog.setContentView(s.getRoot());
        dialog.show();
    }
}
