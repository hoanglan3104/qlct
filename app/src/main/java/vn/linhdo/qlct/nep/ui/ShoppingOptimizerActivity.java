package vn.linhdo.qlct.nep.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import vn.linhdo.qlct.R;
import vn.linhdo.qlct.data.model.PriceResult;
import vn.linhdo.qlct.domain.ShoppingOptimizer;
import vn.linhdo.qlct.nep.data.Repo;
import vn.linhdo.qlct.nep.util.Money;

/**
 * Tối ưu đi chợ (F2.4, F2.5) — NEW-DESIGN-PLAN N3.4. Giỏ hàng lưu trên máy; giá lấy từ {@code prices_for_items};
 * phương án do {@link ShoppingOptimizer} tính (tiền hàng + đi lại + số phút × giá trị thời gian theo thanh trượt).
 */
public class ShoppingOptimizerActivity extends AppCompatActivity {

    private static final String PREFS = "nep_cart";
    private static final String KEY_ITEMS = "items";
    private static final List<String> DEFAULT_CART = Arrays.asList("gạo", "dầu ăn", "trứng", "sữa tươi", "thịt lợn", "rau muống");
    /** Chi phí đi lại mỗi km (xăng + gửi xe), như bản cũ. */
    private static final long COST_PER_KM = 2_000L;
    /** Điểm xuất phát mặc định (Cầu Giấy, Hà Nội — gần các cửa hàng giá mẫu), như bản cũ. */
    private static final double ORIGIN_LAT = 21.0298;
    private static final double ORIGIN_LNG = 105.7948;

    private final List<View> optionViews = new ArrayList<>();
    private final List<ShoppingOptimizer.Offer> offers = new ArrayList<>();
    private final ShoppingOptimizer optimizer = new ShoppingOptimizer();
    private List<String> cart = new ArrayList<>(DEFAULT_CART);
    @Nullable
    private ShoppingOptimizer.Result result;

    private LinearLayout optionsContainer;
    private LinearLayout timeline;
    private LinearLayout priceList;
    private TextView cartKicker;
    private TextView introBody;
    private TextView detailTitle;
    private TextView savePill;
    private TextView explanation;
    private TextView preferenceValue;
    private int priority = 30;
    private int selection = 0;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_shopping);

        View bar = findViewById(R.id.subpageBar);
        View scroll = findViewById(R.id.shoppingScroll);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            bar.setPadding(bar.getPaddingLeft(), Ui.dp(this, 12) + bars.top,
                    bar.getPaddingRight(), Ui.dp(this, 12));
            scroll.setPadding(0, 0, 0, bars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(findViewById(android.R.id.content));

        findViewById(R.id.backBtn).setOnClickListener(v -> finish());
        findViewById(R.id.priceInfo).setOnClickListener(v ->
                Toast.makeText(this, R.string.shopping_prices_info, Toast.LENGTH_SHORT).show());

        optionsContainer = findViewById(R.id.routeOptions);
        timeline = findViewById(R.id.routeTimeline);
        priceList = findViewById(R.id.priceList);
        cartKicker = findViewById(R.id.shoppingCartKicker);
        introBody = findViewById(R.id.shoppingIntroBody);
        detailTitle = findViewById(R.id.routeDetailTitle);
        savePill = findViewById(R.id.routeSavePill);
        explanation = findViewById(R.id.routeExplanation);
        preferenceValue = findViewById(R.id.preferenceValue);

        cart = loadCart();
        cartKicker.setOnClickListener(v -> editCart());

        SeekBar seekBar = findViewById(R.id.routePriority);
        seekBar.setProgress(priority);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                priority = progress;
                preferenceValue.setText(priority < 30 ? R.string.pref_save_short
                        : priority > 70 ? R.string.shopping_pref_fast : R.string.pref_balanced);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                selection = 0;
                optimize();
            }
        });
        findViewById(R.id.applyRoute).setOnClickListener(v -> openMaps());
        ((TextView) findViewById(R.id.applyRoute)).setText(R.string.route_open_maps);

        loadPrices();
    }

    // ------------------------------------------------------------------------------------------ giỏ hàng

    private List<String> loadCart() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String raw = prefs.getString(KEY_ITEMS, null);
        if (raw == null || raw.trim().isEmpty()) return new ArrayList<>(DEFAULT_CART);
        return parseCart(raw);
    }

    private static List<String> parseCart(String raw) {
        List<String> items = new ArrayList<>();
        for (String part : raw.split(",")) {
            String s = part.trim();
            if (!s.isEmpty() && !items.contains(s)) items.add(s);
        }
        return items;
    }

    private void editCart() {
        EditText input = new EditText(this);
        input.setHint(R.string.cart_edit_hint);
        input.setText(TextUtils.join(", ", cart));
        FrameLayout box = new FrameLayout(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(input);
        new MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(R.string.cart_edit_title)
                .setView(box)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    List<String> next = parseCart(input.getText().toString());
                    if (next.isEmpty()) return;
                    cart = next;
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_ITEMS, TextUtils.join(", ", cart)).apply();
                    loadPrices();
                })
                .show();
    }

    // ------------------------------------------------------------------------------------------ giá + tối ưu

    private void loadPrices() {
        cartKicker.setText(getString(R.string.cart_kicker_fmt, cart.size()));
        introBody.setText(R.string.shopping_loading);
        Repo.get(this).pricesForItems(cart, prices -> {
            offers.clear();
            for (PriceResult p : prices) {
                if (p.lat == null || p.lng == null) continue;
                offers.add(new ShoppingOptimizer.Offer(p.item, p.storeId, p.storeName, p.lat, p.lng, p.productName, p.unitPrice));
            }
            buildPriceList(prices);
            selection = 0;
            optimize();
        });
    }

    /** Mỗi món: nơi rẻ nhất và chênh lệch so với nơi đắt nhất. */
    private void buildPriceList(List<PriceResult> prices) {
        Map<String, PriceResult> cheapest = new LinkedHashMap<>();
        Map<String, Long> highest = new LinkedHashMap<>();
        Set<String> stores = new HashSet<>();
        for (PriceResult p : prices) {
            stores.add(p.storeId);
            PriceResult best = cheapest.get(p.item);
            if (best == null || p.unitPrice < best.unitPrice) cheapest.put(p.item, p);
            // Chênh lệch chỉ so giữa các cửa hàng bán cùng sản phẩm (gạo tẻ không so với gạo ST25).
            String key = p.item + "|" + p.productName;
            highest.put(key, Math.max(highest.getOrDefault(key, 0L), p.unitPrice));
        }
        List<String> missing = new ArrayList<>();
        for (String item : cart) if (!cheapest.containsKey(item)) missing.add(item);
        String body = getString(R.string.shopping_body_fmt, stores.size());
        if (!missing.isEmpty()) body += " " + getString(R.string.shopping_body_missing_fmt, TextUtils.join(", ", missing));
        introBody.setText(cheapest.isEmpty() ? getString(R.string.shopping_no_prices) : body);

        priceList.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        int i = 0;
        for (PriceResult best : cheapest.values()) {
            View row = inflater.inflate(R.layout.item_price_row, priceList, false);
            ((TextView) row.findViewById(R.id.priceName)).setText(best.productName);
            ((TextView) row.findViewById(R.id.priceBest)).setText(best.storeName + " · " + Money.format(best.unitPrice));
            long save = highest.getOrDefault(best.item + "|" + best.productName, best.unitPrice) - best.unitPrice;
            ((TextView) row.findViewById(R.id.priceSave)).setText(save > 0
                    ? getString(R.string.shopping_price_save, Money.format(save)) : "");
            if (i++ > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(getColor(R.color.line));
                priceList.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));
            }
            priceList.addView(row);
        }
    }

    /** Thanh trượt 0–100 → giá trị 1 phút đi lại 0–2.000 đ (UI-UPGRADE-PLAN U4.5). */
    private long valuePerMinute() {
        return priority * 20L;
    }

    private void optimize() {
        result = offers.isEmpty() ? null : optimizer.optimize(cart, ORIGIN_LAT, ORIGIN_LNG,
                COST_PER_KM, offers, valuePerMinute());
        buildOptions();
        render();
    }

    private void buildOptions() {
        optionsContainer.removeAllViews();
        optionViews.clear();
        if (result == null) return;
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < result.plans.size(); i++) {
            ShoppingOptimizer.Plan plan = result.plans.get(i);
            View option = inflater.inflate(R.layout.item_route_option, optionsContainer, false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = Ui.dp(this, 8);
            option.setLayoutParams(params);
            String name = plan.isSingleStore() ? getString(R.string.route_single)
                    : getString(R.string.route_multi_fmt, plan.stops.size());
            ((TextView) option.findViewById(R.id.routeName)).setText(name);
            ((TextView) option.findViewById(R.id.routeStores)).setText(storeNames(plan, " + "));
            ((TextView) option.findViewById(R.id.routeGoods)).setText(Money.format(plan.goodsCost));
            ((TextView) option.findViewById(R.id.routeTravel)).setText(Money.format(plan.travelCost));
            ((TextView) option.findViewById(R.id.routeTotal)).setText(Money.format(plan.totalCost()));
            ((TextView) option.findViewById(R.id.routeMeta)).setText(getString(R.string.route_meta_fmt, plan.minutes,
                    String.format(Locale.forLanguageTag("vi"), "%.1f", plan.distanceKm).replace('.', ',')));
            option.setContentDescription(name + ", " + storeNames(plan, ", ") + ", tổng " + Money.format(plan.totalCost()));
            final int index = i;
            option.setOnClickListener(v -> {
                selection = index;
                render();
            });
            optionsContainer.addView(option);
            optionViews.add(option);
        }
    }

    private static String storeNames(ShoppingOptimizer.Plan plan, String sep) {
        List<String> names = new ArrayList<>();
        for (ShoppingOptimizer.Stop s : plan.stops) names.add(s.storeName);
        return TextUtils.join(sep, names);
    }

    private void render() {
        preferenceValue.setText(priority < 30 ? R.string.pref_save_short
                : priority > 70 ? R.string.shopping_pref_fast : R.string.pref_balanced);
        timeline.removeAllViews();
        if (result == null || result.plans.isEmpty()) {
            detailTitle.setText(R.string.shopping_no_prices);
            savePill.setText("");
            explanation.setText("");
            return;
        }
        if (selection >= result.plans.size()) selection = 0;
        ShoppingOptimizer.Plan selected = result.plans.get(selection);
        for (int i = 0; i < optionViews.size(); i++) {
            View option = optionViews.get(i);
            option.setSelected(i == selection);
            option.findViewById(R.id.routeBestBadge).setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        }

        detailTitle.setText(storeNames(selected, " → "));
        ShoppingOptimizer.Plan single = result.bestSingleStore;
        long saving = single == null ? 0 : single.totalCost() - selected.totalCost();
        if (selected.isSingleStore()) {
            savePill.setText(R.string.shopping_save_fastest);
            explanation.setText(R.string.route_explain_single);
        } else if (saving > 0) {
            savePill.setText(getString(R.string.shopping_save_pill, Money.format(saving)));
            explanation.setText(getString(R.string.route_explain_save_fmt, Money.format(saving),
                    Math.max(0, selected.minutes - (single == null ? 0 : single.minutes))));
        } else {
            savePill.setText(R.string.shopping_no_extra);
            explanation.setText(R.string.route_explain_more);
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        addStop(inflater, getString(R.string.route_home), getString(R.string.route_start), true, true);
        for (ShoppingOptimizer.Stop stop : selected.stops) {
            List<String> bought = new ArrayList<>();
            for (ShoppingOptimizer.Purchase p : stop.purchases) bought.add(p.productName);
            addStop(inflater, stop.storeName, getString(R.string.route_stop_fmt, TextUtils.join(", ", bought),
                    Money.format(stop.subtotal())), false, true);
        }
        addStop(inflater, getString(R.string.route_home), getString(R.string.route_back), true, false);
    }

    private void addStop(LayoutInflater inflater, String name, String meta, boolean home, boolean connector) {
        View row = inflater.inflate(R.layout.item_route_stop, timeline, false);
        ((TextView) row.findViewById(R.id.stopName)).setText(name);
        ((TextView) row.findViewById(R.id.stopMeta)).setText(meta);
        row.findViewById(R.id.stopDot).setBackgroundResource(home ? R.drawable.bg_route_dot_home : R.drawable.bg_route_dot);
        row.findViewById(R.id.stopConnector).setVisibility(connector ? View.VISIBLE : View.GONE);
        timeline.addView(row);
    }

    /** Mở Google Maps chỉ đường qua các cửa hàng của phương án đang chọn (F2.4 AC3). */
    private void openMaps() {
        if (result == null || result.plans.isEmpty()) {
            finish();
            return;
        }
        ShoppingOptimizer.Plan plan = result.plans.get(Math.min(selection, result.plans.size() - 1));
        ShoppingOptimizer.Stop last = plan.stops.get(plan.stops.size() - 1);
        Uri.Builder uri = Uri.parse("https://www.google.com/maps/dir/").buildUpon()
                .appendQueryParameter("api", "1")
                .appendQueryParameter("origin", ORIGIN_LAT + "," + ORIGIN_LNG)
                .appendQueryParameter("destination", last.lat + "," + last.lng)
                .appendQueryParameter("travelmode", "driving");
        if (plan.stops.size() > 1) {
            List<String> waypoints = new ArrayList<>();
            for (int i = 0; i < plan.stops.size() - 1; i++) waypoints.add(plan.stops.get(i).lat + "," + plan.stops.get(i).lng);
            uri.appendQueryParameter("waypoints", TextUtils.join("|", waypoints));
        }
        startActivity(new Intent(Intent.ACTION_VIEW, uri.build()));
    }
}
