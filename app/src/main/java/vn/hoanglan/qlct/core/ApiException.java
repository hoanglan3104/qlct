package vn.hoanglan.qlct.core;

/**
 * Lỗi khi gọi Supabase, đã dịch sang câu tiếng Việt hiển thị được cho người dùng.
 */
public class ApiException extends Exception {
    /** HTTP status; 0 = không kết nối được (NFR-7). */
    public final int status;
    /** Mã lỗi máy đọc được: mã Postgres ("42501"), mã Edge Function ("consent_required"), "network"… */
    public final String code;

    public ApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ApiException network() {
        return new ApiException(0, "network", "Không có kết nối mạng. Kiểm tra mạng rồi thử lại.");
    }

    public boolean isNetwork() {
        return status == 0;
    }

    /** Giao dịch đã bị người khác sửa trước (DESIGN D8). */
    public static class ConflictException extends ApiException {
        public ConflictException() {
            super(409, "version_conflict", "Giao dịch đã được người khác cập nhật. Dữ liệu mới đã được tải lại.");
        }
    }
}
