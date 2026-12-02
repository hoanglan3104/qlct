package vn.hoanglan.qlct.data.remote;

import java.io.IOException;

import javax.inject.Inject;
import javax.inject.Singleton;

import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;
import vn.hoanglan.qlct.BuildConfig;

/**
 * Gắn {@code apikey} và JWT người dùng vào mọi request tới Supabase (DESIGN D11).
 * Hỗ trợ chuyển hướng máy chủ động theo cấu hình Cloud (Remote Config).
 */
@Singleton
public class AuthInterceptor implements Interceptor {
    private final TokenStore store;
    private final TokenRefresher refresher;

    @Inject
    public AuthInterceptor(TokenStore store, TokenRefresher refresher) {
        this.store = store;
        this.refresher = refresher;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request original = chain.request();
        Request.Builder builder = original.newBuilder();

        // Tự động chuyển hướng Host nếu cấu hình Supabase URL trên Cloud thay đổi
        String currentBase = RemoteConfig.getSupabaseUrl();
        String defaultBase = BuildConfig.SUPABASE_URL.replaceAll("/+$", "");
        if (!currentBase.equalsIgnoreCase(defaultBase)) {
            HttpUrl newBase = HttpUrl.parse(currentBase);
            if (newBase != null) {
                HttpUrl newUrl = original.url().newBuilder()
                        .scheme(newBase.scheme())
                        .host(newBase.host())
                        .port(newBase.port())
                        .build();
                builder.url(newUrl);
            }
        }

        // Ưu tiên Anon Key từ Cloud nếu có thay đổi
        String anonKey = RemoteConfig.getSupabaseAnonKey();
        builder.header("apikey", anonKey);

        String token = store.accessToken();
        if (token != null && !store.isFresh(60)) {
            String refreshed = refresher.refresh(token);
            if (refreshed != null) token = refreshed;
        }
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        } else if (anonKey.startsWith("eyJ")) {
            builder.header("Authorization", "Bearer " + anonKey);
        }
        return chain.proceed(builder.build());
    }
}
