package vn.linhdo.qlct.ui.scan;

import android.app.Application;
import android.net.Uri;

import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.Gson;

import java.io.IOException;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.Event;
import vn.linhdo.qlct.core.ImageCompressor;
import vn.linhdo.qlct.data.model.Attachment;
import vn.linhdo.qlct.data.model.Extraction;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.repo.AttachmentRepository;
import vn.linhdo.qlct.data.repo.LedgerRepository;
import vn.linhdo.qlct.data.repo.ProfileRepository;
import vn.linhdo.qlct.data.repo.ScanRepository;

/**
 * Ảnh → nén → upload → AI đọc → bản nháp (DESIGN 6.1, REQUIREMENTS F1.2, F1.3). Không lưu giao dịch ở đây.
 */
@HiltViewModel
public class ScanViewModel extends AndroidViewModel {
    /** Kết quả để mở màn xác nhận. */
    public static final class Result {
        public String attachmentId;
        public String attachmentPath;
        public String source;
        /** null = nhập tay (ảnh sản phẩm, hoặc AI không đọc được). */
        public String extractionJson;
    }

    private final ScanRepository scan;
    private final AttachmentRepository attachments;
    private final ProfileRepository profiles;
    private final LedgerRepository ledgers;
    private final AppExecutors executors;

    private final MutableLiveData<String> status = new MutableLiveData<>("");
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Boolean>> needConsent = new MutableLiveData<>();
    private final MutableLiveData<Event<Result>> done = new MutableLiveData<>();
    private final MutableLiveData<Result> manualFallback = new MutableLiveData<>();

    private String kind;
    private Uri pendingUri;
    /** Ảnh đã upload nhưng server báo chưa đồng ý AI — đồng ý xong đọc lại luôn, không upload lần nữa. */
    private Attachment pendingAttachment;

    @Inject
    public ScanViewModel(Application app, ScanRepository scan, AttachmentRepository attachments, ProfileRepository profiles,
                         LedgerRepository ledgers, AppExecutors executors) {
        super(app);
        this.scan = scan;
        this.attachments = attachments;
        this.profiles = profiles;
        this.ledgers = ledgers;
        this.executors = executors;
    }

    public LiveData<String> status() { return status; }
    public LiveData<Boolean> busy() { return busy; }
    public LiveData<Event<Boolean>> needConsent() { return needConsent; }
    public LiveData<Event<Result>> done() { return done; }
    /** Có giá trị khi AI không đọc được: cho chuyển sang nhập tay mà không mất ảnh (F1.2 AC6). */
    public LiveData<Result> manualFallback() { return manualFallback; }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public boolean usesAi() {
        return !"product_photo".equals(kind);
    }

    /** "auto" = để AI tự nhận hóa đơn hay bill (F1.2 AC1); ảnh lưu tạm với loại "receipt". */
    private String attachmentKind() {
        return "auto".equals(kind) ? "receipt" : kind;
    }

    private String kindHint() {
        return "auto".equals(kind) ? null : kind;
    }

    public void process(Uri uri) {
        pendingUri = uri;
        pendingAttachment = null;
        manualFallback.setValue(null);
        busy.setValue(true);
        status.setValue("Đang kiểm tra…");
        executors.io(() -> {
            try {
                if (usesAi() && !profiles.hasAiConsent()) {
                    busy.postValue(false);
                    status.postValue("");
                    needConsent.postValue(new Event<>(true));
                    return;
                }
                run(uri);
            } catch (ApiException e) {
                fail(e.getMessage());
            }
        });
    }

    /** Người dùng đồng ý gửi ảnh cho dịch vụ AI (F1.2 AC2). */
    public void giveConsent() {
        busy.setValue(true);
        executors.io(() -> {
            try {
                profiles.setAiConsent(true);
                if (pendingAttachment != null) {
                    Result r = new Result();
                    r.attachmentId = pendingAttachment.id;
                    r.attachmentPath = pendingAttachment.storagePath;
                    r.source = attachmentKind();
                    extract(pendingAttachment, r);
                } else if (pendingUri != null) {
                    run(pendingUri);
                }
            } catch (ApiException e) {
                fail(e.getMessage());
            }
        });
    }

    private void run(Uri uri) {
        Ledger ledger = ledgers.currentValue();
        if (ledger == null) {
            fail("Chưa chọn sổ.");
            return;
        }
        Result result = new Result();
        result.source = attachmentKind();
        try {
            status.postValue("Đang nén ảnh…");
            byte[] jpeg = ImageCompressor.compress(getApplication().getContentResolver(), uri);
            status.postValue("Đang tải ảnh lên (" + jpeg.length / 1024 + " KB)…");
            Attachment a = attachments.upload(ledger.id, attachmentKind(), jpeg);
            result.attachmentId = a.id;
            result.attachmentPath = a.storagePath;

            if (!usesAi()) {
                done.postValue(new Event<>(result));
                busy.postValue(false);
                return;
            }
            extract(a, result);
        } catch (IOException e) {
            fail("Không đọc được ảnh này. Hãy chọn ảnh khác.");
        } catch (ApiException e) {
            fail(e.getMessage());
        }
    }

    private void extract(Attachment a, Result result) {
        try {
            status.postValue("AI đang đọc ảnh…");
            long started = System.currentTimeMillis();
            Extraction extraction = scan.extract(a.id, kindHint());
            if (extraction.kind != null) result.source = extraction.kind;
            result.extractionJson = new Gson().toJson(extraction);
            pendingAttachment = null;
            status.postValue("Đọc xong sau " + (System.currentTimeMillis() - started) / 1000.0 + " giây");
            done.postValue(new Event<>(result));
        } catch (ApiException e) {
            if ("consent_required".equals(e.code)) {
                // Đồng ý đã bị tắt ở máy khác / trong Cài đặt: hỏi lại, giữ ảnh đã upload.
                pendingAttachment = a;
                try {
                    profiles.me(true);
                } catch (ApiException ignored) {
                    // chỉ để làm mới cache
                }
                status.postValue("");
                needConsent.postValue(new Event<>(true));
                return;
            }
            // AI không đọc được / hết lượt / lỗi / mất mạng: vẫn cho nhập tay với ảnh đã đính kèm (F1.2 AC6, NFR-7).
            manualFallback.postValue(result);
            fail(e.getMessage());
        } finally {
            busy.postValue(false);
        }
    }

    /** Từ chối đồng ý sau khi ảnh đã upload: vẫn mở form nhập tay kèm ảnh đó. */
    public Result pendingManual() {
        if (pendingAttachment == null) return null;
        Result r = new Result();
        r.attachmentId = pendingAttachment.id;
        r.attachmentPath = pendingAttachment.storagePath;
        r.source = attachmentKind();
        return r;
    }

    private void fail(String message) {
        busy.postValue(false);
        status.postValue(message);
    }
}
