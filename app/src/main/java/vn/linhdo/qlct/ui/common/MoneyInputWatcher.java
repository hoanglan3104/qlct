package vn.linhdo.qlct.ui.common;

import android.text.Editable;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.text.TextWatcher;
import android.widget.EditText;

import vn.linhdo.qlct.core.Money;

/** Ô nhập tiền tự chèn dấu chấm phân tách hàng nghìn khi gõ: "1500000" → "1.500.000". */
public class MoneyInputWatcher implements TextWatcher {
    private final EditText field;
    private boolean editing;

    public MoneyInputWatcher(EditText field) {
        this.field = field;
    }

    public static void attach(EditText field) {
        // inputType="number" tự lọc mất dấu chấm → cho phép thêm "." nhưng vẫn giữ bàn phím số.
        field.setKeyListener(DigitsKeyListener.getInstance("0123456789."));
        field.setRawInputType(InputType.TYPE_CLASS_NUMBER);
        field.addTextChangedListener(new MoneyInputWatcher(field));
    }

    public static Long value(EditText field) {
        return Money.parse(field.getText().toString());
    }

    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {}

    @Override
    public void afterTextChanged(Editable s) {
        if (editing) return;
        editing = true;
        Long v = Money.parse(s.toString());
        String formatted = v == null ? "" : Money.group(v);
        if (!formatted.equals(s.toString())) {
            s.replace(0, s.length(), formatted);
            field.setSelection(s.length());
        }
        editing = false;
    }
}
