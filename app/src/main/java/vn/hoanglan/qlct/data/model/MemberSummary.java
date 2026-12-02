package vn.hoanglan.qlct.data.model;

/** Thành viên quỹ kèm tổng theo kỳ — RPC member_summary (F3.2 AC2). */
public class MemberSummary {
    public String userId;
    public String displayName;
    public String role;
    public String joinedAt;
    public String leftAt;
    public long contribution;
    public long expense;
    public long income;

    public boolean isOwner() {
        return "owner".equals(role);
    }

    public boolean hasLeft() {
        return leftAt != null;
    }
}
