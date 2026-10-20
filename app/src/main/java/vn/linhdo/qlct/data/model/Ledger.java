package vn.linhdo.qlct.data.model;

/** Sổ: sổ cá nhân hoặc quỹ chung (DESIGN D4) — bảng ledgers. */
public class Ledger {
    public String id;
    public String kind;
    public String name;
    public String description;
    public String createdBy;
    public String createdAt;
    /** Vai trò của người đang đăng nhập: "owner" | "member". Không phải cột của bảng. */
    public transient String myRole;

    public boolean isShared() {
        return "shared".equals(kind);
    }

    public boolean isOwner() {
        return "owner".equals(myRole);
    }
}
