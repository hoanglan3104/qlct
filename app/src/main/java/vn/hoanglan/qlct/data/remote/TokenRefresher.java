package vn.hoanglan.qlct.data.remote;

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
import vn.hoanglan.qlct.BuildConfig;

/**
 * Làm mới access token bằng refresh token (POST /auth/v1/token?grant_type=refresh_token).
 * Dùng OkHttpClient riêng không có interceptor / authenticator để không gọi đệ quy.
 */
@Singleton
public class TokenRefresher {
    private static final MediaType JSON = MediaType.get("application/json");
    private final TokenStore store;
    private final OkHttpClient bare = new OkHttpClient();
    private final String defaultBaseUrl;
    private final String defaultAnonKey;

    @Inject
    public TokenRefresher(TokenStore store) {
        this(store, BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY);
    }

    /** Cho unit test trỏ vào server giả. */
    TokenRefresher(TokenStore store, String baseUrl, String anonKey) {
        this.store = store;
        this.defaultBaseUrl = baseUrl;
        this.defaultAnonKey = anonKey;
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

        String activeBaseUrl = RemoteConfig.getSupabaseUrl();
        if (activeBaseUrl == null || activeBaseUrl.isEmpty()) {
            activeBaseUrl = defaultBaseUrl;
        }
        String activeAnonKey = RemoteConfig.getSupabaseAnonKey();
        if (activeAnonKey == null || activeAnonKey.isEmpty()) {
            activeAnonKey = defaultAnonKey;
        }

        JsonObject body = new JsonObject();
        body.addProperty("refresh_token", refreshToken);
        Request request = new Request.Builder()
                .url(activeBaseUrl + "/auth/v1/token?grant_type=refresh_token")
                .header("apikey", activeAnonKey)
                .post(RequestBody.create(body.toString(), JSON))
                .build();
        try (Response response = bare.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                if (response.code() == 400 || response.code() == 401) {
                    store.clear();
                }
                return null;
            }
            if (response.body() == null) return null;
            JsonObject json = JsonParser.parseString(response.body().string()).getAsJsonObject();
            String newAccess = json.get("access_token").getAsString();
            String newRefresh = json.get("refresh_token").getAsString();
            long expiresAt = json.has("expires_at") ? json.get("expires_at").getAsLong() : (System.currentTimeMillis() / 1000 + 3600);
            JsonObject user = json.has("user") && !json.get("user").isJsonNull() ? json.getAsJsonObject("user") : null;
            String userId = user != null && user.has("id") ? user.get("id").getAsString() : store.userId();
            String email = user != null && user.has("email") && !user.get("email").isJsonNull() ? user.get("email").getAsString() : store.email();
            store.save(newAccess, newRefresh, expiresAt, userId, email);
            return newAccess;
        } catch (IOException e) {
            return null;
        }
    }
}
