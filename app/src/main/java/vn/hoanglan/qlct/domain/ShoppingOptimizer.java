package vn.hoanglan.qlct.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Chọn nơi mua và thứ tự ghé cửa hàng — DESIGN 6.5, REQUIREMENTS F2.4, F2.5.
 *
 * <p>Vét cạn mọi tập con 1–3 cửa hàng trong tối đa 8 cửa hàng gần nhất (≤ 92 tập, mỗi tập ≤ 6 thứ tự).
 * Khoảng cách là đường chim bay × hệ số đường đi; chuyến đi xuất phát và quay về cùng một điểm.
 * Java thuần, không phụ thuộc Android.
 */
public class ShoppingOptimizer {
    public static final int MAX_CANDIDATES = 8;
    public static final int MAX_STORES_PER_TRIP = 3;
    /** Hệ số đổi đường chim bay sang đường thật (DESIGN D7, giả định). */
    public static final double ROAD_FACTOR = 1.3;
    public static final double SPEED_KMH = 25;
    public static final int MINUTES_PER_STOP = 10;

    public enum SortBy { COST, TIME }

    /** Giá một món tại một cửa hàng. */
    public static final class Offer {
        public final String item;
        public final String storeId;
        public final String storeName;
        public final double lat;
        public final double lng;
        public final String productName;
        public final long price;

        public Offer(String item, String storeId, String storeName, double lat, double lng, String productName, long price) {
            this.item = item;
            this.storeId = storeId;
            this.storeName = storeName;
            this.lat = lat;
            this.lng = lng;
            this.productName = productName;
            this.price = price;
        }
    }

    /** Món mua ở đâu, giá bao nhiêu. */
    public static final class Purchase {
        public final String item;
        public final String productName;
        public final long price;

        Purchase(String item, String productName, long price) {
            this.item = item;
            this.productName = productName;
            this.price = price;
        }
    }

    /** Một điểm dừng trong lộ trình. */
    public static final class Stop {
        public final String storeId;
        public final String storeName;
        public final double lat;
        public final double lng;
        public final List<Purchase> purchases = new ArrayList<>();

        Stop(Offer o) {
            this.storeId = o.storeId;
            this.storeName = o.storeName;
            this.lat = o.lat;
            this.lng = o.lng;
        }

        public long subtotal() {
            long s = 0;
            for (Purchase p : purchases) s += p.price;
            return s;
        }
    }

    /** Một phương án mua sắm (F2.4 AC2). */
    public static final class Plan {
        public final List<Stop> stops;
        public final long goodsCost;
        public final double distanceKm;
        public final long travelCost;
        public final int minutes;
        public final List<String> missingItems;

        Plan(List<Stop> stops, long goodsCost, double distanceKm, long travelCost, int minutes, List<String> missingItems) {
            this.stops = stops;
            this.goodsCost = goodsCost;
            this.distanceKm = distanceKm;
            this.travelCost = travelCost;
            this.minutes = minutes;
            this.missingItems = missingItems;
        }

        public long totalCost() {
            return goodsCost + travelCost;
        }

        public boolean isSingleStore() {
            return stops.size() == 1;
        }

        public int coveredCount(int requested) {
            return requested - missingItems.size();
        }
    }

    public static final class Result {
        /** Tối đa 3 phương án, đã sắp xếp. */
        public final List<Plan> plans;
        /** Phương án mua hết ở một cửa hàng rẻ nhất, nếu có cửa hàng bán đủ (F2.5 AC1). */
        public final Plan bestSingleStore;
        /** Món không cửa hàng nào có giá (F2.4 AC4). */
        public final List<String> unavailableItems;

        Result(List<Plan> plans, Plan bestSingleStore, List<String> unavailableItems) {
            this.plans = plans;
            this.bestSingleStore = bestSingleStore;
            this.unavailableItems = unavailableItems;
        }

        /** Tiết kiệm của phương án đầu so với mua một chỗ (F2.5 AC2); 0 nếu không so được. */
        public long savingsVsSingleStore() {
            if (plans.isEmpty() || bestSingleStore == null) return 0;
            return Math.max(0, bestSingleStore.totalCost() - plans.get(0).totalCost());
        }
    }

    public Result optimize(List<String> items, double originLat, double originLng, long costPerKm, List<Offer> offers, SortBy sortBy) {
        Comparator<Plan> cmp = sortBy == SortBy.TIME
                ? Comparator.<Plan>comparingInt(p -> p.minutes).thenComparingLong(Plan::totalCost)
                : Comparator.<Plan>comparingLong(Plan::totalCost).thenComparingInt(p -> p.minutes);
        return optimize(items, originLat, originLng, costPerKm, offers, cmp);
    }

    /**
     * Ưu tiên tiền ↔ thời gian (docs/ui-upgrade "Bạn ưu tiên điều gì?", UI-UPGRADE-PLAN U4.5): quy đổi thời gian
     * thành tiền — so theo tiền hàng + đi lại + số phút × {@code valuePerMinute}. 0 = chỉ tính tiền ("Rẻ nhất").
     */
    public Result optimize(List<String> items, double originLat, double originLng, long costPerKm, List<Offer> offers, long valuePerMinute) {
        Comparator<Plan> cmp = Comparator.<Plan>comparingLong(p -> weightedCost(p, valuePerMinute))
                .thenComparingInt(p -> p.minutes).thenComparingLong(Plan::totalCost);
        return optimize(items, originLat, originLng, costPerKm, offers, cmp);
    }

    public static long weightedCost(Plan p, long valuePerMinute) {
        return p.totalCost() + (long) p.minutes * valuePerMinute;
    }

    private Result optimize(List<String> items, double originLat, double originLng, long costPerKm, List<Offer> offers, Comparator<Plan> cmp) {
        List<String> wanted = new ArrayList<>(new LinkedHashSet<>(items));

        // Giá rẻ nhất của từng món tại từng cửa hàng.
        Map<String, Map<String, Offer>> byStore = new LinkedHashMap<>();
        Map<String, Offer> storeInfo = new LinkedHashMap<>();
        for (Offer o : offers) {
            if (!wanted.contains(o.item)) continue;
            Map<String, Offer> m = byStore.computeIfAbsent(o.storeId, k -> new LinkedHashMap<>());
            Offer current = m.get(o.item);
            if (current == null || o.price < current.price) m.put(o.item, o);
            storeInfo.putIfAbsent(o.storeId, o);
        }

        Set<String> sellable = new LinkedHashSet<>();
        for (Map<String, Offer> m : byStore.values()) sellable.addAll(m.keySet());
        List<String> unavailable = new ArrayList<>();
        for (String it : wanted) if (!sellable.contains(it)) unavailable.add(it);

        List<String> candidates = new ArrayList<>(byStore.keySet());
        candidates.sort(Comparator.comparingDouble(id -> haversineKm(originLat, originLng, storeInfo.get(id).lat, storeInfo.get(id).lng)));
        if (candidates.size() > MAX_CANDIDATES) candidates = new ArrayList<>(candidates.subList(0, MAX_CANDIDATES));

        List<Plan> all = new ArrayList<>();
        for (List<String> subset : subsets(candidates, MAX_STORES_PER_TRIP)) {
            Plan p = evaluate(subset, wanted, byStore, storeInfo, originLat, originLng, costPerKm);
            if (p != null) all.add(p);
        }

        int maxCovered = 0;
        for (Plan p : all) maxCovered = Math.max(maxCovered, p.coveredCount(wanted.size()));
        final int target = maxCovered;
        List<Plan> best = new ArrayList<>();
        for (Plan p : all) if (p.coveredCount(wanted.size()) == target) best.add(p);

        best.sort(cmp);

        Plan bestSingle = null;
        for (Plan p : best) {
            if (p.isSingleStore() && p.missingItems.size() == unavailable.size()
                    && (bestSingle == null || p.totalCost() < bestSingle.totalCost())) {
                bestSingle = p;
            }
        }

        List<Plan> top = new ArrayList<>(best.subList(0, Math.min(3, best.size())));
        if (bestSingle != null && !top.contains(bestSingle)) {
            if (top.size() == 3) top.set(2, bestSingle);
            else top.add(bestSingle);
        }
        return new Result(Collections.unmodifiableList(top), bestSingle, unavailable);
    }

    private Plan evaluate(List<String> subset, List<String> wanted, Map<String, Map<String, Offer>> byStore,
                          Map<String, Offer> storeInfo, double oLat, double oLng, long costPerKm) {
        Map<String, Stop> stops = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        long goods = 0;
        for (String item : wanted) {
            Offer cheapest = null;
            for (String storeId : subset) {
                Offer o = byStore.get(storeId).get(item);
                if (o != null && (cheapest == null || o.price < cheapest.price)) cheapest = o;
            }
            if (cheapest == null) {
                missing.add(item);
                continue;
            }
            stops.computeIfAbsent(cheapest.storeId, k -> new Stop(storeInfo.get(k)))
                    .purchases.add(new Purchase(item, cheapest.productName, cheapest.price));
            goods += cheapest.price;
        }
        // Tập có cửa hàng không mua gì thì đã được tính ở tập con nhỏ hơn.
        if (stops.size() != subset.size()) return null;

        List<Stop> bestOrder = null;
        double bestKm = Double.MAX_VALUE;
        for (List<Stop> order : permutations(new ArrayList<>(stops.values()))) {
            double km = routeKm(order, oLat, oLng);
            if (km < bestKm) {
                bestKm = km;
                bestOrder = order;
            }
        }
        long travel = Math.round(bestKm * costPerKm);
        int minutes = (int) Math.round(bestKm / SPEED_KMH * 60) + MINUTES_PER_STOP * bestOrder.size();
        return new Plan(bestOrder, goods, Math.round(bestKm * 10) / 10.0, travel, minutes, missing);
    }

    static double routeKm(List<Stop> order, double oLat, double oLng) {
        double km = 0;
        double lat = oLat;
        double lng = oLng;
        for (Stop s : order) {
            km += haversineKm(lat, lng, s.lat, s.lng);
            lat = s.lat;
            lng = s.lng;
        }
        km += haversineKm(lat, lng, oLat, oLng);
        return km * ROAD_FACTOR;
    }

    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    static List<List<String>> subsets(List<String> items, int maxSize) {
        List<List<String>> out = new ArrayList<>();
        collect(items, maxSize, 0, new ArrayList<>(), out);
        return out;
    }

    private static void collect(List<String> items, int maxSize, int start, List<String> current, List<List<String>> out) {
        if (!current.isEmpty()) out.add(new ArrayList<>(current));
        if (current.size() == maxSize) return;
        for (int i = start; i < items.size(); i++) {
            current.add(items.get(i));
            collect(items, maxSize, i + 1, current, out);
            current.remove(current.size() - 1);
        }
    }

    static <T> List<List<T>> permutations(List<T> items) {
        List<List<T>> out = new ArrayList<>();
        permute(items, 0, out);
        return out;
    }

    private static <T> void permute(List<T> items, int k, List<List<T>> out) {
        if (k == items.size()) {
            out.add(new ArrayList<>(items));
            return;
        }
        for (int i = k; i < items.size(); i++) {
            Collections.swap(items, k, i);
            permute(items, k + 1, out);
            Collections.swap(items, k, i);
        }
    }
}
