package vn.hoanglan.qlct.data.model;

/** Một dòng RPC weekly_rhythm (UI-UPGRADE-PLAN U4.2): kind = "day" (chi một ngày) hoặc "category" (7 ngày này / 7 ngày trước). */
public class RhythmRow {
    public String kind;
    public String day;
    public String categoryId;
    public String categoryName;
    public long amount;
    public Long prevAmount;
}
