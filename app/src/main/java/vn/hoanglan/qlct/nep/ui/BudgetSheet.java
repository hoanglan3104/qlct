package vn.hoanglan.qlct.nep.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.util.Money;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class BudgetSheet extends BottomSheetDialogFragment {

    private EditText amount;
    private View shell;
    private TextView error;
    private Spinner monthSpinner;
    private CheckBox applyAllCheck;

    private static class MonthOption {
        final int year;
        final int month;
        final String label;

        MonthOption(int year, int month, String label) {
            this.year = year;
            this.month = month;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final List<MonthOption> options = new ArrayList<>();
    private int selectedYear;
    private int selectedMonth;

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
        monthSpinner = view.findViewById(R.id.budgetMonthSpinner);
        applyAllCheck = view.findViewById(R.id.budgetApplyAllCheck);

        Repo repo = Repo.get(requireContext());
        LocalDate today = LocalDate.now();
        selectedYear = today.getYear();
        selectedMonth = today.getMonthValue();

        options.clear();
        // Thêm 3 tháng tới
        for (int i = 3; i >= 1; i--) {
            LocalDate future = today.plusMonths(i);
            options.add(new MonthOption(future.getYear(), future.getMonthValue(),
                    "Tháng " + future.getMonthValue() + "/" + future.getYear()));
        }
        // Tháng này
        int defaultIndex = options.size();
        options.add(new MonthOption(today.getYear(), today.getMonthValue(),
                "Tháng " + today.getMonthValue() + "/" + today.getYear() + " (Tháng này)"));
        // 6 tháng trước
        for (int i = 1; i <= 6; i++) {
            LocalDate past = today.minusMonths(i);
            options.add(new MonthOption(past.getYear(), past.getMonthValue(),
                    "Tháng " + past.getMonthValue() + "/" + past.getYear()));
        }

        ArrayAdapter<MonthOption> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, options);
        monthSpinner.setAdapter(adapter);
        monthSpinner.setSelection(defaultIndex);

        monthSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                MonthOption opt = options.get(position);
                selectedYear = opt.year;
                selectedMonth = opt.month;
                long b = repo.getBudgetForMonth(selectedYear, selectedMonth);
                amount.setText(String.valueOf(b));
                amount.setSelection(amount.getText().length());
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        long initialBudget = repo.getBudgetForMonth(selectedYear, selectedMonth);
        amount.setText(String.valueOf(initialBudget));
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
        boolean applyAll = applyAllCheck != null && applyAllCheck.isChecked();
        Repo.get(requireContext()).setBudgetForMonth(selectedYear, selectedMonth, value, applyAll);
        dismiss();
        SheetUtil.toast(this, "Đã lưu ngân sách Tháng " + selectedMonth + "/" + selectedYear + " thành công!");
    }
}
