package vn.hoanglan.qlct.data.remote;

import javax.inject.Inject;
import javax.inject.Singleton;

import okhttp3.Authenticator;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.Route;

/** Gặp 401 → làm mới token một lần rồi gửi lại request (DESIGN D11). */
@Singleton
public class TokenAuthenticator implements Authenticator {
    private final TokenStore store;
    private final TokenRefresher refresher;

    @Inject
    public TokenAuthenticator(TokenStore store, TokenRefresher refresher) {
        this.store = store;
        this.refresher = refresher;
    }

    @Override
    public Request authenticate(Route route, Response response) {
        if (response.priorResponse() != null) return null; // đã thử lại một lần
        if (store.refreshToken() == null) return null;
        String header = response.request().header("Authorization");
        String used = header != null && header.startsWith("Bearer ") ? header.substring(7) : null;
        String fresh = refresher.refresh(used);
        if (fresh == null) return null;
        return response.request().newBuilder().header("Authorization", "Bearer " + fresh).build();
    }
}
