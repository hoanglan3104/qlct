package vn.linhdo.qlct.ui.transaction;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.databinding.ItemDayHeaderBinding;
import vn.linhdo.qlct.databinding.ItemTransactionBinding;
import vn.linhdo.qlct.ui.common.Ui;

/** Danh sách giao dịch nhóm theo ngày, mỗi ngày có tổng chi (F1.1 AC1). */
public class TransactionAdapter extends ListAdapter<Object, RecyclerView.ViewHolder> {
    private static final int DAY = 0;
    private static final int ROW = 1;

    public interface OnClick {
        void open(Transaction t);
    }

    /** Tiêu đề một ngày kèm tổng chi và tổng ròng (thu − chi) trong ngày. */
    public static final class Day {
        final LocalDate date;
        long expense;
        long net;

        Day(LocalDate date) {
            this.date = date;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Day && ((Day) o).date.equals(date) && ((Day) o).expense == expense && ((Day) o).net == net;
        }

        @Override
        public int hashCode() {
            return Objects.hash(date, expense, net);
        }
    }

    private final OnClick onClick;
    private boolean showCreator;

    public TransactionAdapter(OnClick onClick) {
        super(DIFF);
        this.onClick = onClick;
    }

    /** Trong quỹ chung, mỗi dòng ghi rõ ai tạo (F3.2 AC1). */
    public void setShowCreator(boolean show) {
        if (showCreator != show) {
            showCreator = show;
            notifyDataSetChanged();
        }
    }

    public static List<Object> group(List<Transaction> list) {
        List<Object> out = new ArrayList<>();
        Day day = null;
        for (Transaction t : list) {
            if (day == null || !day.date.toString().equals(t.occurredOn)) {
                day = new Day(LocalDate.parse(t.occurredOn));
                out.add(day);
            }
            if (Transaction.EXPENSE.equals(t.type)) day.expense += t.amount;
            day.net += t.isIncoming() ? t.amount : -t.amount;
            out.add(t);
        }
        return out;
    }

    /** Giao dịch ở vị trí trong ConcatAdapter (đã trừ phần đầu), null nếu là tiêu đề ngày. */
    public Transaction transactionAt(int position) {
        if (position < 0 || position >= getItemCount()) return null;
        Object o = getItem(position);
        return o instanceof Transaction ? (Transaction) o : null;
    }

    @Override
    public int getItemViewType(int position) {
        return getItem(position) instanceof Day ? DAY : ROW;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (viewType == DAY) return new DayHolder(ItemDayHeaderBinding.inflate(inf, parent, false));
        return new RowHolder(ItemTransactionBinding.inflate(inf, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = getItem(position);
        if (holder instanceof DayHolder) {
            Day d = (Day) item;
            ((DayHolder) holder).b.day.setText(dayTitle(d.date));
            ((DayHolder) holder).b.dayTotal.setText(d.net == 0 ? "" : Money.signed(Math.abs(d.net), d.net > 0));
        } else {
            Transaction t = (Transaction) item;
            ItemTransactionBinding b = ((RowHolder) holder).b;
            String cat = t.categoryName();
            Ui.categoryTile(b.icon, b.avatar, t.category);
            b.title.setText(t.title());
            // Thẻ nhóm ngày: bo góc dòng đầu / cuối, kẻ mảnh giữa các dòng.
            boolean first = position == 0 || getItem(position - 1) instanceof Day;
            boolean last = position == getItemCount() - 1 || getItem(position + 1) instanceof Day;
            b.rowFrame.setBackgroundResource(first && last ? R.drawable.bg_row_single
                    : first ? R.drawable.bg_row_top : last ? R.drawable.bg_row_bottom : R.drawable.bg_row_mid);
            Ui.visible(b.divider, !first);
            StringBuilder sub = new StringBuilder(cat);
            String time = DateUtils.time(t.occurredAt);
            if (time != null) sub.append(" · ").append(time);
            if (showCreator) sub.append(" · ").append(t.creatorName());
            b.subtitle.setText(sub);
            Ui.amount(b.amount, t);
            boolean scanned = t.source != null && !"manual".equals(t.source);
            Ui.visible(b.badge, scanned);
            if (scanned) b.badge.setText("✦ Từ ảnh");
            b.row.setOnClickListener(v -> onClick.open(t));
        }
    }

    /** "Hôm nay · Thứ ba 20/10", "Chủ nhật 18/10". */
    static String dayTitle(LocalDate date) {
        String day = DateUtils.weekday(date.getDayOfWeek()) + " " + String.format(java.util.Locale.ROOT, "%02d/%02d", date.getDayOfMonth(), date.getMonthValue());
        String relative = DateUtils.dayHeader(date);
        return relative.startsWith("Hôm") ? relative + " · " + day : day;
    }

    static final class DayHolder extends RecyclerView.ViewHolder {
        final ItemDayHeaderBinding b;

        DayHolder(ItemDayHeaderBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    static final class RowHolder extends RecyclerView.ViewHolder {
        final ItemTransactionBinding b;

        RowHolder(ItemTransactionBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    private static final DiffUtil.ItemCallback<Object> DIFF = new DiffUtil.ItemCallback<Object>() {
        @Override
        public boolean areItemsTheSame(@NonNull Object a, @NonNull Object b) {
            if (a instanceof Day && b instanceof Day) return ((Day) a).date.equals(((Day) b).date);
            if (a instanceof Transaction && b instanceof Transaction) return ((Transaction) a).id.equals(((Transaction) b).id);
            return false;
        }

        @Override
        public boolean areContentsTheSame(@NonNull Object a, @NonNull Object b) {
            if (a instanceof Day) return a.equals(b);
            Transaction x = (Transaction) a;
            Transaction y = (Transaction) b;
            return x.version == y.version && Objects.equals(x.updatedAt, y.updatedAt) && Objects.equals(x.categoryName(), y.categoryName());
        }
    };
}
