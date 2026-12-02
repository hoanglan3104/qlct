package vn.hoanglan.qlct.nep.ui;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.nep.data.CategoryInfo;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.data.Transaction;
import vn.hoanglan.qlct.nep.util.Dates;
import vn.hoanglan.qlct.nep.util.Money;

public class TransactionDetailSheet extends BottomSheetDialogFragment {

    private static final String ARG_ID = "id";
    private final Handler handler = new Handler(Looper.getMainLooper());

    private String transactionId;
    private Transaction transaction;
    private MaterialButton deleteButton;
    private boolean armed;

    public TransactionDetailSheet() {
        super(R.layout.sheet_transaction_detail);
    }

    public static TransactionDetailSheet newInstance(String id) {
        TransactionDetailSheet sheet = new TransactionDetailSheet();
        Bundle args = new Bundle();
        args.putString(ARG_ID, id);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return super.onCreateView(inflater, container, savedInstanceState);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        transactionId = getArguments() == null ? null : getArguments().getString(ARG_ID);
        Repo repo = Repo.get(requireContext());
        transaction = transactionId == null ? null : repo.find(transactionId);
        if (transaction == null) {
            dismiss();
            return;
        }

        CategoryInfo info = CategoryInfo.of(transaction);
        View iconTile = view.findViewById(R.id.detailIconTile);
        ImageView icon = view.findViewById(R.id.detailIcon);
        TextView amount = view.findViewById(R.id.detailAmount);

        iconTile.setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), info.softColorRes)));
        icon.setImageResource(info.iconRes);
        icon.setColorFilter(ContextCompat.getColor(requireContext(), info.colorRes));
        ((TextView) view.findViewById(R.id.detailMerchant)).setText(transaction.merchant);
        boolean incoming = transaction.isIncome();
        amount.setText((incoming ? "+" : "−") + Money.format(transaction.amount));
        amount.setTextColor(ContextCompat.getColor(requireContext(), incoming ? R.color.jade : R.color.ink));

        ((TextView) view.findViewById(R.id.detailTypeValue)).setText(
                transaction.isContribution() ? R.string.type_contribution
                        : transaction.isIncome() ? R.string.type_income : R.string.type_expense);
        ((TextView) view.findViewById(R.id.detailCategoryValue)).setText(transaction.category);
        ((TextView) view.findViewById(R.id.detailDateValue)).setText(
                getString(R.string.detail_date_value, Dates.full(transaction.date), transaction.time));
        ((TextView) view.findViewById(R.id.detailSourceValue)).setText(
                transaction.source == null || transaction.source.isEmpty()
                        ? getString(R.string.source_manual) : transaction.source);
        ((TextView) view.findViewById(R.id.detailNote)).setText(
                transaction.note == null || transaction.note.isEmpty()
                        ? getString(R.string.detail_no_note) : transaction.note);

        View locationRow = view.findViewById(R.id.detailLocationRow);
        TextView locationValue = view.findViewById(R.id.detailLocationValue);
        View itemsSection = view.findViewById(R.id.detailItemsSection);
        TextView itemsHeader = view.findViewById(R.id.detailItemsHeader);
        TextView itemsSubtotal = view.findViewById(R.id.detailItemsSubtotal);
        android.widget.LinearLayout itemsContainer = view.findViewById(R.id.detailItemsContainer);

        // Hiển thị địa điểm nếu có trong note
        if (transaction.note != null && transaction.note.contains("📍")) {
            int idx = transaction.note.indexOf("📍");
            String loc = transaction.note.substring(idx + 1).trim();
            int nl = loc.indexOf('\n');
            if (nl >= 0) loc = loc.substring(0, nl).trim();
            if (!loc.isEmpty() && locationRow != null && locationValue != null) {
                locationRow.setVisibility(View.VISIBLE);
                locationValue.setText(loc);
            }
        }

        // Tải chi tiết sản phẩm thành phần và cửa hàng từ server / database
        repo.getTransactionDetail(transactionId, fullTx -> {
            if (!isAdded() || fullTx == null) return;
            if (fullTx.store != null && locationRow != null && locationValue != null) {
                locationRow.setVisibility(View.VISIBLE);
                String displayLoc = fullTx.store.name;
                if (fullTx.store.address != null && !fullTx.store.address.isEmpty()) {
                    displayLoc += " · " + fullTx.store.address;
                }
                locationValue.setText(displayLoc);
            }
            if (fullTx.items != null && !fullTx.items.isEmpty() && itemsSection != null && itemsContainer != null) {
                itemsSection.setVisibility(View.VISIBLE);
                if (itemsHeader != null) {
                    itemsHeader.setText("Sản phẩm thành phần (" + fullTx.items.size() + " món)");
                }
                long sum = 0;
                itemsContainer.removeAllViews();
                LayoutInflater inflater = LayoutInflater.from(requireContext());
                for (int i = 0; i < fullTx.items.size(); i++) {
                    vn.hoanglan.qlct.data.model.TransactionItem it = fullTx.items.get(i);
                    View row = inflater.inflate(R.layout.item_scanned_product, itemsContainer, false);
                    TextView idxView = row.findViewById(R.id.itemProductIndex);
                    android.widget.EditText nameView = row.findViewById(R.id.itemProductName);
                    android.widget.EditText qtyView = row.findViewById(R.id.itemProductQty);
                    android.widget.EditText priceView = row.findViewById(R.id.itemProductUnitPrice);
                    TextView totalView = row.findViewById(R.id.itemProductTotal);
                    View delBtn = row.findViewById(R.id.itemProductDelete);

                    if (idxView != null) idxView.setText(String.valueOf(i + 1));
                    if (nameView != null) {
                        nameView.setText(it.name);
                        nameView.setFocusable(false);
                        nameView.setClickable(false);
                    }
                    if (qtyView != null) {
                        qtyView.setText(it.quantity == (long) it.quantity ? String.valueOf((long) it.quantity) : String.valueOf(it.quantity));
                        qtyView.setFocusable(false);
                        qtyView.setClickable(false);
                    }
                    if (priceView != null) {
                        priceView.setText(Money.format(it.unitPrice));
                        priceView.setFocusable(false);
                        priceView.setClickable(false);
                    }
                    long itemTot = Math.round(it.quantity * it.unitPrice);
                    if (totalView != null) totalView.setText(Money.format(itemTot));
                    if (delBtn != null) delBtn.setVisibility(View.GONE);

                    sum += itemTot;
                    itemsContainer.addView(row);
                }
                if (itemsSubtotal != null) {
                    itemsSubtotal.setText(Money.format(sum));
                }
            }
        });

        bindHistory(view.findViewById(R.id.detailNote), repo);
        view.findViewById(R.id.detailClose).setOnClickListener(v -> dismiss());
        View detailEdit = view.findViewById(R.id.detailEdit);
        if (detailEdit != null) detailEdit.setOnClickListener(v -> openEdit());
        View editTx = view.findViewById(R.id.editTx);
        if (editTx != null) editTx.setOnClickListener(v -> openEdit());
        deleteButton = view.findViewById(R.id.deleteTx);
        deleteButton.setOnClickListener(v -> deleteTransaction());
    }

    private void openEdit() {
        if (transactionId == null) return;
        EditTransactionSheet.newInstance(transactionId).show(getParentFragmentManager(), "edit-transaction");
        dismiss();
    }

    @Override
    public void onStart() {
        super.onStart();
        SheetUtil.expand(this);
    }

    @Override
    public void onDestroyView() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroyView();
    }

    private void deleteTransaction() {
        if (!armed) {
            armed = true;
            deleteButton.setText(R.string.delete_confirm);
            handler.postDelayed(() -> {
                if (deleteButton != null) {
                    armed = false;
                    deleteButton.setText(R.string.delete_transaction);
                }
            }, 4000);
            return;
        }
        Repo repo = Repo.get(requireContext());
        String id = transactionId;
        repo.deleteTransaction(id);
        // Xoá mềm: cho Hoàn tác ngay trên toast (F1.1 AC4).
        if (getActivity() instanceof vn.hoanglan.qlct.nep.MainActivity) {
            vn.hoanglan.qlct.nep.MainActivity main = (vn.hoanglan.qlct.nep.MainActivity) getActivity();
            main.showToast(getString(R.string.toast_deleted), getString(R.string.action_undo), () -> {
                repo.restoreTransaction(id);
                main.showToast(getString(R.string.toast_restored));
            });
        }
        dismiss();
    }

    /** Lịch sử sửa (F3.4): thêm một khối chữ ngay dưới ghi chú, tải sau khi mở sheet. */
    private void bindHistory(View anchor, Repo repo) {
        if (!(anchor.getParent() instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup parent = (android.view.ViewGroup) anchor.getParent();
        TextView history = new TextView(requireContext());
        history.setTextAppearance(R.style.TextAppearance_Nep_Footnote);
        history.setLineSpacing(0, 1.3f);
        history.setPadding(0, Ui.dp(requireContext(), 12), 0, 0);
        parent.addView(history, parent.indexOfChild(anchor) + 1);
        repo.history(transactionId, rows -> {
            if (!isAdded() || rows.isEmpty()) return;
            StringBuilder sb = new StringBuilder(getString(R.string.history_title));
            for (vn.hoanglan.qlct.data.model.Revision r : rows) {
                int action = "insert".equals(r.action) ? R.string.history_created
                        : "delete".equals(r.action) ? R.string.history_deleted
                        : "restore".equals(r.action) ? R.string.history_restored : R.string.history_updated;
                sb.append('\n').append(getString(R.string.history_line_fmt,
                        vn.hoanglan.qlct.core.DateUtils.displayDateTime(r.changedAt),
                        r.changedByName == null ? "" : r.changedByName, getString(action)));
            }
            history.setText(sb.toString());
        });
    }
}
