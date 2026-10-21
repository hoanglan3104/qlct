package vn.linhdo.qlct.nep.ui;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.switchmaterial.SwitchMaterial;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.nep.data.Repo;

public class NotificationsActivity extends AppCompatActivity {

    private Repo repo;
    private EditText email;
    private View emailShell;
    private TextView emailError;
    private TextView thresholdTitle;
    private boolean binding;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_notifications);
        repo = Repo.get(this);

        View bar = findViewById(R.id.notifBar);
        View scroll = findViewById(R.id.notifScroll);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            bar.setPadding(bar.getPaddingLeft(), Ui.dp(this, 12) + bars.top,
                    bar.getPaddingRight(), Ui.dp(this, 12));
            scroll.setPadding(0, 0, 0, bars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(findViewById(android.R.id.content));

        findViewById(R.id.notifBack).setOnClickListener(v -> finish());

        buildNotifications();
        email = findViewById(R.id.notificationEmail);
        emailShell = findViewById(R.id.emailShell);
        emailError = findViewById(R.id.emailError);
        email.setText(repo.emailAddress);
        email.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                validateEmail(false);
            }
        });

        SwitchMaterial push = findViewById(R.id.switchPush);
        SwitchMaterial emailSwitch = findViewById(R.id.switchEmail);
        SwitchMaterial anomaly = findViewById(R.id.switchAnomaly);
        SwitchMaterial weekly = findViewById(R.id.switchWeekly);
        binding = true;
        push.setChecked(repo.pushEnabled);
        emailSwitch.setChecked(repo.emailEnabled);
        anomaly.setChecked(repo.anomalyEnabled);
        weekly.setChecked(repo.weeklyEnabled);
        binding = false;

        push.setOnCheckedChangeListener((button, checked) -> {
            if (!binding) {
                repo.setNotificationSetting("push", checked);
            }
        });
        emailSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!binding) {
                repo.setNotificationSetting("email", checked);
            }
        });
        anomaly.setOnCheckedChangeListener((button, checked) -> {
            if (!binding) {
                repo.setNotificationSetting("anomaly", checked);
            }
        });
        weekly.setOnCheckedChangeListener((button, checked) -> {
            if (!binding) {
                repo.setNotificationSetting("weekly", checked);
            }
        });

        thresholdTitle = findViewById(R.id.thresholdTitle);
        SeekBar thresholdSeek = findViewById(R.id.thresholdSeek);
        thresholdSeek.setProgress((repo.threshold - 50) / 5);
        updateThreshold(repo.threshold);
        thresholdSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = 50 + progress * 5;
                updateThreshold(value);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                // Ghi lên server một lần khi thả tay, không ghi mỗi bước kéo.
                repo.setThreshold(50 + bar.getProgress() * 5);
            }
        });

        findViewById(R.id.testNotification).setOnClickListener(v -> {
            if (validateEmail(true)) {
                repo.setEmailAddress(email.getText().toString().trim());
                Toast.makeText(this, getString(R.string.notif_test_done, repo.emailAddress),
                        Toast.LENGTH_SHORT).show();
            }
        });

    }

    private void updateThreshold(int value) {
        thresholdTitle.setText(getString(R.string.notif_threshold_title, value));
        thresholdTitle.setContentDescription(getString(R.string.notif_threshold_title, value));
    }

    private boolean validateEmail(boolean showEmpty) {
        String value = email.getText().toString().trim();
        String message = null;
        if (value.isEmpty()) {
            if (showEmpty) {
                message = getString(R.string.notif_email_invalid);
            }
        } else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(value).matches()) {
            message = getString(R.string.notif_email_invalid);
        }
        Ui.setFieldError(this, emailError, emailShell, email, message);
        return message == null;
    }

    /** Danh sách thông báo thật (bảng notifications): kiểu biểu tượng theo loại, chấm cho thông báo chưa đọc. */
    private void buildNotifications() {
        repo.loadNotifications(items -> {
            LinearLayout list = findViewById(R.id.notificationList);
            list.removeAllViews();
            if (items.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText(R.string.notif_empty);
                empty.setTextColor(ContextCompat.getColor(this, R.color.muted));
                empty.setTextSize(12.5f);
                list.addView(empty);
            }
            LayoutInflater inflater = LayoutInflater.from(this);
            for (int i = 0; i < items.size(); i++) {
                vn.linhdo.qlct.data.model.NotificationItem n = items.get(i);
                View row = inflater.inflate(R.layout.item_notification, list, false);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) {
                    params.topMargin = Ui.dp(this, 8);
                }
                row.setLayoutParams(params);
                row.setBackgroundResource(R.drawable.bg_notification);
                row.findViewById(R.id.notificationUnread).setVisibility(n.readAt == null ? View.VISIBLE : View.GONE);
                ((TextView) row.findViewById(R.id.notificationTitle)).setText(n.title);
                ((TextView) row.findViewById(R.id.notificationText)).setText(n.body);
                ((TextView) row.findViewById(R.id.notificationTime)).setText(timeLabel(n.createdAt));

                int tile;
                int color;
                int iconRes;
                String kind = n.kind == null ? "" : n.kind;
                if (kind.startsWith("budget")) {
                    tile = R.color.amber_soft;
                    color = R.color.amber;
                    iconRes = R.drawable.ic_alert;
                } else if (kind.equals("fund_tx") || kind.startsWith("approval")) {
                    tile = R.color.blue_soft;
                    color = R.color.blue;
                    iconRes = R.drawable.ic_users;
                } else {
                    tile = R.color.jade_soft;
                    color = R.color.jade;
                    iconRes = R.drawable.ic_spark;
                }
                row.findViewById(R.id.notificationIconTile).setBackgroundTintList(
                        ColorStateList.valueOf(ContextCompat.getColor(this, tile)));
                ImageView icon = row.findViewById(R.id.notificationIcon);
                icon.setImageResource(iconRes);
                icon.setColorFilter(ContextCompat.getColor(this, color));
                list.addView(row);
            }
            // Đã hiện danh sách (kèm chấm chưa đọc) rồi mới đánh dấu đã đọc.
            repo.markNotificationsRead();
        });
    }

    private String timeLabel(String createdAt) {
        if (createdAt == null) return "";
        String time = vn.linhdo.qlct.core.DateUtils.time(createdAt);
        String day = vn.linhdo.qlct.core.DateUtils.displayDateTime(createdAt);
        try {
            java.time.LocalDate d = java.time.OffsetDateTime.parse(createdAt)
                    .atZoneSameInstant(vn.linhdo.qlct.core.DateUtils.VN).toLocalDate();
            java.time.LocalDate today = vn.linhdo.qlct.core.DateUtils.today();
            if (d.equals(today)) return getString(R.string.notif_today_fmt, time);
            if (d.equals(today.minusDays(1))) return getString(R.string.notif_yesterday_fmt, time);
        } catch (RuntimeException ignored) {
            // định dạng lạ: dùng ngày giờ đầy đủ
        }
        return day;
    }
}
