package vn.hoanglan.qlct.data.remote;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * Lưu phiên đăng nhập (access token, refresh token) trong SharedPreferences chế độ private.
 * DESIGN D11 ghi nhận đây là đánh đổi chấp nhận được cho bài tập lớn (không mã hoá bằng Keystore).
 */
@Singleton
public class TokenStore {
    private static final String PREFS = "session";
    private final SharedPreferences prefs;
    private final MutableLiveData<Boolean> signedOut = new MutableLiveData<>(false);

    @Inject
    public TokenStore(@ApplicationContext Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized void save(String accessToken, String refreshToken, long expiresAtEpochSec, String userId, String email) {
        prefs.edit()
                .putString("access_token", accessToken)
                .putString("refresh_token", refreshToken)
                .putLong("expires_at", expiresAtEpochSec)
                .putString("user_id", userId)
                .putString("email", email)
                .apply();
        signedOut.postValue(false);
    }

    public synchronized String accessToken() {
        return prefs.getString("access_token", null);
    }

    public synchronized String refreshToken() {
        return prefs.getString("refresh_token", null);
    }

    public synchronized long expiresAt() {
        return prefs.getLong("expires_at", 0);
    }

    public synchronized String userId() {
        return prefs.getString("user_id", null);
    }

    public synchronized String email() {
        return prefs.getString("email", null);
    }

    public boolean isSignedIn() {
        return accessToken() != null && refreshToken() != null;
    }

    /** Token còn hạn ít nhất {@code marginSec} giây. */
    public boolean isFresh(long marginSec) {
        return expiresAt() - System.currentTimeMillis() / 1000 > marginSec;
    }

    public synchronized void clear() {
        prefs.edit().clear().apply();
        signedOut.postValue(true);
    }

    /** true khi phiên bị xoá (đăng xuất hoặc refresh token hết hạn) — MainActivity quay về màn đăng nhập. */
    public LiveData<Boolean> signedOut() {
        return signedOut;
    }
}
