package vn.linhdo.qlct.data.remote;

import java.io.IOException;

import javax.inject.Inject;
import javax.inject.Singleton;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;
import vn.linhdo.qlct.BuildConfig;

/**
 * Gắn {@code apikey} và JWT người dùng vào mọi request tới Supabase (DESIGN D11). Token sắp hết hạn
 * thì làm mới trước khi gửi, vì Storage trả 400 (không phải 401) cho JWT hết hạn.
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
        Request.Builder builder = chain.request().newBuilder().header("apikey", BuildConfig.SUPABASE_ANON_KEY);
        String token = store.accessToken();
        if (token != null && !store.isFresh(60)) {
            String refreshed = refresher.refresh(token);
            if (refreshed != null) token = refreshed;
        }
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        } else if (BuildConfig.SUPABASE_ANON_KEY.startsWith("eyJ")) {
            // Anon key kiểu JWT (legacy) được dùng làm Bearer cho request chưa đăng nhập.
            builder.header("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY);
        }
        return chain.proceed(builder.build());
    }
}
