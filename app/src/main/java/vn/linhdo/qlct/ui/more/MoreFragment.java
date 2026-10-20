package vn.linhdo.qlct.ui.more;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.data.repo.NotificationRepository;
import vn.linhdo.qlct.databinding.FragmentMoreBinding;
import vn.linhdo.qlct.databinding.ItemMoreRowBinding;
import vn.linhdo.qlct.ui.main.MainActivity;

/** Tab Khác: ngân sách, so sánh giá & lộ trình, thông báo, cài đặt. */
@AndroidEntryPoint
public class MoreFragment extends Fragment {
    @Inject
    NotificationRepository notifications;
    @Inject
    vn.linhdo.qlct.data.repo.ProfileRepository profiles;
    @Inject
    vn.linhdo.qlct.core.AppExecutors executors;

    private FragmentMoreBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentMoreBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        row(b.budget, R.drawable.ic_wallet, "Ngân sách", "Hạn mức chi mỗi tháng", v -> nav().navigate(R.id.budgetFragment));
        row(b.shopping, R.drawable.ic_route, "So sánh giá & lộ trình", "Mua ở đâu cho rẻ nhất", v -> nav().navigate(R.id.shoppingFragment));
        row(b.notifications, R.drawable.ic_notifications, "Thông báo", "Ngân sách, bất thường, quỹ chung", v -> nav().navigate(R.id.notificationsFragment));
        row(b.switchLedger, R.drawable.ic_swap_horiz, "Đổi sổ / quỹ đang xem", "Sổ cá nhân và các quỹ chung", v -> ((MainActivity) requireActivity()).showLedgerPicker());
        row(b.settings, R.drawable.ic_settings, "Cài đặt", "Tên, thông báo, quyền AI, đăng xuất", v -> nav().navigate(R.id.settingsFragment));
        b.account.setOnClickListener(v -> nav().navigate(R.id.settingsFragment));
        notifications.unreadCount().observe(getViewLifecycleOwner(), n -> {
            boolean any = n != null && n > 0;
            vn.linhdo.qlct.ui.common.Ui.visible(b.notifications.badge, any);
            if (any) b.notifications.badge.setText(n > 99 ? "99+" : String.valueOf(n));
        });
        executors.io(() -> {
            try {
                vn.linhdo.qlct.data.model.Profile p = profiles.me(false);
                executors.main(() -> {
                    if (b == null || p == null) return;
                    String name = p.displayName == null || p.displayName.isEmpty() ? "Bạn" : p.displayName;
                    b.accountName.setText(name);
                    b.accountEmail.setText(p.email);
                    b.accountAvatar.setText(name.substring(0, 1).toUpperCase());
                });
            } catch (vn.linhdo.qlct.core.ApiException ignored) {
                // Thẻ tài khoản chỉ để hiển thị; lỗi mạng thì để trống.
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private static void row(ItemMoreRowBinding r, int icon, String title, String subtitle, View.OnClickListener onClick) {
        r.icon.setImageResource(icon);
        r.title.setText(title);
        r.subtitle.setText(subtitle);
        r.row.setOnClickListener(onClick);
    }

    private NavController nav() {
        return NavHostFragment.findNavController(this);
    }
}
