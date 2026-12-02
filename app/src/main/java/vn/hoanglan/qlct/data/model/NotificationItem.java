package vn.hoanglan.qlct.data.model;

/** Thông báo — bảng notifications (DESIGN D9). */
public class NotificationItem {
    public String id;
    public String userId;
    public String ledgerId;
    public String kind;
    public String title;
    public String body;
    public com.google.gson.JsonObject payload;
    public String createdAt;
    public String readAt;

    public boolean isRead() {
        return readAt != null;
    }
}
