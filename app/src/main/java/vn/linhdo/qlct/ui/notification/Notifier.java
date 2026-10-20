package vn.linhdo.qlct.ui.notification;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import vn.linhdo.qlct.R;
import vn.linhdo.qlct.ui.main.MainActivity;

/** Kênh và hiển thị thông báo trên thanh trạng thái (REQUIREMENTS F5.2 AC1). */
public final class Notifier {
    public static final String CHANNEL_ID = "alerts";

    private Notifier() {}

    public static void createChannel(Context context) {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Cảnh báo chi tiêu", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Vượt ngân sách, chi tiêu bất thường, giao dịch mới trong quỹ chung");
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    public static boolean canPost(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public static void show(Context context, String id, String title, String body) {
        if (!canPost(context)) return;
        Intent open = new Intent(context, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_NOTIFICATIONS, true);
        PendingIntent pending = PendingIntent.getActivity(context, id == null ? 0 : id.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH);
        try {
            NotificationManagerCompat.from(context).notify(id == null ? (int) System.currentTimeMillis() : id.hashCode(), builder.build());
        } catch (SecurityException ignored) {
            // người dùng thu hồi quyền giữa chừng
        }
    }
}
