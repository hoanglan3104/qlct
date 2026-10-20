package vn.linhdo.qlct.data.remote;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;

import javax.inject.Inject;
import javax.inject.Singleton;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import vn.linhdo.qlct.BuildConfig;

/**
 * Làm mới access token bằng refresh token (POST /auth/v1/token?grant_type=refresh_token).
 * Dùng OkHttpClient riêng không có interceptor / authenticator để không gọi đệ quy.
 */
@Singleton
public class TokenRefresher {
    private static final MediaType JSON = MediaType.get("application/json");
    private final TokenStore store;
    private final OkHttpClient bare = new OkHttpClient();
    private final String baseUrl;
    private final String anonKey;

    @Inject
    public TokenRefresher(TokenStore store) {
        this(store, BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY);
    }

    /** Cho unit test trỏ vào server giả. */
    TokenRefresher(TokenStore store, String baseUrl, String anonKey) {
        this.store = store;
        this.baseUrl = baseUrl;
        this.anonKey = anonKey;
    }

    /**
     * @param staleToken access token mà request vừa dùng; nếu luồng khác đã làm mới rồi thì trả token mới luôn
     * @return access token mới, hoặc null nếu phiên đã hết (đã xoá phiên)
     */
    public synchronized String refresh(String staleToken) {
        String current = store.accessToken();
        if (current != null && !current.equals(staleToken) && store.isFresh(30)) return current;

        String refreshToken = store.refreshToken();
        if (refreshToken == null) return null;

        JsonObject body = new JsonObject();
        body.addProperty("refresh_token", refreshToken);
        Request request = new Request.Builder()
                .url(baseUrl + "/auth/v1/token?grant_type=refresh_token")
                .header("apikey", anonKey)
                .post(RequestBody.create(body.toString(), JSON))
                .build();
        try (Response response = bare.newCall(request).execute()) {
            String text = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful()) {
                // 400/401: refresh token hết hạn hoặc đã bị thu hồi → buộc đăng nhập lại.
                if (response.code() == 400 || response.code() == 401) store.clear();
                return null;
            }
            JsonObject json = JsonParser.parseString(text).getAsJsonObject();
            String access = json.get("access_token").getAsString();
            JsonObject user = json.getAsJsonObject("user");
            store.save(access, json.get("refresh_token").getAsString(), json.get("expires_at").getAsLong(),
                    user.get("id").getAsString(), user.has("email") && !user.get("email").isJsonNull() ? user.get("email").getAsString() : store.email());
            return access;
        } catch (IOException e) {
            return null; // mất mạng: giữ phiên, request gốc sẽ báo lỗi mạng
        }
    }
}
