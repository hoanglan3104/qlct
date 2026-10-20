package vn.linhdo.qlct.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.materialswitch.MaterialSwitch;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.BuildConfig;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.data.model.Profile;
import vn.linhdo.qlct.data.repo.AuthRepository;
import vn.linhdo.qlct.data.repo.CategoryRepository;
import vn.linhdo.qlct.data.repo.ProfileRepository;
import vn.linhdo.qlct.databinding.FragmentSettingsBinding;
import vn.linhdo.qlct.ui.common.Ui;
import vn.linhdo.qlct.ui.notification.Notifier;
import vn.linhdo.qlct.ui.notification.PushRegistrar;

/** Tên hiển thị, bật / tắt từng loại và từng kênh thông báo (F5.2 AC3), đồng ý AI (F1.2 AC2), đăng xuất. */
@AndroidEntryPoint
public class SettingsFragment extends Fragment {
    @Inject
    ProfileRepository profiles;
    @Inject
    AuthRepository auth;
    @Inject
    CategoryRepository categories;
    @Inject
    PushRegistrar push;
    @Inject
    AppExecutors executors;

    private FragmentSettingsBinding b;
    private boolean binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentSettingsBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        b.about.setText("Phiên bản " + BuildConfig.VERSION_NAME + " · máy chủ " + BuildConfig.SUPABASE_URL);
        b.pushStatus.setText(!PushRegistrar.available(requireContext())
                ? "Bản build này chưa cấu hình Firebase nên không nhận push; thông báo vẫn có trong mục Thông báo."
                : !Notifier.canPost(requireContext()) ? "Bạn chưa cấp quyền hiện thông báo cho app." : "");

        b.saveName.setOnClickListener(v -> {
            String name = b.name.getText() == null ? "" : b.name.getText().toString().trim();
            if (name.isEmpty()) return;
            run(() -> profiles.updateName(name), "Đã lưu tên.");
        });
        bindPref(b.prefBudget, "budget");
        bindPref(b.prefAnomaly, "anomaly");
        bindPref(b.prefFund, "fund_tx");
        bindPref(b.prefDigest, "monthly_digest");
        bindPref(b.prefPush, "push");
        bindPref(b.prefEmail, "email");
        b.aiConsent.setOnCheckedChangeListener((s, on) -> {
            if (!binding) run(() -> profiles.setAiConsent(on), on ? "Đã cho phép AI đọc ảnh." : "Đã tắt. Lần sau quét ảnh app sẽ hỏi lại.");
        });
        b.logout.setOnClickListener(v -> Ui.confirm(requireContext(), "Đăng xuất?", "Bạn sẽ cần đăng nhập lại để xem dữ liệu.", "Đăng xuất",
                () -> executors.io(() -> {
                    categories.invalidate();
                    auth.signOut(push.lastToken());
                })));

        executors.io(() -> {
            try {
                Profile p = profiles.me(true);
                executors.main(() -> show(p));
            } catch (ApiException e) {
                executors.main(() -> Ui.snack(b == null ? null : b.getRoot(), e.getMessage()));
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void show(Profile p) {
        if (b == null || p == null) return;
        binding = true;
        b.email.setText(p.email);
        b.name.setText(p.displayName);
        b.prefBudget.setChecked(p.pref("budget"));
        b.prefAnomaly.setChecked(p.pref("anomaly"));
        b.prefFund.setChecked(p.pref("fund_tx"));
        b.prefDigest.setChecked(p.pref("monthly_digest"));
        b.prefPush.setChecked(p.pref("push"));
        b.prefEmail.setChecked(p.pref("email"));
        b.aiConsent.setChecked(p.aiConsentAt != null);
        binding = false;
    }

    private void bindPref(MaterialSwitch sw, String key) {
        sw.setOnCheckedChangeListener((s, on) -> {
            if (!binding) run(() -> profiles.updatePref(key, on), null);
        });
    }

    private interface Task {
        void run() throws ApiException;
    }

    private void run(Task task, String success) {
        executors.io(() -> {
            try {
                task.run();
                if (success != null) executors.main(() -> Ui.snack(b == null ? null : b.getRoot(), success));
            } catch (ApiException e) {
                executors.main(() -> Ui.snack(b == null ? null : b.getRoot(), e.getMessage()));
            }
        });
    }
}
