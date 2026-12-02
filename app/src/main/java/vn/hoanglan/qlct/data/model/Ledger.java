package vn.hoanglan.qlct.data.model;

/** Sổ: sổ cá nhân hoặc quỹ chung (DESIGN D4) — bảng ledgers. */
public class Ledger {
    public String id;
    public String kind;
    public String name;
    public String description;
    public String createdBy;
    public String createdAt;
    /** Mục tiêu số dư quỹ mỗi tháng, null = chưa đặt (UI-UPGRADE-PLAN U5.1). */
    public Long monthlyGoal;
    /** Khoản chi của thành viên từ mức này trở lên cần chủ quỹ duyệt; null = tắt (NEW-DESIGN-PLAN N4.1). */
    public Long approvalThreshold;
    /** Chủ quỹ cho phép thành viên tạo mã mời (N4.2). */
    public boolean membersCanInvite;
    /** Vai trò của người đang đăng nhập: "owner" | "member". Không phải cột của bảng. */
    public transient String myRole;

    public boolean isShared() {
        return "shared".equals(kind);
    }

    public boolean isOwner() {
        return "owner".equals(myRole);
    }
}
