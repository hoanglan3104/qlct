package vn.hoanglan.qlct.push;

import android.util.Log;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.BuildConfig;
import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.core.AppExecutors;
import vn.hoanglan.qlct.data.remote.TokenStore;
import vn.hoanglan.qlct.data.repo.NotificationRepository;

/**
 * Gửi token FCM của máy lên server sau khi đăng nhập và mỗi khi token đổi (DESIGN mục 7).
 * Build không có google-services.json thì tắt push, app vẫn chạy (thông báo vẫn xem được trong app).
 */
@Singleton
public class PushRegistrar {
    private static final String TAG = "PushRegistrar";
    private final NotificationRepository notifications;
    private final TokenStore tokens;
    private final AppExecutors executors;
    private volatile String lastToken;

    @Inject
    public PushRegistrar(NotificationRepository notifications, TokenStore tokens, AppExecutors executors) {
        this.notifications = notifications;
        this.tokens = tokens;
        this.executors = executors;
    }

    public static boolean available(android.content.Context context) {
        return BuildConfig.FCM_ENABLED && !FirebaseApp.getApps(context).isEmpty();
    }

    public void register(android.content.Context context) {
        if (!available(context) || !tokens.isSignedIn()) return;
        FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(this::send)
                .addOnFailureListener(e -> Log.w(TAG, "Không lấy được token FCM", e));
    }

    public void send(String token) {
        lastToken = token;
        if (!tokens.isSignedIn()) return;
        executors.io(() -> {
            try {
                notifications.registerToken(token);
            } catch (ApiException e) {
                Log.w(TAG, "Không gửi được token lên server: " + e.getMessage());
            }
        });
    }

    public String lastToken() {
        return lastToken;
    }
}
