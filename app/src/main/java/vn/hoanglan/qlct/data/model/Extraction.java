package vn.hoanglan.qlct.data.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Phản hồi của Edge Function extract-receipt (DESIGN 5.3). Field camelCase đúng như contract,
 * đọc bằng Gson thường (không dùng quy tắc snake_case của REST).
 */
public class Extraction {
    public String extractionId;
    public String kind;
    public Draft draft;
    public List<String> lowConfidence = new ArrayList<>();
    public String categorySource;
    public Integer latencyMs;

    public boolean isLowConfidence(String field) {
        return lowConfidence != null && lowConfidence.contains(field);
    }

    /** Các trường AI đọc từ ảnh; mỗi trường AI chưa chắc làm giảm mức tin cậy hiển thị (UI-UPGRADE-PLAN U2.5). */
    public static final String[] READ_FIELDS = {"amount", "occurredOn", "occurredAt", "merchantName", "counterparty", "note", "items", "suggestedCategoryId"};

    public int confidencePercent() {
        int low = 0;
        for (String f : READ_FIELDS) if (isLowConfidence(f)) low++;
        return Math.round(100f * (READ_FIELDS.length - low) / READ_FIELDS.length);
    }

    /** Bản nháp giao dịch — chưa lưu cho tới khi người dùng xác nhận (BR-3). */
    public static class Draft {
        public String type; // "expense" | "income"
        public Long amount;
        public String occurredOn;
        public String occurredAt;
        public String merchantName;
        public String address;
        public String counterparty;
        public String accountLast4;
        public String note;
        public String suggestedCategoryId;
        public List<Item> items = new ArrayList<>();
    }

    public static class Item {
        public String name;
        public double quantity;
        public long unitPrice;
    }
}
