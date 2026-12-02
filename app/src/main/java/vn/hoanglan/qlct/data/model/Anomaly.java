package vn.hoanglan.qlct.data.model;

/** Giao dịch bất thường — RPC detect_anomalies (F4.4, F5.1b). */
public class Anomaly {
    public String transactionId;
    public String occurredOn;
    public String categoryId;
    public String categoryName;
    public long amount;
    public long median;
    public double ratio;
    public String reason;
    public String note;
    public String merchantName;
}
