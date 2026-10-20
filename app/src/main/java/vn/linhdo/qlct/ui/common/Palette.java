package vn.linhdo.qlct.ui.common;

import android.app.Activity;
import android.content.Context;
import android.util.SparseIntArray;
import android.util.TypedValue;

import androidx.annotation.ColorRes;
import androidx.core.content.ContextCompat;

import vn.linhdo.qlct.R;

/**
 * Bộ giao diện (U6.1): Emerald (mặc định), Indigo & Mint, Sage. Lựa chọn lưu trong máy;
 * Activity gọi {@link #apply(Activity)} trước super.onCreate, đổi bộ thì recreate() để áp ngay.
 * Màu đổi theo bộ là thuộc tính ?attr/q_*; {@link #color} tra màu theo theme của context.
 */
public final class Palette {
    public static final String EMERALD = "emerald";
    public static final String INDIGO = "indigo";
    public static final String SAGE = "sage";

    private static final String PREFS = "qlct_ui";
    private static final String KEY = "palette";
    private static final SparseIntArray ATTR = new SparseIntArray();

    static {
        ATTR.put(R.color.brand, R.attr.q_brand);
        ATTR.put(R.color.on_brand, R.attr.q_on_brand);
        ATTR.put(R.color.brand_container, R.attr.q_brand_container);
        ATTR.put(R.color.on_brand_container, R.attr.q_on_brand_container);
        ATTR.put(R.color.hero, R.attr.q_hero);
        ATTR.put(R.color.on_hero_2, R.attr.q_on_hero_2);
        ATTR.put(R.color.background, R.attr.q_background);
        ATTR.put(R.color.surface, R.attr.q_surface);
        ATTR.put(R.color.surface_2, R.attr.q_surface_2);
        ATTR.put(R.color.surface_3, R.attr.q_surface_3);
        ATTR.put(R.color.outline, R.attr.q_outline);
        ATTR.put(R.color.outline_strong, R.attr.q_outline_strong);
        ATTR.put(R.color.text, R.attr.q_text);
        ATTR.put(R.color.text_2, R.attr.q_text_2);
        ATTR.put(R.color.text_3, R.attr.q_text_3);
        ATTR.put(R.color.income, R.attr.q_income);
        ATTR.put(R.color.money_in, R.attr.q_money_in);
        ATTR.put(R.color.money_out, R.attr.q_money_out);
        ATTR.put(R.color.snackbar_bg, R.attr.q_snackbar_bg);
        ATTR.put(R.color.snackbar_text, R.attr.q_snackbar_text);
        ATTR.put(R.color.snackbar_action, R.attr.q_snackbar_action);
        ATTR.put(R.color.secondary, R.attr.q_secondary);
        ATTR.put(R.color.secondary_container, R.attr.q_secondary_container);
        ATTR.put(R.color.surface_variant, R.attr.q_surface_variant);
        ATTR.put(R.color.on_surface, R.attr.q_on_surface);
        ATTR.put(R.color.on_surface_variant, R.attr.q_on_surface_variant);
        ATTR.put(R.color.chart_income, R.attr.q_chart_income);
        ATTR.put(R.color.chart_expense, R.attr.q_chart_expense);
        ATTR.put(R.color.chart_idle, R.attr.q_chart_idle);
        ATTR.put(R.color.hero_start, R.attr.q_hero_start);
        ATTR.put(R.color.hero_mid, R.attr.q_hero_mid);
        ATTR.put(R.color.hero_end, R.attr.q_hero_end);
        ATTR.put(R.color.hero_glow, R.attr.q_hero_glow);
        ATTR.put(R.color.card_shadow, R.attr.q_card_shadow);
    }

    private Palette() {
    }

    public static String current(Context c) {
        String p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, EMERALD);
        return INDIGO.equals(p) || SAGE.equals(p) ? p : EMERALD;
    }

    public static void save(Context c, String palette) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, palette).apply();
    }

    public static int themeRes(String palette) {
        if (INDIGO.equals(palette)) return R.style.Theme_Qlct_Indigo;
        if (SAGE.equals(palette)) return R.style.Theme_Qlct_Sage;
        return R.style.Theme_Qlct;
    }

    /** Gọi trước super.onCreate để mọi view, sheet, hộp thoại dùng đúng bộ màu. */
    public static void apply(Activity a) {
        a.setTheme(themeRes(current(a)));
    }

    /** Như ContextCompat.getColor nhưng màu thuộc bộ giao diện lấy theo theme của context. */
    public static int color(Context c, @ColorRes int res) {
        int attr = ATTR.get(res, 0);
        if (attr != 0) {
            TypedValue v = new TypedValue();
            if (c.getTheme().resolveAttribute(attr, v, true)) {
                return v.resourceId != 0 ? ContextCompat.getColor(c, v.resourceId) : v.data;
            }
        }
        return ContextCompat.getColor(c, res);
    }
}
