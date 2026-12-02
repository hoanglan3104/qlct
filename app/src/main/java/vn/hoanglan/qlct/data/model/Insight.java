package vn.hoanglan.qlct.data.model;

/** Nhận xét AI một tháng — bảng insights (F4.4). */
public class Insight {
    public String id;
    public String ledgerId;
    public String month;
    public String content;
    public String source;
    public String model;
    public String createdAt;
    public java.util.List<Suggestion> suggestions;
    public com.google.gson.JsonObject stats;

    /** Đề xuất chỉnh ngân sách (F2.2). */
    public static class Suggestion {
        public String categoryId;
        public String categoryName;
        public long suggestedBudget;
        public String reason;
    }
}
