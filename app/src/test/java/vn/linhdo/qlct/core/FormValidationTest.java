package vn.linhdo.qlct.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import vn.linhdo.qlct.ui.transaction.TransactionFormViewModelTestAccess;

/** REQUIREMENTS F1.1 AC2: số tiền ≤ 0 hoặc trống không lưu được. */
public class FormValidationTest {

    @Test
    public void rejectsMissingOrNonPositiveAmount() {
        assertEquals("Hãy nhập số tiền lớn hơn 0.", TransactionFormViewModelTestAccess.validate(null, "c1", "2026-11-24"));
        assertEquals("Hãy nhập số tiền lớn hơn 0.", TransactionFormViewModelTestAccess.validate(0L, "c1", "2026-11-24"));
    }

    @Test
    public void requiresCategoryAndDate() {
        assertEquals("Hãy chọn danh mục.", TransactionFormViewModelTestAccess.validate(1000L, null, "2026-11-24"));
        assertEquals("Hãy chọn ngày.", TransactionFormViewModelTestAccess.validate(1000L, "c1", null));
        assertNull(TransactionFormViewModelTestAccess.validate(1000L, "c1", "2026-11-24"));
    }
}
