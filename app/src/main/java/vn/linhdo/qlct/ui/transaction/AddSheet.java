package vn.linhdo.qlct.ui.transaction;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;

import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import vn.linhdo.qlct.R;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.databinding.ItemSheetOptionBinding;
import vn.linhdo.qlct.databinding.SheetAddBinding;
import vn.linhdo.qlct.ui.common.Ui;

/**
 * Sheet "Thêm giao dịch" 3 tab (docs/ui-upgrade, UI-UPGRADE-PLAN U2.4), dùng chung cho Tổng quan và Giao dịch.
 * Từ màn chính tới lúc lưu vẫn ≤ 3 lần chạm: Thêm → Khoản chi → Lưu (F1.1 AC6).
 */
public final class AddSheet {
    private AddSheet() {}

    public static void show(Fragment host, boolean sharedLedger) {
        Context ctx = host.requireContext();
        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        SheetAddBinding s = SheetAddBinding.inflate(host.getLayoutInflater());
        NavController nav = NavHostFragment.findNavController(host);

        s.tabs.addOnButtonCheckedListener((g, id, checked) -> {
            if (!checked) return;
            Ui.visible(s.panelManual, id == R.id.tab_manual);
            Ui.visible(s.panelReceipt, id == R.id.tab_receipt);
            Ui.visible(s.panelProduct, id == R.id.tab_product);
        });

        option(ctx, s.optExpense, true, R.drawable.ic_north_east, "Khoản chi", "Số tiền, danh mục, ghi chú", () -> {
            dialog.dismiss();
            openForm(nav, Transaction.EXPENSE);
        });
        option(ctx, s.optIncome, false, R.drawable.ic_south_west, "Khoản thu", "Lương, thưởng, tiền được trả lại", () -> {
            dialog.dismiss();
            openForm(nav, Transaction.INCOME);
        });
        Ui.visible(s.optContribution.getRoot(), sharedLedger);
        option(ctx, s.optContribution, false, R.drawable.ic_add_circle, "Đóng góp vào quỹ", "Tiền bạn bỏ vào quỹ chung", () -> {
            dialog.dismiss();
            openForm(nav, Transaction.CONTRIBUTION);
        });

        s.receiptCamera.setOnClickListener(v -> {
            dialog.dismiss();
            openScan(nav, "auto", "Hóa đơn hoặc bill — để AI tự nhận", "camera");
        });
        s.receiptGallery.setOnClickListener(v -> {
            dialog.dismiss();
            openScan(nav, "auto", "Hóa đơn hoặc bill — để AI tự nhận", "gallery");
        });

        option(ctx, s.optProduct, true, R.drawable.ic_photo_camera, "Chụp nhãn giá sản phẩm", "Ghi giá để so sánh giữa các cửa hàng", () -> {
            dialog.dismiss();
            openScan(nav, "product_photo", "Ảnh sản phẩm (nhập giá tay)", null);
        });
        option(ctx, s.optCompare, false, R.drawable.ic_route, "So sánh giá & lộ trình", "Mua ở đâu cho rẻ nhất", () -> {
            dialog.dismiss();
            nav.navigate(R.id.shoppingFragment);
        });

        dialog.setContentView(s.getRoot());
        dialog.show();
    }

    private static void option(Context ctx, ItemSheetOptionBinding o, boolean primary, int icon, String title, String subtitle, Runnable onClick) {
        int fg = ContextCompat.getColor(ctx, primary ? R.color.on_brand : R.color.text);
        o.option.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, primary ? R.color.brand : R.color.surface_2)));
        o.optionIcon.setImageResource(icon);
        o.optionIcon.setImageTintList(ColorStateList.valueOf(primary ? fg : ContextCompat.getColor(ctx, R.color.brand)));
        o.optionIcon.setBackgroundTintList(ColorStateList.valueOf(primary ? 0x2EFFFFFF : ContextCompat.getColor(ctx, R.color.surface)));
        o.optionTitle.setText(title);
        o.optionTitle.setTextColor(fg);
        o.optionSubtitle.setText(subtitle);
        o.optionSubtitle.setTextColor(primary ? fg : ContextCompat.getColor(ctx, R.color.text_2));
        o.optionSubtitle.setAlpha(primary ? 0.85f : 1f);
        o.optionChevron.setImageTintList(ColorStateList.valueOf(fg));
        o.option.setOnClickListener(v -> onClick.run());
    }

    private static void openForm(NavController nav, String type) {
        Bundle args = new Bundle();
        args.putString("type", type);
        args.putString("title", "Thêm " + Ui.typeLabel(type).toLowerCase());
        nav.navigate(R.id.transactionFormFragment, args);
    }

    private static void openScan(NavController nav, String kind, String title, String launch) {
        Bundle args = new Bundle();
        args.putString("title", title);
        args.putString("kind", kind);
        if (launch != null) args.putString("launch", launch);
        nav.navigate(R.id.scanFragment, args);
    }
}
