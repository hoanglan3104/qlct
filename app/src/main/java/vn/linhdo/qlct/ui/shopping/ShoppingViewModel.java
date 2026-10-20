package vn.linhdo.qlct.ui.shopping;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.Event;
import vn.linhdo.qlct.data.model.PriceResult;
import vn.linhdo.qlct.data.repo.ShoppingRepository;
import vn.linhdo.qlct.domain.ShoppingOptimizer;

/** So sánh giá (F2.3) và chọn phương án mua sắm (F2.4, F2.5) — thuật toán chạy trên máy (DESIGN D7). */
@HiltViewModel
public class ShoppingViewModel extends ViewModel {
    /** Toạ độ mặc định khi không lấy được vị trí: công viên Cầu Giấy, giữa các cửa hàng mẫu. */
    public static final double DEFAULT_LAT = 21.0298;
    public static final double DEFAULT_LNG = 105.7948;

    private final ShoppingRepository shopping;
    private final AppExecutors executors;
    private final ShoppingOptimizer optimizer = new ShoppingOptimizer();

    private final MutableLiveData<List<PriceResult>> searchResults = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<String>> items = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<ShoppingOptimizer.Result> result = new MutableLiveData<>();
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private double originLat = DEFAULT_LAT;
    private double originLng = DEFAULT_LNG;
    private boolean usingDefaultLocation = true;

    @Inject
    public ShoppingViewModel(ShoppingRepository shopping, AppExecutors executors) {
        this.shopping = shopping;
        this.executors = executors;
    }

    public LiveData<List<PriceResult>> searchResults() { return searchResults; }
    public LiveData<List<String>> items() { return items; }
    public LiveData<ShoppingOptimizer.Result> result() { return result; }
    public LiveData<Boolean> busy() { return busy; }
    public LiveData<Event<String>> message() { return message; }

    public double originLat() { return originLat; }
    public double originLng() { return originLng; }
    public boolean usingDefaultLocation() { return usingDefaultLocation; }

    /** Cửa hàng có toạ độ — để chọn làm điểm xuất phát. */
    public void loadStores(java.util.function.Consumer<List<vn.linhdo.qlct.data.model.Store>> onLoaded) {
        executors.io(() -> {
            try {
                List<vn.linhdo.qlct.data.model.Store> all = shopping.stores();
                List<vn.linhdo.qlct.data.model.Store> located = new java.util.ArrayList<>();
                for (vn.linhdo.qlct.data.model.Store st : all) if (st.lat != null && st.lng != null) located.add(st);
                executors.main(() -> onLoaded.accept(located));
            } catch (vn.linhdo.qlct.core.ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    public void search(String query) {
        if (query == null || query.trim().length() < 2) {
            searchResults.setValue(new ArrayList<>());
            return;
        }
        executors.io(() -> {
            try {
                searchResults.postValue(shopping.search(query.trim()));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            }
        });
    }

    public void addItem(String item) {
        if (item == null || item.trim().isEmpty()) return;
        List<String> list = new ArrayList<>(items.getValue());
        if (list.size() >= 10) {
            message.setValue(new Event<>("Tối đa 10 món mỗi lần."));
            return;
        }
        if (!list.contains(item.trim().toLowerCase())) list.add(item.trim().toLowerCase());
        items.setValue(list);
    }

    public void removeItem(String item) {
        List<String> list = new ArrayList<>(items.getValue());
        list.remove(item);
        items.setValue(list);
    }

    public void setOrigin(Double lat, Double lng) {
        if (lat == null || lng == null) {
            originLat = DEFAULT_LAT;
            originLng = DEFAULT_LNG;
            usingDefaultLocation = true;
        } else {
            originLat = lat;
            originLng = lng;
            usingDefaultLocation = false;
        }
    }

    /** {@code valuePerMinute}: giá trị 1 phút đi lại khi so phương án (0 = chỉ tính tiền) — U4.5. */
    private volatile long lastValuePerMinute;

    public long valuePerMinute() {
        return lastValuePerMinute;
    }

    public void plan(Long costPerKm, long valuePerMinute) {
        List<String> list = items.getValue();
        if (list == null || list.isEmpty()) {
            message.setValue(new Event<>("Hãy thêm ít nhất một món cần mua."));
            return;
        }
        long perKm = costPerKm == null ? 2000 : costPerKm;
        busy.setValue(true);
        executors.io(() -> {
            try {
                List<PriceResult> prices = shopping.pricesForItems(list);
                List<ShoppingOptimizer.Offer> offers = new ArrayList<>();
                for (PriceResult p : prices) {
                    offers.add(new ShoppingOptimizer.Offer(p.item, p.storeId, p.storeName, p.lat, p.lng, p.productName, p.unitPrice));
                }
                lastValuePerMinute = valuePerMinute;
                result.postValue(optimizer.optimize(list, originLat, originLng, perKm, offers, valuePerMinute));
            } catch (ApiException e) {
                message.postValue(new Event<>(e.getMessage()));
            } finally {
                busy.postValue(false);
            }
        });
    }
}
