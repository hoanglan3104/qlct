package vn.linhdo.qlct.data.repo;

import com.google.gson.JsonObject;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.data.remote.Supabase;
import vn.linhdo.qlct.data.remote.TokenStore;

/** Đăng ký / đăng nhập / đăng xuất bằng email + mật khẩu (REQUIREMENTS F0.1). */
@Singleton
public class AuthRepository {
    private final Supabase supabase;
    private final TokenStore tokens;
    private final LedgerRepository ledgers;
    private final NotificationRepository notifications;

    @Inject
    public AuthRepository(Supabase supabase, TokenStore tokens, LedgerRepository ledgers, NotificationRepository notifications) {
        this.supabase = supabase;
        this.tokens = tokens;
        this.ledgers = ledgers;
        this.notifications = notifications;
    }

    public boolean isSignedIn() {
        return tokens.isSignedIn();
    }

    public String userId() {
        return tokens.userId();
    }

    public void signUp(String displayName, String email, String password) throws ApiException {
        JsonObject data = new JsonObject();
        data.addProperty("display_name", displayName);
        JsonObject body = new JsonObject();
        body.addProperty("email", email);
        body.addProperty("password", password);
        body.add("data", data);
        JsonObject res = supabase.signUp(body);
        if (!res.has("access_token")) {
            // Project bật xác nhận email: chưa có phiên cho tới khi người dùng bấm link trong email.
            throw new ApiException(200, "email_confirmation_required",
                    "Đã tạo tài khoản. Hãy mở email để xác nhận rồi đăng nhập.");
        }
        saveSession(res);
    }

    public void signIn(String email, String password) throws ApiException {
        JsonObject body = new JsonObject();
        body.addProperty("email", email);
        body.addProperty("password", password);
        saveSession(supabase.token("password", body));
    }

    /** Đăng xuất: gỡ token push của máy này trước, rồi xoá phiên cục bộ. */
    public void signOut(String pushToken) {
        if (pushToken != null) notifications.unregisterToken(pushToken);
        supabase.logout();
        tokens.clear();
        ledgers.clearSelection();
    }

    private void saveSession(JsonObject res) {
        JsonObject user = res.getAsJsonObject("user");
        long expiresAt = res.has("expires_at")
                ? res.get("expires_at").getAsLong()
                : System.currentTimeMillis() / 1000 + res.get("expires_in").getAsLong();
        tokens.save(res.get("access_token").getAsString(), res.get("refresh_token").getAsString(), expiresAt,
                user.get("id").getAsString(), user.get("email").getAsString());
    }
}
