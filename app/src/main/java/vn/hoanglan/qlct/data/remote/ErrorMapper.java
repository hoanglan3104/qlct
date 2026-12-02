package vn.hoanglan.qlct.data.remote;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import vn.hoanglan.qlct.core.ApiException;

/**
 * Dịch lỗi của các dịch vụ Supabase sang câu tiếng Việt. Thông báo do chính SQL của dự án raise đã là
 * tiếng Việt (ví dụ "Mã mời không hợp lệ hoặc đã hết hạn") thì giữ nguyên; lỗi hệ thống tiếng Anh thì
 * thay bằng câu chung theo mã lỗi.
 */
public final class ErrorMapper {
    private ErrorMapper() {}

    public static ApiException map(int status, String body) {
        JsonObject json = null;
        try {
            JsonElement el = JsonParser.parseString(body == null ? "" : body);
            if (el.isJsonObject()) json = el.getAsJsonObject();
        } catch (RuntimeException ignored) {
            // không phải JSON
        }

        String code = firstString(json, "error_code", "code", "error");
        String message = firstString(json, "message", "msg", "error_description");
        if (code == null) code = Integer.toString(status);

        // Edge Function của dự án luôn trả { error, message } tiếng Việt.
        if (message != null && looksVietnamese(message)) return new ApiException(status, code, message);

        return new ApiException(status, code, describe(status, code, message));
    }

    static String describe(int status, String code, String message) {
        switch (code) {
            case "invalid_credentials":
            case "invalid_grant":
                return "Email hoặc mật khẩu không đúng.";
            case "user_already_exists":
            case "email_exists":
                return "Email đã được sử dụng.";
            case "weak_password":
                return "Mật khẩu quá yếu, cần ít nhất 6 ký tự.";
            case "email_address_invalid":
            case "validation_failed":
                return "Email không hợp lệ.";
            case "over_request_rate_limit":
            case "over_email_send_rate_limit":
                return "Thao tác quá nhanh, hãy thử lại sau ít phút.";
            case "42501":
                return "Bạn không có quyền thực hiện thao tác này.";
            case "23505":
                return "Dữ liệu này đã tồn tại.";
            case "23503":
                return "Dữ liệu liên quan không còn tồn tại.";
            case "23514":
            case "23502":
            case "22P02":
            case "22023":
                return "Dữ liệu không hợp lệ.";
            case "PGRST301":
            case "PGRST302":
                return "Phiên đăng nhập đã hết hạn, hãy đăng nhập lại.";
            default:
                break;
        }
        if (message != null && message.contains("User already registered")) return "Email đã được sử dụng.";
        if (status == 401 || status == 403) return "Bạn không có quyền thực hiện thao tác này.";
        if (status == 404) return "Không tìm thấy dữ liệu.";
        if (status >= 500) return "Máy chủ đang gặp lỗi, hãy thử lại sau.";
        return "Không thực hiện được yêu cầu (" + status + ").";
    }

    private static boolean looksVietnamese(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 127) return true;
        }
        return false;
    }

    private static String firstString(JsonObject json, String... keys) {
        if (json == null) return null;
        for (String k : keys) {
            JsonElement v = json.get(k);
            if (v != null && v.isJsonPrimitive()) return v.getAsString();
        }
        return null;
    }
}
