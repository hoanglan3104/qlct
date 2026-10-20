package vn.linhdo.qlct.ui.transaction;

/** Cho test ở package khác gọi hàm kiểm tra form (package-private). */
public final class TransactionFormViewModelTestAccess {
    private TransactionFormViewModelTestAccess() {}

    public static String validate(Long amount, String categoryId, String date) {
        TransactionFormViewModel.Form f = new TransactionFormViewModel.Form();
        f.amount = amount;
        f.categoryId = categoryId;
        f.date = date;
        return TransactionFormViewModel.validate(f);
    }
}
