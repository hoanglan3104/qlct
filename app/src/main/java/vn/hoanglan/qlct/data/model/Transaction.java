package vn.hoanglan.qlct.data.model;

import java.util.List;

/** Giao dịch — bảng transactions. Số tiền luôn dương, chiều tiền theo {@link #type} (BR-1, BR-4). */
public class Transaction {
    public static final String EXPENSE = "expense";
    public static final String INCOME = "income";
    public static final String CONTRIBUTION = "contribution";

    public String id;
    public String ledgerId;
    public String type;
    public long amount;
    public String categoryId;
    public String occurredOn;
    public String occurredAt;
    public String note;
    public String merchantName;
    public String counterparty;
    public String accountLast4;
    public String storeId;
    public String source;
    public String createdBy;
    public String updatedBy;
    public String createdAt;
    public String updatedAt;
    public String deletedAt;
    public int version;

    // Các field dưới là dữ liệu nhúng khi đọc (PostgREST embedding). Khi ghi, repository tự dựng JSON chỉ
    // gồm cột ghi được, nên chúng không bao giờ bị gửi lên.
    /** select=*,category:categories(name,icon) */
    public Category category;
    /** select=...,creator:profiles!transactions_created_by_fkey(display_name) */
    public Profile creator;
    public Store store;
    public List<TransactionItem> items;

    public boolean isIncoming() {
        return !EXPENSE.equals(type);
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public String categoryName() {
        return category != null ? category.name : "";
    }

    public String creatorName() {
        return creator != null ? creator.displayName : "Người dùng đã xoá";
    }

    /** Dòng mô tả ngắn trong danh sách: ghi chú, rồi tới cửa hàng / người nhận, rồi tới danh mục. */
    public String title() {
        if (note != null && !note.isEmpty()) return note;
        if (merchantName != null && !merchantName.isEmpty()) return merchantName;
        if (counterparty != null && !counterparty.isEmpty()) return counterparty;
        return categoryName();
    }
}
