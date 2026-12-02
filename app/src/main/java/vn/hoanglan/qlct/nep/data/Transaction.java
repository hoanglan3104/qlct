package vn.hoanglan.qlct.nep.data;

import org.json.JSONException;
import org.json.JSONObject;

public final class Transaction {
    public final String id;
    public final String type;
    public final long amount;
    public final String merchant;
    public final String category;
    /** Icon danh mục trên server (restaurant, school…) để chọn hình / màu; null với dữ liệu nhập tay chưa lưu. */
    public final String icon;
    public final String date;
    public final String time;
    public final String note;
    public final String source;
    public final String ledgerId;
    public final String ledgerName;
    public final boolean isShared;
    public final String createdBy;

    public Transaction(String id, String type, long amount, String merchant, String category,
                       String date, String time, String note, String source) {
        this(id, type, amount, merchant, category, null, date, time, note, source, null, "Sổ cá nhân", false);
    }

    public Transaction(String id, String type, long amount, String merchant, String category, String icon,
                       String date, String time, String note, String source) {
        this(id, type, amount, merchant, category, icon, date, time, note, source, null, "Sổ cá nhân", false);
    }

    public Transaction(String id, String type, long amount, String merchant, String category, String icon,
                       String date, String time, String note, String source,
                       String ledgerId, String ledgerName, boolean isShared) {
        this(id, type, amount, merchant, category, icon, date, time, note, source, ledgerId, ledgerName, isShared, null);
    }

    public Transaction(String id, String type, long amount, String merchant, String category, String icon,
                       String date, String time, String note, String source,
                       String ledgerId, String ledgerName, boolean isShared, String createdBy) {
        this.id = id;
        this.icon = icon;
        this.type = type;
        this.amount = amount;
        this.merchant = merchant;
        this.category = category;
        this.date = date;
        this.time = time;
        this.note = note;
        this.source = source;
        this.ledgerId = ledgerId;
        this.ledgerName = ledgerName;
        this.isShared = isShared;
        this.createdBy = createdBy;
    }

    public boolean isIncome() {
        return "income".equals(type);
    }

    public boolean isExpense() {
        return "expense".equals(type) || "contribution".equals(type);
    }

    /** Đóng góp vào quỹ chung (không tính là thu hay chi của tháng). */
    public boolean isContribution() {
        return "contribution".equals(type);
    }

    public String sortKey() {
        return (date == null ? "" : date) + (time == null ? "" : time);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", id);
        json.put("type", type);
        json.put("amount", amount);
        json.put("merchant", merchant);
        json.put("category", category);
        json.put("icon", icon);
        json.put("date", date);
        json.put("time", time);
        json.put("note", note);
        json.put("source", source);
        return json;
    }

    public static Transaction fromJson(JSONObject json) {
        return new Transaction(
                json.optString("id"),
                json.optString("type", "expense"),
                json.optLong("amount"),
                json.optString("merchant"),
                json.optString("category"),
                json.optString("icon", null),
                json.optString("date"),
                json.optString("time"),
                json.optString("note"),
                json.optString("source", "Thủ công")
        );
    }
}
