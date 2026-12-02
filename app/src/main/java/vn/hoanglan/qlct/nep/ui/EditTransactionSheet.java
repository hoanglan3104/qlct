package vn.hoanglan.qlct.nep.ui;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.nep.MainActivity;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.data.Transaction;
import vn.hoanglan.qlct.nep.util.Dates;
import vn.hoanglan.qlct.nep.util.Money;

public class EditTransactionSheet extends BottomSheetDialogFragment {

    private static final String ARG_TX_ID = "tx_id";

    private String transactionId;
    private Transaction originalTx;

    private TextView typeExpense;
    private TextView typeIncome;
    private String selectedType = "expense";

    private EditText amountInput;
    private TextView amountError;
    private EditText nameInput;
    private TextView nameError;
    private Spinner categorySpinner;
    private TextView dateText;
    private String selectedDateIso;
    private EditText noteInput;
    private MaterialButton saveBtn;
    private MaterialButton deleteBtn;

    public EditTransactionSheet() {
        super(R.layout.sheet_edit_transaction);
    }

    public static EditTransactionSheet newInstance(String transactionId) {
        EditTransactionSheet sheet = new EditTransactionSheet();
        Bundle args = new Bundle();
        args.putString(ARG_TX_ID, transactionId);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getArguments() != null) {
            transactionId = getArguments().getString(ARG_TX_ID);
        }
        Repo repo = Repo.get(requireContext());
        originalTx = transactionId != null ? repo.find(transactionId) : null;
        if (originalTx == null) {
            dismiss();
            return;
        }

        ImageButton closeBtn = view.findViewById(R.id.editClose);
        if (closeBtn != null) closeBtn.setOnClickListener(v -> dismiss());

        typeExpense = view.findViewById(R.id.editTypeExpense);
        typeIncome = view.findViewById(R.id.editTypeIncome);
        amountInput = view.findViewById(R.id.editAmount);
        amountError = view.findViewById(R.id.editAmountError);
        nameInput = view.findViewById(R.id.editName);
        nameError = view.findViewById(R.id.editNameError);
        categorySpinner = view.findViewById(R.id.editCategory);
        dateText = view.findViewById(R.id.editDate);
        noteInput = view.findViewById(R.id.editNote);
        saveBtn = view.findViewById(R.id.editSave);
        deleteBtn = view.findViewById(R.id.editDelete);

        selectedType = originalTx.isContribution() ? "contribution"
                : (originalTx.isIncome() ? "income" : "expense");
        selectedDateIso = originalTx.date != null ? originalTx.date : Dates.today();

        amountInput.setText(String.valueOf(originalTx.amount));
        nameInput.setText(originalTx.merchant != null ? originalTx.merchant : "");
        noteInput.setText(originalTx.note != null ? originalTx.note : "");

        if ("contribution".equals(selectedType)) {
            if (typeExpense.getParent() instanceof View) {
                ((View) typeExpense.getParent()).setVisibility(View.GONE);
            }
            categorySpinner.setEnabled(false);
        } else {
            updateTypeTabs();
        }
        updateCategorySpinner();
        updateDateDisplay();

        typeExpense.setOnClickListener(v -> {
            selectedType = "expense";
            updateTypeTabs();
            updateCategorySpinner();
        });

        typeIncome.setOnClickListener(v -> {
            selectedType = "income";
            updateTypeTabs();
            updateCategorySpinner();
        });

        dateText.setOnClickListener(v -> showDatePicker());

        saveBtn.setOnClickListener(v -> saveChanges());
        deleteBtn.setOnClickListener(v -> confirmDelete());
    }

    private void updateTypeTabs() {
        boolean isExpense = "expense".equals(selectedType);
        typeExpense.setBackgroundResource(isExpense ? R.drawable.bg_tab_switch_selected : 0);
        typeExpense.setTextColor(ContextCompat.getColor(requireContext(), isExpense ? R.color.ink : R.color.muted));

        typeIncome.setBackgroundResource(!isExpense ? R.drawable.bg_tab_switch_selected : 0);
        typeIncome.setTextColor(ContextCompat.getColor(requireContext(), !isExpense ? R.color.ink : R.color.muted));
    }

    private void updateCategorySpinner() {
        Repo repo = Repo.get(requireContext());
        List<String> categories;
        if ("contribution".equals(selectedType)) {
            categories = new ArrayList<>();
            categories.add(originalTx.category != null && !originalTx.category.isEmpty() ? originalTx.category : "Đóng góp quỹ");
        } else {
            categories = "income".equals(selectedType)
                    ? repo.incomeCategories()
                    : repo.expenseCategories();
            if (categories == null || categories.isEmpty()) {
                categories = new ArrayList<>();
                categories.add("Sinh hoạt");
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, categories);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categorySpinner.setAdapter(adapter);

        if (originalTx.category != null) {
            int pos = categories.indexOf(originalTx.category);
            if (pos >= 0) {
                categorySpinner.setSelection(pos);
            }
        }
    }

    private void updateDateDisplay() {
        dateText.setText(Dates.full(selectedDateIso));
    }

    private void showDatePicker() {
        LocalDate current = LocalDate.parse(selectedDateIso);
        new DatePickerDialog(requireContext(), (view, year, month, dayOfMonth) -> {
            selectedDateIso = Dates.toIso(dayOfMonth, month + 1, year);
            updateDateDisplay();
        }, current.getYear(), current.getMonthValue() - 1, current.getDayOfMonth()).show();
    }

    private void saveChanges() {
        amountError.setVisibility(View.GONE);
        nameError.setVisibility(View.GONE);

        String amountRaw = amountInput.getText().toString().trim();
        long amount = Money.parseAmount(amountRaw);
        if (amount <= 0) {
            amountError.setText("Vui lòng nhập số tiền hợp lệ lớn hơn 0.");
            amountError.setVisibility(View.VISIBLE);
            return;
        }

        String merchant = nameInput.getText().toString().trim();
        if (merchant.isEmpty()) {
            if ("expense".equals(selectedType)) {
                nameError.setText("Vui lòng nhập tên giao dịch.");
                nameError.setVisibility(View.VISIBLE);
                return;
            } else if ("contribution".equals(selectedType)) {
                merchant = "Đóng góp quỹ";
            } else {
                merchant = "Khoản thu nhập";
            }
        }

        String catName = categorySpinner.getSelectedItem() != null
                ? categorySpinner.getSelectedItem().toString()
                : "Sinh hoạt";

        String note = noteInput.getText().toString().trim();

        Repo repo = Repo.get(requireContext());
        Transaction updated = new Transaction(
                originalTx.id,
                selectedType,
                amount,
                merchant,
                catName,
                originalTx.icon,
                selectedDateIso,
                originalTx.time != null ? originalTx.time : Dates.nowTime(),
                note,
                originalTx.source != null ? originalTx.source : "Thủ công",
                originalTx.ledgerId,
                originalTx.ledgerName,
                originalTx.isShared
        );

        repo.updateTransaction(updated);
        dismiss();

        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).showToast("Đã cập nhật giao dịch");
        }
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle("Xóa giao dịch")
                .setMessage("Bạn có chắc chắn muốn xóa giao dịch \"" + originalTx.merchant + "\" (" + Money.format(originalTx.amount) + ")?")
                .setPositiveButton("Xóa", (dialog, which) -> {
                    Repo repo = Repo.get(requireContext());
                    String id = originalTx.id;
                    repo.deleteTransaction(id);
                    dismiss();
                    if (getActivity() instanceof MainActivity) {
                        MainActivity main = (MainActivity) getActivity();
                        main.showToast(getString(R.string.toast_deleted), getString(R.string.action_undo), () -> {
                            repo.restoreTransaction(id);
                            main.showToast(getString(R.string.toast_restored));
                        });
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }
}

