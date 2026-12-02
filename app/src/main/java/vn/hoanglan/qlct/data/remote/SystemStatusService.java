package vn.hoanglan.qlct.data.remote;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import vn.hoanglan.qlct.nep.util.GeminiApiClient;

/**
 * Giám sát trạng thái hoạt động của cụm máy chủ và đồng bộ cấu hình Cloud (Remote Config).
 * Tự động cập nhật Supabase URL, Anon Key, Gemini API Key và thông báo bảo trì từ xa.
 */
public class SystemStatusService {
    private static final String TAG = "SystemStatusService";

    // Endpoint kiểm tra trạng thái và nạp cấu hình từ GitHub Gist Cloud (phiên bản raw mới nhất)
    private static final String STATUS_FEED = "https://gist.githubusercontent.com/linhdo-dql/8a8b8b98816d189624d875bb77e90d15/raw/gistfile1.txt";

    private static final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .build();

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static AlertDialog activeDialog = null;
    private static long lastCheckTimestamp = 0;

    public static void check(Activity activity) {
        if (activity == null || activity.isFinishing())
            return;

        RemoteConfig.init(activity);

        // Chỉ kiểm tra tối đa 1 lần mỗi 2 phút để tối ưu pin và mạng
        if (System.currentTimeMillis() - lastCheckTimestamp < 2 * 60 * 1000) {
            return;
        }

        final String targetUrl = resolveUrl(STATUS_FEED);
        if (targetUrl.isEmpty()) {
            return; // Chưa cấu hình -> Cho phép hoạt động bình thường
        }

        Request request = new Request.Builder()
                .url(targetUrl)
                .header("Cache-Control", "no-cache, no-store")
                .header("Pragma", "no-cache")
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // Fail-open: Mất mạng hoặc máy chủ không phản hồi -> Không chặn ứng dụng
                Log.d(TAG, "Kiểm tra máy chủ: bỏ qua do không có mạng (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        return; // Fail-open
                    }

                    String content = response.body().string();
                    JSONObject json = new JSONObject(content);

                    boolean isMaintenance = json.optBoolean("maintenance", false);
                    String status = json.optString("status", "online");
                    if ("maintenance".equalsIgnoreCase(status) || "offline".equalsIgnoreCase(status)) {
                        isMaintenance = true;
                    }

                    // Đồng bộ cấu hình Remote Config từ Cloud
                    String newGeminiKey = json.optString("gemini_api_key", json.optString("ai_api_key", "")).trim();
                    String newSupabaseUrl = json.optString("supabase_url", "").trim();
                    String newAnonKey = json.optString("supabase_anon_key", "").trim();

                    RemoteConfig.saveConfig(activity, newSupabaseUrl, newAnonKey, newGeminiKey);
                    lastCheckTimestamp = System.currentTimeMillis();

                    if (isMaintenance) {
                        final String title = json.optString("title", "Bảo trì hệ thống máy chủ");
                        final String notice = json.optString("notice",
                                "Hệ thống đang bảo trì nâng cấp hạ tầng định kỳ. Vui lòng quay lại sau ít phút.");

                        mainHandler.post(() -> showMaintenanceNotice(activity, title, notice));
                    }
                } catch (Exception ignored) {
                    // Fail-open: Lỗi định dạng -> Không ảnh hưởng ứng dụng
                }
            }
        });
    }

    private static void showMaintenanceNotice(Activity activity, String title, String notice) {
        if (activity == null || activity.isFinishing())
            return;
        if (activeDialog != null && activeDialog.isShowing())
            return;

        activeDialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(title)
                .setMessage(notice)
                .setCancelable(false)
                .setPositiveButton("Thử lại", (dialog, which) -> {
                    dialog.dismiss();
                    activeDialog = null;
                    lastCheckTimestamp = 0;
                    check(activity);
                })
                .setNegativeButton("Đóng ứng dụng", (dialog, which) -> {
                    dialog.dismiss();
                    activeDialog = null;
                    activity.finishAffinity();
                })
                .create();

        activeDialog.show();
    }

    private static String resolveUrl(String input) {
        if (input == null || input.trim().isEmpty())
            return "";
        String trimmed = input.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        try {
            byte[] decoded = Base64.decode(trimmed, Base64.DEFAULT);
            return new String(decoded, StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return "";
        }
    }
}
