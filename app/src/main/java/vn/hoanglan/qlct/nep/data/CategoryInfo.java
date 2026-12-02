package vn.hoanglan.qlct.nep.data;

import vn.hoanglan.qlct.R;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class CategoryInfo {
    public final String name;
    public final int iconRes;
    public final int colorRes;
    public final int softColorRes;

    private CategoryInfo(String name, int iconRes, int colorRes, int softColorRes) {
        this.name = name;
        this.iconRes = iconRes;
        this.colorRes = colorRes;
        this.softColorRes = softColorRes;
    }

    public static final List<String> EXPENSE_CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            "Ăn uống", "Mua sắm", "Đi lại", "Nhà ở", "Sinh hoạt",
            "Sức khỏe", "Giải trí", "Giáo dục"
    ));

    private static final CategoryInfo[] ALL = new CategoryInfo[]{
            new CategoryInfo("Ăn uống", R.drawable.ic_food, R.color.cat_food, R.color.cat_food_soft),
            new CategoryInfo("Mua sắm", R.drawable.ic_shop, R.color.cat_shop, R.color.cat_shop_soft),
            new CategoryInfo("Đi lại", R.drawable.ic_transport, R.color.cat_transport, R.color.cat_transport_soft),
            new CategoryInfo("Nhà ở", R.drawable.ic_housecost, R.color.cat_house, R.color.cat_house_soft),
            new CategoryInfo("Sinh hoạt", R.drawable.ic_utilities, R.color.cat_utilities, R.color.cat_utilities_soft),
            new CategoryInfo("Sức khỏe", R.drawable.ic_health, R.color.cat_health, R.color.cat_health_soft),
            new CategoryInfo("Giải trí", R.drawable.ic_fun, R.color.cat_fun, R.color.cat_fun_soft),
            new CategoryInfo("Giáo dục", R.drawable.ic_education, R.color.cat_education, R.color.cat_education_soft),
            new CategoryInfo("Thu nhập", R.drawable.ic_income, R.color.cat_food, R.color.cat_food_soft),
    };

    /** Icon danh mục trên server (migration core) → tên danh mục của thiết kế để lấy hình / màu. */
    private static final java.util.Map<String, String> ICON_TO_DESIGN = new java.util.HashMap<>();

    static {
        ICON_TO_DESIGN.put("restaurant", "Ăn uống");
        ICON_TO_DESIGN.put("shopping_bag", "Mua sắm");
        ICON_TO_DESIGN.put("directions_car", "Đi lại");
        ICON_TO_DESIGN.put("bolt", "Sinh hoạt");
        ICON_TO_DESIGN.put("home", "Nhà ở");
        ICON_TO_DESIGN.put("favorite", "Sức khỏe");
        ICON_TO_DESIGN.put("school", "Giáo dục");
        ICON_TO_DESIGN.put("sports_esports", "Giải trí");
        ICON_TO_DESIGN.put("payments", "Thu nhập");
        ICON_TO_DESIGN.put("emoji_events", "Thu nhập");
        ICON_TO_DESIGN.put("card_giftcard", "Thu nhập");
        ICON_TO_DESIGN.put("savings", "Thu nhập");
    }

    /** Hình / màu cho một giao dịch: theo icon server, giữ tên danh mục thật để hiển thị. */
    public static CategoryInfo of(Transaction t) {
        if (t == null) {
            return of("Khác");
        }
        String design = t.icon == null ? null : ICON_TO_DESIGN.get(t.icon);
        if (design == null && t.isIncome()) {
            design = "Thu nhập";
        }
        CategoryInfo base = of(design != null ? design : t.category);
        return new CategoryInfo(t.category, base.iconRes, base.colorRes, base.softColorRes);
    }

    public static boolean isFood(Transaction t) {
        return "restaurant".equals(t.icon) || "Ăn uống".equals(t.category);
    }

    public static CategoryInfo of(String name) {
        for (CategoryInfo info : ALL) {
            if (info.name.equals(name)) {
                return info;
            }
        }
        return new CategoryInfo(name, R.drawable.ic_tag, R.color.cat_other, R.color.cat_other_soft);
    }
}
