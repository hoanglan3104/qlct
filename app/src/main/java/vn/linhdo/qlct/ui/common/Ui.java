package vn.linhdo.qlct.ui.common;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.Transaction;

/** Tiện ích hiển thị dùng chung. */
public final class Ui {
    private Ui() {}

    public static void snack(View anchor, String message) {
        if (anchor != null && message != null) Snackbar.make(anchor, message, Snackbar.LENGTH_LONG).show();
    }

    public static void visible(View v, boolean visible) {
        v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    /** Số tiền có dấu và màu theo chiều tiền: chi màu chữ thường (đỏ chỉ để cảnh báo), thu xanh lá, đóng góp xanh dương. */
    public static void amount(TextView view, Transaction t) {
        view.setText(Money.signed(t.amount, t.isIncoming()));
        int color = Transaction.EXPENSE.equals(t.type) ? R.color.money_out
                : Transaction.CONTRIBUTION.equals(t.type) ? R.color.money_contribution : R.color.money_in;
        view.setTextColor(ContextCompat.getColor(view.getContext(), color));
    }

    public static void balance(TextView view, long balance) {
        view.setText(Money.format(balance));
        view.setTextColor(ContextCompat.getColor(view.getContext(), balance < 0 ? R.color.money_out : R.color.money_in));
    }

    public static void confirm(Context context, String title, String message, String positive, Runnable onConfirm) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Huỷ", null)
                .setPositiveButton(positive, (d, w) -> onConfirm.run())
                .show();
    }

    /** Gọi {@code onSubmit} khi bấm nút gửi trên bàn phím ảo hoặc phím Enter thật. */
    public static void onSubmit(android.widget.TextView field, Runnable onSubmit) {
        field.setOnEditorActionListener((v, actionId, event) -> {
            boolean imeAction = actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                    || actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                    || actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO;
            boolean enterKey = event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && event.getAction() == android.view.KeyEvent.ACTION_DOWN;
            if (imeAction || enterKey) {
                onSubmit.run();
                return true;
            }
            return false;
        });
    }

    /** Icon vector cho danh mục theo cột categories.icon (BR-7); 0 nếu danh mục tự tạo không có icon. */
    @androidx.annotation.DrawableRes
    public static int categoryIcon(vn.linhdo.qlct.data.model.Category c) {
        String icon = c == null || c.icon == null ? "" : c.icon;
        switch (icon) {
            case "restaurant": return R.drawable.ic_cat_restaurant;
            case "shopping_bag": return R.drawable.ic_cat_shopping_bag;
            case "directions_car": return R.drawable.ic_cat_directions_car;
            case "bolt": return R.drawable.ic_cat_bolt;
            case "home": return R.drawable.ic_cat_home;
            case "favorite": return R.drawable.ic_cat_favorite;
            case "school": return R.drawable.ic_cat_school;
            case "sports_esports": return R.drawable.ic_cat_sports_esports;
            case "redeem": return R.drawable.ic_cat_redeem;
            case "payments": return R.drawable.ic_cat_payments;
            case "emoji_events": return R.drawable.ic_cat_emoji_events;
            case "card_giftcard": return R.drawable.ic_cat_card_giftcard;
            case "savings": return R.drawable.ic_cat_savings;
            case "more_horiz": return R.drawable.ic_cat_more_horiz;
            default: return 0;
        }
    }

    /** Màu riêng của danh mục (docs/ui-redesign "Màu danh mục"). */
    @androidx.annotation.ColorRes
    public static int categoryColor(vn.linhdo.qlct.data.model.Category c) {
        String icon = c == null || c.icon == null ? "" : c.icon;
        switch (icon) {
            case "restaurant": return R.color.c_food;
            case "directions_car": return R.color.c_move;
            case "home": return R.color.c_home;
            case "shopping_bag": return R.color.c_shop;
            case "bolt": return R.color.c_life;
            case "favorite": return R.color.c_health;
            case "sports_esports": return R.color.c_fun;
            case "school": return R.color.c_study;
            case "redeem":
            case "card_giftcard": return R.color.c_gift;
            case "payments":
            case "emoji_events":
            case "savings": return R.color.c_income;
            default: return R.color.c_other;
        }
    }

    /** Ô icon danh mục: icon màu danh mục trên nền cùng màu 15%. Danh mục tự tạo → chữ cái đầu. */
    public static void categoryTile(android.widget.ImageView icon, TextView letter, vn.linhdo.qlct.data.model.Category c) {
        int color = ContextCompat.getColor(icon.getContext(), categoryColor(c));
        android.content.res.ColorStateList soft = android.content.res.ColorStateList.valueOf((color & 0x00FFFFFF) | 0x26000000);
        int res = categoryIcon(c);
        visible(icon, res != 0);
        if (letter != null) visible(letter, res == 0);
        if (res != 0) {
            icon.setImageResource(res);
            icon.setImageTintList(android.content.res.ColorStateList.valueOf(color));
            icon.setBackgroundTintList(soft);
        } else if (letter != null) {
            letter.setText(categoryGlyph(c));
            letter.setTextColor(color);
            letter.setBackgroundTintList(soft);
        }
    }

    /**
     * Biểu tượng chữ cho danh mục, theo cột categories.icon của danh mục mặc định (BR-7).
     * Danh mục người dùng tự tạo không có icon → chữ cái đầu.
     */
    public static String categoryGlyph(vn.linhdo.qlct.data.model.Category c) {
        if (c == null) return "?";
        String icon = c.icon == null ? "" : c.icon;
        switch (icon) {
            case "restaurant": return "🍜";
            case "shopping_bag": return "🛍️";
            case "directions_car": return "🛵";
            case "bolt": return "💡";
            case "home": return "🏠";
            case "favorite": return "💊";
            case "school": return "📚";
            case "sports_esports": return "🎮";
            case "redeem": return "🎁";
            case "payments": return "💰";
            case "emoji_events": return "🏆";
            case "card_giftcard": return "🧧";
            case "savings": return "🐷";
            case "more_horiz": return "•••";
            default:
                return c.name == null || c.name.isEmpty() ? "?" : c.name.substring(0, 1).toUpperCase();
        }
    }

    public static String typeLabel(String type) {
        switch (type) {
            case Transaction.INCOME:
                return "Khoản thu";
            case Transaction.CONTRIBUTION:
                return "Đóng góp";
            default:
                return "Khoản chi";
        }
    }
}
