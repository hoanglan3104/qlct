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

    /** Số tiền có dấu và màu theo chiều tiền: chi đỏ, thu xanh lá, đóng góp xanh dương. */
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

    /**
     * Biểu tượng cho danh mục, theo cột categories.icon của danh mục mặc định (BR-7).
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
