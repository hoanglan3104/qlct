package vn.hoanglan.qlct.data.repo;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.PriceResult;
import vn.hoanglan.qlct.data.model.Store;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;

/** Cửa hàng, bảng giá và dữ liệu cho tối ưu lộ trình (F2.3–F2.5). */
@Singleton
public class ShoppingRepository {
    private final Supabase supabase;

    @Inject
    public ShoppingRepository(Supabase supabase) {
        this.supabase = supabase;
    }

    public List<PriceResult> search(String query) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_query", query);
        return supabase.rpcList("search_prices", args, PriceResult.class);
    }

    public List<PriceResult> pricesForItems(List<String> items) throws ApiException {
        JsonArray arr = new JsonArray();
        for (String i : items) arr.add(i);
        JsonObject args = new JsonObject();
        args.add("p_items", arr);
        return supabase.rpcList("prices_for_items", args, PriceResult.class);
    }

    /** Cửa hàng mẫu + cửa hàng người dùng tự thêm. */
    public List<Store> stores() throws ApiException {
        return supabase.select("stores", Query.of().select("id,name,address,lat,lng,is_sample").order("name.asc").limit(500), Store.class);
    }

    public Store createStore(String name, String address) throws ApiException {
        return createStore(name, address, null, null);
    }

    /** lat / lng null = cửa hàng không có toạ độ, chỉ dùng được cho so sánh giá, không vào lộ trình. */
    public Store createStore(String name, String address, Double lat, Double lng) throws ApiException {
        JsonObject row = new JsonObject();
        row.addProperty("name", name.trim());
        if (address != null && !address.trim().isEmpty()) row.addProperty("address", address.trim());
        if (lat != null && lng != null) {
            row.addProperty("lat", lat);
            row.addProperty("lng", lng);
        }
        return supabase.insert("stores", row, Store.class);
    }
}
