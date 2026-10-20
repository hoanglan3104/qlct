package vn.linhdo.qlct.ui.scan;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.databinding.FragmentScanBinding;
import vn.linhdo.qlct.ui.common.Ui;

/**
 * Ghi giao dịch bằng ảnh: hóa đơn, bill chuyển khoản (AI đọc — F1.2) hoặc ảnh sản phẩm (nhập giá tay — F1.3).
 * Dùng ứng dụng camera của hệ thống thay cho CameraX: ít code hơn, không cần quyền CAMERA.
 */
@AndroidEntryPoint
public class ScanFragment extends Fragment {
    private FragmentScanBinding b;
    private ScanViewModel vm;
    private String kind;
    private Uri captureUri;

    private final ActivityResultLauncher<Uri> takePicture = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), ok -> {
                if (Boolean.TRUE.equals(ok) && captureUri != null) onImage(captureUri);
            });
    private final ActivityResultLauncher<PickVisualMediaRequest> pickImage = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) onImage(uri);
            });
    /** Máy chưa có Photo Picker (Android ≤ 12 chưa cập nhật): trình chọn tệp cũ chọn ảnh không ổn định → dùng GET_CONTENT. */
    private final ActivityResultLauncher<String> getImage = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) onImage(uri);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentScanBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(ScanViewModel.class);
        kind = requireArguments().getString("kind", "receipt");
        vm.setKind(kind);
        if (state != null) captureUri = state.getParcelable("captureUri");

        b.guide.setText(guide(kind));
        b.camera.setOnClickListener(v -> capture());
        b.gallery.setOnClickListener(v -> {
            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(requireContext())) {
                pickImage.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
            } else {
                getImage.launch("image/*");
            }
        });

        // Mở từ sheet Thêm giao dịch (tab Hóa đơn): bấm sẵn Chụp ảnh / Chọn ảnh một lần (docs/ui-upgrade).
        String launch = requireArguments().getString("launch");
        if (state == null && launch != null) {
            requireArguments().remove("launch");
            view.post(() -> {
                if (b == null) return;
                if ("camera".equals(launch)) b.camera.performClick();
                else if ("gallery".equals(launch)) b.gallery.performClick();
            });
        }

        vm.busy().observe(getViewLifecycleOwner(), busy -> {
            Ui.visible(b.progress, busy);
            b.camera.setEnabled(!busy);
            b.gallery.setEnabled(!busy);
        });
        vm.status().observe(getViewLifecycleOwner(), b.status::setText);
        vm.needConsent().observe(getViewLifecycleOwner(), e -> {
            if (e.take() != null) askConsent();
        });
        vm.manualFallback().observe(getViewLifecycleOwner(), r -> {
            Ui.visible(b.manual, r != null);
            if (r != null) b.manual.setOnClickListener(v -> openForm(r));
        });
        vm.done().observe(getViewLifecycleOwner(), e -> {
            ScanViewModel.Result r = e.take();
            if (r != null) openForm(r);
        });
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (captureUri != null) outState.putParcelable("captureUri", captureUri);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void capture() {
        File dir = new File(requireContext().getCacheDir(), "captures");
        if (!dir.exists() && !dir.mkdirs()) {
            Ui.snack(b.getRoot(), "Không tạo được file tạm cho ảnh.");
            return;
        }
        File file = new File(dir, "capture-" + System.currentTimeMillis() + ".jpg");
        captureUri = FileProvider.getUriForFile(requireContext(), requireContext().getPackageName() + ".files", file);
        takePicture.launch(captureUri);
    }

    private void onImage(Uri uri) {
        b.preview.setImageTintList(null);
        b.preview.setImageURI(uri);
        vm.process(uri);
    }

    private void askConsent() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Gửi ảnh cho AI đọc?")
                .setMessage("Để tự điền giao dịch, ảnh sẽ được gửi tới dịch vụ AI bên ngoài (OpenAI) để đọc chữ. "
                        + "Ảnh bill chuyển khoản có thể chứa số tài khoản — app chỉ lưu 4 số cuối vào giao dịch, "
                        + "ảnh gốc chỉ thành viên của sổ này xem được.\n\nBạn có thể tắt lại trong Cài đặt.")
                .setNegativeButton("Không, nhập tay", (d, w) -> {
                    ScanViewModel.Result r = vm.pendingManual();
                    if (r != null) openForm(r);
                    else Ui.snack(b.getRoot(), "Bạn vẫn có thể nhập tay bằng nút Thêm.");
                })
                .setPositiveButton("Đồng ý", (d, w) -> vm.giveConsent())
                .show();
    }

    private void openForm(ScanViewModel.Result r) {
        Bundle args = new Bundle();
        args.putString("title", r.extractionJson != null ? "Xác nhận giao dịch" : "Thêm khoản chi");
        args.putString("type", "expense");
        args.putString("source", r.source);
        args.putString("attachmentId", r.attachmentId);
        args.putString("attachmentPath", r.attachmentPath);
        args.putString("extractionJson", r.extractionJson);
        NavHostFragment.findNavController(this).navigate(R.id.transactionFormFragment, args);
    }

    private static String guide(String kind) {
        switch (kind) {
            case "transfer_slip":
                return "Chụp màn hình xác nhận chuyển khoản của app ngân hàng / ví, hoặc chọn ảnh chụp màn hình có sẵn. "
                        + "AI sẽ điền số tiền, ngày giờ, người nhận và nội dung chuyển khoản.";
            case "product_photo":
                return "Chụp món hàng không có hóa đơn. Sau đó nhập tên, giá và cửa hàng — giá sẽ được dùng để so sánh giữa các cửa hàng.";
            case "auto":
                return "Chụp hoặc chọn ảnh hóa đơn hay bill chuyển khoản — AI tự nhận loại ảnh và điền sẵn giao dịch. "
                        + "Bạn kiểm tra lại trước khi lưu.";
            default:
                return "Chụp thẳng, đủ sáng, thấy rõ dòng tổng tiền. AI sẽ điền số tiền, ngày, cửa hàng và từng món — "
                        + "bạn kiểm tra lại trước khi lưu.";
        }
    }
}
