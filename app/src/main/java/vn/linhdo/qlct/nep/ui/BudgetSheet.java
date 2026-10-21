package vn.linhdo.qlct.nep.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.nep.data.Repo;
import vn.linhdo.qlct.nep.util.Money;

public class BudgetSheet extends BottomSheetDialogFragment {

    private EditText amount;
    private View shell;
    private TextView error;

    public BudgetSheet() {
        super(R.layout.sheet_budget);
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
        amount = view.findViewById(R.id.budgetAmount);
        shell = view.findViewById(R.id.budgetAmountShell);
        error = view.findViewById(R.id.budgetAmountError);

        amount.setText(String.valueOf(Repo.get(requireContext()).budget));
        amount.setSelection(amount.getText().length());
        view.findViewById(R.id.budgetClose).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.budgetSave).setOnClickListener(v -> save());
    }

    @Override
    public void onStart() {
        super.onStart();
        SheetUtil.expand(this);
    }

    private void save() {
        long value = Money.parseAmount(amount.getText().toString());
        if (value < 1_000_000L) {
            Ui.setFieldError(requireContext(), error, shell, amount, getString(R.string.budget_too_small));
            return;
        }
        if (value > 500_000_000L) {
            Ui.setFieldError(requireContext(), error, shell, amount, getString(R.string.budget_too_large));
            return;
        }
        Ui.setFieldError(requireContext(), error, shell, amount, "");
        Repo.get(requireContext()).setBudget(value);
        dismiss();
        SheetUtil.toast(this, getString(R.string.toast_budget_saved));
    }
}
