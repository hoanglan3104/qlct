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

    /** Tiêu đề một ngày kèm tổng chi trong ngày. */
    public static final class Day {
        final LocalDate date;
        long expense;

        Day(LocalDate date) {
            this.date = date;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Day && ((Day) o).date.equals(date) && ((Day) o).expense == expense;
        }

        @Override
        public int hashCode() {
            return Objects.hash(date, expense);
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
            out.add(t);
        }
        return out;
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
            ((DayHolder) holder).b.day.setText(DateUtils.dayHeader(d.date));
            ((DayHolder) holder).b.dayTotal.setText(d.expense > 0 ? "Chi " + Money.format(d.expense) : "");
        } else {
            Transaction t = (Transaction) item;
            ItemTransactionBinding b = ((RowHolder) holder).b;
            String cat = t.categoryName();
            b.avatar.setText(Ui.categoryGlyph(t.category));
            b.title.setText(t.title());
            StringBuilder sub = new StringBuilder(cat);
            String time = DateUtils.time(t.occurredAt);
            if (time != null) sub.append(" · ").append(time);
            if (showCreator) sub.append(" · ").append(t.creatorName());
            if (t.source != null && !"manual".equals(t.source)) sub.append(" · 📷");
            b.subtitle.setText(sub);
            Ui.amount(b.amount, t);
            b.getRoot().setOnClickListener(v -> onClick.open(t));
        }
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
