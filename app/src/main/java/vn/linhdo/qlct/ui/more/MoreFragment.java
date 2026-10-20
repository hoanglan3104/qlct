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
import vn.linhdo.qlct.ui.main.MainActivity;

/** Tab Khác: ngân sách, so sánh giá & lộ trình, thông báo, cài đặt. */
@AndroidEntryPoint
public class MoreFragment extends Fragment {
    @Inject
    NotificationRepository notifications;

    private FragmentMoreBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentMoreBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        b.budget.setOnClickListener(v -> nav().navigate(R.id.budgetFragment));
        b.shopping.setOnClickListener(v -> nav().navigate(R.id.shoppingFragment));
        b.notifications.setOnClickListener(v -> nav().navigate(R.id.notificationsFragment));
        b.settings.setOnClickListener(v -> nav().navigate(R.id.settingsFragment));
        b.switchLedger.setOnClickListener(v -> ((MainActivity) requireActivity()).showLedgerPicker());
        notifications.unreadCount().observe(getViewLifecycleOwner(), n ->
                b.notifications.setText(n != null && n > 0 ? "Thông báo (" + n + " chưa đọc)" : "Thông báo"));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private NavController nav() {
        return NavHostFragment.findNavController(this);
    }
}
