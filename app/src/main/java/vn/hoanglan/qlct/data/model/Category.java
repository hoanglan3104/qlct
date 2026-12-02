package vn.hoanglan.qlct.data.model;

/** Danh mục — bảng categories. ledgerId null = danh mục mặc định (BR-7). */
public class Category {
    public String id;
    public String ledgerId;
    public String type;
    public String name;
    public String icon;
    public int sortOrder;

    public boolean isDefault() {
        return ledgerId == null;
    }

    @Override
    public String toString() {
        return name;
    }
}
