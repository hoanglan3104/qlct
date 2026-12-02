package vn.hoanglan.qlct.data.model;

/** Ảnh đính kèm — bảng attachments. storagePath = "<ledger_id>/<id>.jpg". */
public class Attachment {
    public String id;
    public String ledgerId;
    public String transactionId;
    public String kind;
    public String storagePath;
    public String createdBy;
    public String createdAt;
}
