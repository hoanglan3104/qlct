package vn.hoanglan.qlct.nep.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.data.Transaction;
import vn.hoanglan.qlct.nep.util.Dates;
import vn.hoanglan.qlct.nep.util.Money;

/** Giao dịch đã xoá của sổ đang xem; chạm một dòng để khôi phục (F1.1 AC4, F3.4 AC2). */
public class DeletedSheet extends BottomSheetDialogFragment {

    public DeletedSheet() {
        super(R.layout.sheet_deleted);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        view.findViewById(R.id.deletedClose).setOnClickListener(v -> dismiss());
        load(view);
    }

    @Override
    public void onStart() {
        super.onStart();
        SheetUtil.expand(this);
    }

    private void load(View view) {
        TextView hint = view.findViewById(R.id.deletedHint);
        LinearLayout list = view.findViewById(R.id.deletedList);
        Repo.get(requireContext()).loadDeleted(items -> {
            if (!isAdded()) return;
            bind(items, hint, list);
        });
    }

    private void bind(List<Transaction> items, TextView hint, LinearLayout list) {
        list.removeAllViews();
        hint.setText(items.isEmpty() ? R.string.deleted_empty : R.string.deleted_hint);
        list.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < items.size(); i++) {
            Transaction t = items.get(i);
            View row = inflater.inflate(R.layout.item_transaction, list, false);
            Ui.bindTransactionRow(row, t);
            row.findViewById(R.id.txDivider).setVisibility(i == items.size() - 1 ? View.GONE : View.VISIBLE);
            row.findViewById(R.id.txRow).setOnClickListener(v -> confirmRestore(t));
            list.addView(row);
        }
    }

    private void confirmRestore(Transaction t) {
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle(R.string.deleted_restore_title)
                .setMessage(getString(R.string.deleted_restore_body_fmt, t.merchant, Money.format(t.amount) + " · " + Dates.full(t.date)))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.deleted_restore, (d, w) -> {
                    Repo.get(requireContext()).restoreTransaction(t.id);
                    SheetUtil.toast(this, getString(R.string.toast_restored));
                    dismiss();
                })
                .show();
    }
}
