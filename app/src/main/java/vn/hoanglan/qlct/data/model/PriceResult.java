package vn.hoanglan.qlct.data.model;

/** Giá một sản phẩm tại một cửa hàng — RPC search_prices / prices_for_items (F2.3). */
public class PriceResult {
    /** Chỉ có ở prices_for_items: món người dùng nhập. */
    public String item;
    public String storeId;
    public String storeName;
    public String address;
    public Double lat;
    public Double lng;
    public boolean isSample;
    public String productName;
    public long unitPrice;
    public String observedOn;
    public boolean isStale;
    /** 0 = tên bắt đầu bằng từ khoá, 1 = khớp ở giữa (chỉ có ở search_prices). */
    public Integer matchRank;
}
