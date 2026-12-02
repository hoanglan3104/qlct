package vn.hoanglan.qlct.nep.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.nep.data.CategoryInfo;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.data.Transaction;
import vn.hoanglan.qlct.nep.util.Money;

public final class Ui {
    private Ui() {
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static void tint(ImageView view, int colorRes) {
        ImageViewCompat.setImageTintList(view, ColorStateList.valueOf(
                ContextCompat.getColor(view.getContext(), colorRes)));
    }

    public static void backgroundTint(View view, int color) {
        view.setBackgroundTintList(ColorStateList.valueOf(color));
    }

    public static void bindTransactionRow(View row, Transaction transaction) {
        View iconTile = row.findViewById(R.id.txIconTile);
        ImageView icon = row.findViewById(R.id.txIcon);
        TextView name = row.findViewById(R.id.txName);
        TextView meta = row.findViewById(R.id.txMeta);
        TextView amount = row.findViewById(R.id.txAmount);

        Context context = row.getContext();
        CategoryInfo info = CategoryInfo.of(transaction);
        iconTile.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, info.softColorRes)));
        icon.setImageResource(info.iconRes);
        tint(icon, info.colorRes);

        name.setText(transaction.merchant);
        meta.setText(transaction.category + " · " + transaction.time);
        TextView excludedNote = row.findViewById(R.id.txExcludedNote);
        if (excludedNote != null) {
            Repo r = Repo.get(context);
            boolean isOtherSharedOutflow = transaction.isShared
                    && !transaction.isIncome()
                    && !r.isMyPersonalOrContribution(transaction);
            excludedNote.setVisibility(isOtherSharedOutflow ? View.VISIBLE : View.GONE);
        }
        TextView badge = row.findViewById(R.id.txBadge);
        if (badge != null) {
            if (transaction.isShared) {
                badge.setVisibility(View.VISIBLE);
                badge.setText(transaction.ledgerName != null ? "Quỹ · " + transaction.ledgerName : "Quỹ");
                badge.setBackgroundResource(R.drawable.bg_badge_gold_soft);
                badge.setTextColor(ContextCompat.getColor(context, R.color.gold));
            } else {
                badge.setVisibility(View.GONE);
            }
        }
        amount.setText((transaction.isIncome() ? "+" : "−") + Money.format(transaction.amount));
        amount.setTextColor(ContextCompat.getColor(context,
                transaction.isIncome() ? R.color.jade : R.color.ink));
        row.setContentDescription(context.getString(
                R.string.tx_row_description,
                transaction.merchant,
                transaction.isIncome() ? context.getString(R.string.type_income) : context.getString(R.string.type_expense),
                Money.format(transaction.amount),
                transaction.category));
    }

    public static void setFieldError(Context context, TextView errorView, View shell,
                                     TextView input, String message) {
        boolean hasError = message != null && !message.isEmpty();
        errorView.setText(hasError ? message : "");
        errorView.setVisibility(hasError ? View.VISIBLE : View.GONE);
        shell.setBackgroundResource(hasError ? R.drawable.bg_field_error : R.drawable.bg_field);
        if (input != null) {
            input.setContentDescription(hasError ? message : null);
        }
    }

    public static String formatPercent(Context context, int percent) {
        return context.getString(R.string.shared_goal_pct, percent);
    }

    public static Repo repo() {
        return Repo.get();
    }

    public static void setText(TextView view, CharSequence text) {
        view.setText(text);
    }

    /** Avatar tròn một chữ cái: chữ đầu của tên; ẩn khi không có tên. */
    public static void bindInitial(TextView view, String name) {
        if (view == null) return;
        if (name == null || name.trim().isEmpty()) {
            view.setVisibility(View.GONE);
            return;
        }
        view.setVisibility(View.VISIBLE);
        view.setText(name.trim().substring(0, 1).toUpperCase(java.util.Locale.forLanguageTag("vi")));
    }

    /** Nhãn xu hướng ngắn: "Tăng 12%", "Giảm 5%" hoặc "Ổn định" (chênh dưới 3%). */
    public static String trendLabel(Context context, long now, long before) {
        if (before <= 0) return now > 0 ? "Tăng mới" : context.getString(R.string.trend_flat);
        long pct = Math.round((now - before) * 100d / before);
        if (Math.abs(pct) < 3) return context.getString(R.string.trend_flat);
        if (pct > 200) {
            return "Tăng đột biến";
        } else if (pct > 100) {
            return "Tăng >100%";
        } else if (pct < -100) {
            return "Giảm 100%";
        }
        return context.getString(pct > 0 ? R.string.trend_up_fmt : R.string.trend_down_fmt, Math.abs(pct) + "%");
    }
}
