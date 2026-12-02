package vn.hoanglan.qlct.data.model;

/** Cửa hàng — bảng stores. */
public class Store {
    public String id;
    public String name;
    public String address;
    public Double lat;
    public Double lng;
    public boolean isSample;

    @Override
    public String toString() {
        return name;
    }
}
