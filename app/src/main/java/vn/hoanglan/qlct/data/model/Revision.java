package vn.hoanglan.qlct.data.model;

/** Một lần sửa / xoá / khôi phục giao dịch — RPC transaction_history (F3.4 AC2). */
public class Revision {
    public long id;
    public String action;
    public com.google.gson.JsonObject oldRow;
    public com.google.gson.JsonObject newRow;
    public String changedBy;
    public String changedByName;
    public String changedAt;
}
