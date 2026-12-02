package vn.hoanglan.qlct.data.model;

import java.util.List;

/** Yêu cầu duyệt chi trong quỹ chung — bảng expense_requests (NEW-DESIGN-PLAN N4.1). */
public class ExpenseRequest {
    public static final String PENDING = "pending";
    public static final String APPROVED = "approved";
    public static final String REJECTED = "rejected";

    public String id;
    public String ledgerId;
    public String requestedBy;
    public long amount;
    public String categoryId;
    public String occurredOn;
    public String occurredAt;
    public String note;
    public String merchantName;
    public List<Item> items;
    public String attachmentId;
    public String status;
    public String reviewedBy;
    public String reviewedAt;
    public String reviewNote;
    public String transactionId;
    public String createdAt;

    /** Người gửi (embed profiles qua requested_by). */
    public Profile requester;
    /** Danh mục (embed). */
    public Category category;

    public static class Item {
        public String name;
        public double quantity = 1;
        public long unitPrice;
    }
}
