package vn.linhdo.qlct.ui.shopping;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.chip.Chip;

import java.util.List;
import java.util.Locale;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.PriceResult;
import vn.linhdo.qlct.databinding.FragmentShoppingBinding;
import vn.linhdo.qlct.databinding.ItemPlanBinding;
import vn.linhdo.qlct.databinding.ItemPlanOtherBinding;
import vn.linhdo.qlct.databinding.ItemPlanStopBinding;
import vn.linhdo.qlct.domain.ShoppingOptimizer;
import vn.linhdo.qlct.ui.common.MoneyInputWatcher;
import vn.linhdo.qlct.ui.common.Ui;

@AndroidEntryPoint
public class ShoppingFragment extends Fragment {
    private FragmentShoppingBinding b;
    private ShoppingViewModel vm;

    private final ActivityResultLauncher<String[]> askLocation = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), granted -> locateThenPlan());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentShoppingBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(ShoppingViewModel.class);
        MoneyInputWatcher.attach(b.costPerKm);

        Ui.onSubmit(b.search, () -> vm.search(b.search.getText() == null ? null : b.search.getText().toString()));
        b.addItem.setOnClickListener(v -> addItem());
        Ui.onSubmit(b.itemInput, this::addItem);
        b.origin.setOnClickListener(v -> pickOrigin());
        b.priority.addOnChangeListener((sl, value, fromUser) -> showPriority());
        showPriority();
        b.plan.setOnClickListener(v -> {
            if (fixedOrigin != null) {
                vm.setOrigin(fixedOrigin[0], fixedOrigin[1]);
                vm.plan(MoneyInputWatcher.value(b.costPerKm), valuePerMinute());
            } else if (hasLocationPermission()) {
                locateThenPlan();
            } else {
                askLocation.launch(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION});
            }
        });

        vm.searchResults().observe(getViewLifecycleOwner(), this::showSearch);
        vm.items().observe(getViewLifecycleOwner(), this::showItems);
        vm.busy().observe(getViewLifecycleOwner(), busy -> {
            Ui.visible(b.progress, busy);
            b.plan.setEnabled(!busy);
        });
        vm.result().observe(getViewLifecycleOwner(), this::showResult);
        vm.message().observe(getViewLifecycleOwner(), e -> {
            String m = e.take();
            if (m != null) Ui.snack(b.getRoot(), m);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void addItem() {
        vm.addItem(b.itemInput.getText() == null ? null : b.itemInput.getText().toString());
        b.itemInput.setText("");
    }

    private void showItems(List<String> items) {
        b.items.removeAllViews();
        for (String it : items) {
            Chip chip = new Chip(requireContext());
            chip.setText(it);
            chip.setCloseIconVisible(true);
            chip.setOnCloseIconClickListener(v -> vm.removeItem(it));
            b.items.addView(chip);
        }
    }

    private void showSearch(List<PriceResult> list) {
        b.searchResults.removeAllViews();
        if (list.isEmpty()) {
            if (b.search.getText() != null && b.search.getText().length() >= 2) {
                b.searchResults.addView(text("Chưa có dữ liệu giá cho sản phẩm này."));
            }
            return;
        }
        // Đã sắp từ rẻ tới đắt ở server (F2.3 AC1).
        for (PriceResult p : list) {
            String line = "• " + Money.format(p.unitPrice) + " — " + p.storeName + "\n   " + p.productName
                    + " · ghi nhận " + DateUtils.display(DateUtils.parse(p.observedOn))
                    + (p.isStale ? " · ⚠ giá có thể đã thay đổi" : "")
                    + (p.isSample ? " · dữ liệu mẫu" : "");
            b.searchResults.addView(text(line));
        }
    }

    /** null = dùng GPS; có giá trị = điểm xuất phát người dùng chọn. */
    private double[] fixedOrigin;

    /** Thanh ưu tiên 0–100 → giá trị 1 phút 0–2.000 đ (docs/ui-upgrade "Bạn ưu tiên điều gì?"). */
    private long valuePerMinute() {
        return Math.round(b.priority.getValue()) * 20L;
    }

    private void showPriority() {
        long v = valuePerMinute();
        b.priorityHint.setText(v == 0 ? "Chỉ tính tiền hàng và tiền đi lại (rẻ nhất)."
                : "Quy đổi 1 phút đi lại ≈ " + vn.linhdo.qlct.core.Money.format(v) + " khi so các phương án.");
    }

    private void pickOrigin() {
        String[] options = {"Vị trí hiện tại (GPS)", "Một cửa hàng trong danh sách", "Dán toạ độ / link Google Maps"};
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Xuất phát từ")
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        fixedOrigin = null;
                        b.origin.setText("Xuất phát: vị trí hiện tại (GPS)");
                    } else if (which == 1) {
                        pickStoreOrigin();
                    } else {
                        pasteOrigin();
                    }
                })
                .show();
    }

    private void pickStoreOrigin() {
        vm.loadStores(stores -> {
            if (b == null) return;
            if (stores.isEmpty()) {
                Ui.snack(b.getRoot(), "Chưa có cửa hàng nào có vị trí.");
                return;
            }
            String[] names = new String[stores.size()];
            for (int i = 0; i < stores.size(); i++) names[i] = stores.get(i).name;
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Chọn cửa hàng xuất phát")
                    .setItems(names, (d, which) -> {
                        fixedOrigin = new double[]{stores.get(which).lat, stores.get(which).lng};
                        b.origin.setText("Xuất phát: " + names[which]);
                    })
                    .show();
        });
    }

    /** Mở Google Maps, giữ tay trên điểm muốn chọn → sao chép toạ độ hoặc link → dán vào đây. */
    private void pasteOrigin() {
        android.widget.EditText input = new android.widget.EditText(requireContext());
        input.setHint("21.0368, 105.7826 hoặc link Google Maps");
        android.content.ClipboardManager cb = (android.content.ClipboardManager) requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (cb != null && cb.hasPrimaryClip() && cb.getPrimaryClip().getItemCount() > 0) {
            CharSequence clip = cb.getPrimaryClip().getItemAt(0).getText();
            if (clip != null && vn.linhdo.qlct.domain.GeoParser.parse(clip.toString()) != null) input.setText(clip);
        }
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout box = new android.widget.FrameLayout(requireContext());
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Điểm xuất phát")
                .setMessage("Trong Google Maps, giữ tay trên điểm muốn chọn để sao chép toạ độ, rồi dán vào đây.")
                .setView(box)
                .setNegativeButton("Huỷ", null)
                .setPositiveButton("Dùng", (d, w) -> {
                    double[] p = vn.linhdo.qlct.domain.GeoParser.parse(input.getText().toString());
                    if (p == null) {
                        Ui.snack(b.getRoot(), "Không đọc được toạ độ. Ví dụ: 21.0368, 105.7826");
                        return;
                    }
                    fixedOrigin = p;
                    b.origin.setText(String.format(java.util.Locale.ROOT, "Xuất phát: %.5f, %.5f", p[0], p[1]));
                })
                .show();
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission")
    private void locateThenPlan() {
        Long perKm = MoneyInputWatcher.value(b.costPerKm);
        long sort = valuePerMinute();
        if (!hasLocationPermission()) {
            vm.setOrigin(null, null);
            vm.plan(perKm, sort);
            return;
        }
        LocationServices.getFusedLocationProviderClient(requireContext())
                .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnSuccessListener(loc -> {
                    vm.setOrigin(loc == null ? null : loc.getLatitude(), loc == null ? null : loc.getLongitude());
                    vm.plan(perKm, sort);
                })
                .addOnFailureListener(e -> {
                    vm.setOrigin(null, null);
                    vm.plan(perKm, sort);
                });
    }

    private void showResult(ShoppingOptimizer.Result r) {
        b.plans.removeAllViews();
        if (r == null) return;
        StringBuilder sum = new StringBuilder();
        if (vm.usingDefaultLocation()) sum.append("Không lấy được vị trí — đang tính từ khu Cầu Giấy. Bấm \"Xuất phát\" để chọn điểm khác.\n");
        if (r.plans.isEmpty()) sum.append("Chưa có cửa hàng nào có giá cho các món này.");
        if (!r.unavailableItems.isEmpty()) sum.append("Chưa có dữ liệu giá: ").append(String.join(", ", r.unavailableItems)).append('\n');
        long savings = r.savingsVsSingleStore();
        if (savings > 0) sum.append("Phương án tốt nhất tiết kiệm ").append(Money.format(savings)).append(" so với mua hết ở một cửa hàng.");
        else if (r.bestSingleStore != null && !r.plans.isEmpty() && r.plans.get(0) == r.bestSingleStore) sum.append("Mua hết ở một cửa hàng là có lợi nhất.");
        b.planSummary.setText(sum.toString().trim());

        Ui.visible(b.planNote, !r.plans.isEmpty());
        if (r.plans.isEmpty()) return;
        // Phương án tốt nhất nổi bật: tổng tiền lớn + timeline; các phương án khác một dòng kèm chênh lệch.
        ShoppingOptimizer.Plan best = r.plans.get(0);
        ItemPlanBinding card = ItemPlanBinding.inflate(getLayoutInflater(), b.plans, false);
        card.title.setText(best.isSingleStore() ? "Mua ở 1 cửa hàng" : "Kết hợp " + best.stops.size() + " cửa hàng");
        card.total.setText(Money.format(best.totalCost()));
        long vpm = vm.valuePerMinute();
        card.totals.setText(String.format(Locale.ROOT, "Tiền hàng %s · đi lại %s (%s km) · khoảng %d phút%s",
                Money.format(best.goodsCost), Money.format(best.travelCost), String.valueOf(best.distanceKm).replace('.', ','), best.minutes,
                vpm > 0 ? " (≈ " + Money.format(best.minutes * vpm) + " thời gian)" : ""));
        for (int s = 0; s < best.stops.size(); s++) {
            ShoppingOptimizer.Stop st = best.stops.get(s);
            ItemPlanStopBinding stop = ItemPlanStopBinding.inflate(getLayoutInflater(), card.timeline, false);
            stop.number.setText(String.valueOf(s + 1));
            stop.store.setText(st.storeName);
            stop.subtotal.setText(Money.format(st.subtotal()));
            StringBuilder items = new StringBuilder();
            for (ShoppingOptimizer.Purchase pu : st.purchases) {
                if (items.length() > 0) items.append('\n');
                items.append(pu.productName).append(" · ").append(Money.format(pu.price));
            }
            stop.purchases.setText(items);
            Ui.visible(stop.line, s < best.stops.size() - 1);
            card.timeline.addView(stop.getRoot());
        }
        Ui.visible(card.stops, !best.missingItems.isEmpty());
        if (!best.missingItems.isEmpty()) card.stops.setText("Thiếu: " + String.join(", ", best.missingItems));
        card.directions.setOnClickListener(v -> openDirections(best));
        b.plans.addView(card.getRoot());

        for (int i = 1; i < r.plans.size(); i++) {
            ShoppingOptimizer.Plan p = r.plans.get(i);
            ItemPlanOtherBinding row = ItemPlanOtherBinding.inflate(getLayoutInflater(), b.plans, false);
            List<String> names = new java.util.ArrayList<>();
            for (ShoppingOptimizer.Stop st : p.stops) names.add(st.storeName);
            row.title.setText("Phương án " + (i + 1) + " · " + String.join(" → ", names));
            row.detail.setText(String.format(Locale.ROOT, "%s km · khoảng %d phút%s", String.valueOf(p.distanceKm).replace('.', ','), p.minutes,
                    p.missingItems.isEmpty() ? "" : " · thiếu " + p.missingItems.size() + " món"));
            row.total.setText(Money.format(p.totalCost()));
            long diff = p.totalCost() - best.totalCost();
            row.diff.setText(diff > 0 ? "+" + Money.format(diff) : diff < 0 ? "−" + Money.format(-diff) : "bằng nhau");
            row.row.setContentDescription(row.title.getText() + ", tổng " + Money.format(p.totalCost()) + ", đắt hơn " + Money.format(Math.max(0, diff)) + ". Chạm để chỉ đường.");
            row.row.setOnClickListener(v -> openDirections(p));
            b.plans.addView(row.getRoot());
        }
    }

    /** Mở Google Maps chỉ đường qua các cửa hàng theo thứ tự rồi quay về (DESIGN D7: không gọi API bản đồ). */
    private void openDirections(ShoppingOptimizer.Plan p) {
        String origin = vm.originLat() + "," + vm.originLng();
        StringBuilder waypoints = new StringBuilder();
        for (ShoppingOptimizer.Stop s : p.stops) {
            if (waypoints.length() > 0) waypoints.append('|');
            waypoints.append(s.lat).append(',').append(s.lng);
        }
        Uri uri = Uri.parse("https://www.google.com/maps/dir/?api=1&origin=" + origin + "&destination=" + origin
                + "&waypoints=" + Uri.encode(waypoints.toString()) + "&travelmode=driving");
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (android.content.ActivityNotFoundException e) {
            Ui.snack(b.getRoot(), "Không có ứng dụng bản đồ để mở chỉ đường.");
        }
    }

    private TextView text(String s) {
        TextView t = new TextView(requireContext());
        t.setText(s);
        int pad = (int) (4 * getResources().getDisplayMetrics().density);
        t.setPadding(0, pad, 0, pad);
        return t;
    }
}
