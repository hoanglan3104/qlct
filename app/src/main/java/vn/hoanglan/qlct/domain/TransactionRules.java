package vn.hoanglan.qlct.domain;

/** Kiểm tra form giao dịch trước khi lưu (F1.1). */
public final class TransactionRules {
    private TransactionRules() {
    }

    /** Trả câu lỗi cho người dùng, hoặc null khi hợp lệ. */
    public static String validate(Long amount, String categoryId, String date) {
        if (amount == null || amount <= 0) return "Hãy nhập số tiền lớn hơn 0.";
        if (categoryId == null) return "Hãy chọn danh mục.";
        if (date == null) return "Hãy chọn ngày.";
        return null;
    }
}
