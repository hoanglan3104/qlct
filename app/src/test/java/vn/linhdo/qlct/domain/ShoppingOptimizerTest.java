package vn.linhdo.qlct.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import vn.linhdo.qlct.domain.ShoppingOptimizer.Offer;
import vn.linhdo.qlct.domain.ShoppingOptimizer.Plan;
import vn.linhdo.qlct.domain.ShoppingOptimizer.Result;
import vn.linhdo.qlct.domain.ShoppingOptimizer.SortBy;

/** PLAN P8.4: một cửa hàng bán đủ, phải kết hợp, có món không ai bán. */
public class ShoppingOptimizerTest {
    private static final double O_LAT = 21.0368;
    private static final double O_LNG = 105.7826;
    private final ShoppingOptimizer optimizer = new ShoppingOptimizer();

    private static Offer offer(String item, String store, double lat, double lng, long price) {
        return new Offer(item, store, "Cửa hàng " + store, lat, lng, item, price);
    }

    @Test
    public void picksSingleStoreWhenItIsCheapestOverall() {
        // A ở ngay điểm xuất phát, bán đủ và rẻ hơn. B xa và đắt hơn.
        List<Offer> offers = Arrays.asList(
                offer("sữa", "A", O_LAT, O_LNG, 30000), offer("trứng", "A", O_LAT, O_LNG, 35000),
                offer("sữa", "B", 21.05, 105.80, 31000), offer("trứng", "B", 21.05, 105.80, 36000));
        Result r = optimizer.optimize(Arrays.asList("sữa", "trứng"), O_LAT, O_LNG, 2000, offers, SortBy.COST);
        Plan best = r.plans.get(0);
        assertEquals(1, best.stops.size());
        assertEquals("A", best.stops.get(0).storeId);
        assertEquals(65000, best.goodsCost);
        assertEquals(best, r.bestSingleStore);
        assertEquals(0, r.savingsVsSingleStore());
    }

    @Test
    public void combinesStoresWhenSavingsBeatTravelCost() {
        // Hai cửa hàng sát nhau, mỗi nơi rẻ hẳn một món → mua tách ra có lợi hơn.
        List<Offer> offers = Arrays.asList(
                offer("gạo", "A", 21.040, 105.783, 150000), offer("dầu", "A", 21.040, 105.783, 60000),
                offer("gạo", "B", 21.041, 105.784, 190000), offer("dầu", "B", 21.041, 105.784, 40000));
        Result r = optimizer.optimize(Arrays.asList("gạo", "dầu"), O_LAT, O_LNG, 2000, offers, SortBy.COST);
        Plan best = r.plans.get(0);
        assertEquals(2, best.stops.size());
        assertEquals(190000, best.goodsCost);
        assertNotNull(r.bestSingleStore);
        assertTrue("phải có phương án một cửa hàng để so (F2.5 AC1)", r.plans.contains(r.bestSingleStore));
        assertTrue(r.savingsVsSingleStore() > 0);
        assertTrue(best.totalCost() < r.bestSingleStore.totalCost());
    }

    @Test
    public void farStoreNotWorthItForSmallSaving() {
        // B rẻ hơn 1.000 đ nhưng xa ~5 km → đi thêm tốn hơn khoản tiết kiệm.
        List<Offer> offers = Arrays.asList(
                offer("sữa", "A", 21.037, 105.783, 32000), offer("trứng", "A", 21.037, 105.783, 35000),
                offer("trứng", "B", 21.080, 105.783, 34000));
        Result r = optimizer.optimize(Arrays.asList("sữa", "trứng"), O_LAT, O_LNG, 2000, offers, SortBy.COST);
        assertEquals(1, r.plans.get(0).stops.size());
    }

    @Test
    public void reportsItemsNobodySells() {
        List<Offer> offers = Arrays.asList(offer("sữa", "A", 21.037, 105.783, 32000));
        Result r = optimizer.optimize(Arrays.asList("sữa", "rau má"), O_LAT, O_LNG, 2000, offers, SortBy.COST);
        assertEquals(Arrays.asList("rau má"), r.unavailableItems);
        assertEquals(Arrays.asList("rau má"), r.plans.get(0).missingItems);
        assertEquals(32000, r.plans.get(0).goodsCost);
    }

    @Test
    public void noSingleStoreWhenNoneSellsEverything() {
        List<Offer> offers = Arrays.asList(offer("a", "A", 21.037, 105.783, 1000), offer("b", "B", 21.038, 105.784, 1000));
        Result r = optimizer.optimize(Arrays.asList("a", "b"), O_LAT, O_LNG, 2000, offers, SortBy.COST);
        assertNull(r.bestSingleStore);
        assertEquals(2, r.plans.get(0).stops.size());
        assertTrue(r.plans.get(0).missingItems.isEmpty());
    }

    @Test
    public void sortByTimePrefersFewerStops() {
        List<Offer> offers = Arrays.asList(
                offer("gạo", "A", 21.040, 105.783, 150000), offer("dầu", "A", 21.040, 105.783, 60000),
                offer("gạo", "B", 21.041, 105.784, 190000), offer("dầu", "B", 21.041, 105.784, 40000));
        Result r = optimizer.optimize(Arrays.asList("gạo", "dầu"), O_LAT, O_LNG, 2000, offers, SortBy.TIME);
        assertEquals(1, r.plans.get(0).stops.size());
        assertTrue(r.plans.size() <= 3);
    }

    @Test
    public void limitsSearchSpace() {
        List<String> stores = new ArrayList<>();
        for (int i = 0; i < 8; i++) stores.add("S" + i);
        assertEquals(8 + 28 + 56, ShoppingOptimizer.subsets(stores, 3).size());
        assertEquals(6, ShoppingOptimizer.permutations(Arrays.asList(1, 2, 3)).size());
    }

    @Test
    public void haversineIsReasonable() {
        // Cầu Giấy → Hồ Gươm khoảng 6–7 km đường chim bay.
        double km = ShoppingOptimizer.haversineKm(21.0368, 105.7826, 21.0287, 105.8524);
        assertTrue(km > 6 && km < 8);
    }
}
