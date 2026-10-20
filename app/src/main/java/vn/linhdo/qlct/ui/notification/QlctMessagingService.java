package vn.linhdo.qlct.ui.notification;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Nhận push từ Edge Function dispatch-notification. Khi app đang mở, FCM không tự hiện thông báo
 * nên tự hiện ở đây; khi app đóng, hệ thống hiện từ phần "notification" của message (F5.2 AC1).
 */
@AndroidEntryPoint
public class QlctMessagingService extends FirebaseMessagingService {
    @Inject
    PushRegistrar registrar;

    @Override
    public void onNewToken(@NonNull String token) {
        registrar.send(token);
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        RemoteMessage.Notification n = message.getNotification();
        String id = message.getData().get("notification_id");
        if (n != null) Notifier.show(this, id, n.getTitle(), n.getBody());
    }
}
