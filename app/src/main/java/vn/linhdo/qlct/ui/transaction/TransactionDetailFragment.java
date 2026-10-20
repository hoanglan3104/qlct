package vn.linhdo.qlct.ui.transaction;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.bumptech.glide.Glide;
import com.google.android.material.snackbar.Snackbar;

import java.util.Locale;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.data.model.TransactionItem;
import vn.linhdo.qlct.databinding.FragmentTransactionDetailBinding;
import vn.linhdo.qlct.ui.common.Ui;

@AndroidEntryPoint
/** Chi tiết giao dịch dạng bottom sheet (docs/ui-upgrade "Chi tiết", UI-UPGRADE-PLAN U2.6). */
public class TransactionDetailFragment extends BottomSheetDialogFragment {
    private FragmentTransactionDetailBinding b;
    private TransactionDetailViewModel vm;
    private String id;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentTransactionDetailBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        // Mở cao hết nội dung; kéo xuống một lần là đóng (không dừng ở nửa màn).
        if (getDialog() instanceof BottomSheetDialog) {
            BottomSheetBehavior<?> behavior = ((BottomSheetDialog) getDialog()).getBehavior();
            behavior.setSkipCollapsed(true);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(TransactionDetailViewModel.class);
        id = requireArguments().getString("transactionId");

        // Trong sheet, kéo xuống là đóng sheet — tắt kéo-để-tải-lại để không tranh cử chỉ.
        b.refresh.setEnabled(false);
        b.refresh.setOnRefreshListener(() -> vm.load(id));
        b.edit.setOnClickListener(v -> {
            Bundle args = new Bundle();
            args.putString("transactionId", id);
            args.putString("title", "Sửa giao dịch");
            nav().navigate(R.id.transactionFormFragment, args);
        });
        b.delete.setOnClickListener(v -> Ui.confirm(requireContext(), "Xoá giao dịch?",
                "Giao dịch sẽ bị ẩn khỏi danh sách và thống kê. Lịch sử vẫn được giữ lại và có thể khôi phục.",
                "Xoá", vm::delete));
        b.restore.setOnClickListener(v -> vm.restore());

        vm.loading().observe(getViewLifecycleOwner(), l -> b.refresh.setRefreshing(l));
        vm.transaction().observe(getViewLifecycleOwner(), this::show);
        vm.history().observe(getViewLifecycleOwner(), lines -> b.history.setText(String.join("\n", lines)));
        vm.photoUrl().observe(getViewLifecycleOwner(), url -> {
            Ui.visible(b.photo, url != null);
            if (url != null) Glide.with(this).load(url).into(b.photo);
        });
        vm.message().observe(getViewLifecycleOwner(), e -> {
            String m = e.take();
            if (m != null) Ui.snack(b.getRoot(), m);
        });
        vm.deleted().observe(getViewLifecycleOwner(), e -> {
            String deletedId = e.take();
            if (deletedId == null) return;
            // "Hoàn tác" 5 giây (F1.1 AC4). Snackbar gắn vào Activity nên vẫn hiện dù chi tiết được mở từ
            // danh sách, thông báo hay màn phân tích; các màn đó tự tải lại qua TransactionRepository.changes().
            View root = requireActivity().findViewById(android.R.id.content);
            nav().popBackStack();
            Snackbar.make(root, "Đã xoá giao dịch", 5000)
                    .setAction("Hoàn tác", v -> vm.restoreDeleted(deletedId))
                    .show();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        vm.load(id);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void show(Transaction t) {
        Ui.amount(b.amount, t);
        b.title.setText(t.title());
        StringBuilder info = new StringBuilder();
        info.append(Ui.typeLabel(t.type)).append(" · ").append(t.categoryName()).append('\n');
        info.append("Ngày: ").append(DateUtils.display(DateUtils.parse(t.occurredOn)));
        String time = DateUtils.time(t.occurredAt);
        if (time != null) info.append(" lúc ").append(time);
        if (t.merchantName != null) info.append("\nCửa hàng: ").append(t.merchantName);
        if (t.counterparty != null) info.append("\nNgười nhận: ").append(t.counterparty);
        if (t.accountLast4 != null) info.append("\nTài khoản nhận: ••••").append(t.accountLast4);
        if (t.note != null && !t.note.equals(t.title())) info.append("\nGhi chú: ").append(t.note);
        info.append("\nNgười tạo: ").append(t.creatorName());
        info.append("\nNguồn: ").append(sourceLabel(t.source));
        b.info.setText(info);

        boolean hasItems = t.items != null && !t.items.isEmpty();
        Ui.visible(b.itemsTitle, hasItems);
        Ui.visible(b.items, hasItems);
        if (hasItems) {
            StringBuilder sb = new StringBuilder();
            for (TransactionItem it : t.items) {
                String qty = it.quantity == Math.floor(it.quantity) ? Long.toString((long) it.quantity) : String.format(Locale.ROOT, "%.2f", it.quantity);
                sb.append("• ").append(it.name).append(" × ").append(qty).append(" — ").append(Money.format(it.total())).append('\n');
            }
            b.items.setText(sb.toString().trim());
        }

        boolean editable = vm.canEdit(t);
        Ui.visible(b.deletedBanner, t.isDeleted());
        Ui.visible(b.edit, editable && !t.isDeleted());
        Ui.visible(b.delete, editable && !t.isDeleted());
        Ui.visible(b.restore, editable && t.isDeleted());
    }

    private static String sourceLabel(String source) {
        if ("receipt".equals(source)) return "Ảnh hóa đơn (AI đọc, người dùng xác nhận)";
        if ("transfer_slip".equals(source)) return "Ảnh bill chuyển khoản (AI đọc, người dùng xác nhận)";
        if ("product_photo".equals(source)) return "Ảnh sản phẩm, nhập giá tay";
        return "Nhập tay";
    }

    private NavController nav() {
        return NavHostFragment.findNavController(this);
    }
}
