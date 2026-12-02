package vn.hoanglan.qlct.data.model;

/** Dòng hàng trên hóa đơn — bảng transaction_items. */
public class TransactionItem {
    public String id;
    public String transactionId;
    public String ledgerId;
    public String name;
    public double quantity = 1;
    public long unitPrice;

    public TransactionItem() {}

    public TransactionItem(String name, double quantity, long unitPrice) {
        this.name = name;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public long total() {
        return Math.round(quantity * unitPrice);
    }
}
