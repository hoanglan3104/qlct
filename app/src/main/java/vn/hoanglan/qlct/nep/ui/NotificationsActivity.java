package vn.hoanglan.qlct.nep.ui;

import android.content.Intent;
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
import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.nep.MainActivity;
import vn.hoanglan.qlct.nep.data.Repo;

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
        SwitchMaterial balanceChange = findViewById(R.id.switchBalanceChange);
        SwitchMaterial anomaly = findViewById(R.id.switchAnomaly);
        SwitchMaterial weekly = findViewById(R.id.switchWeekly);
        binding = true;
        push.setChecked(repo.pushEnabled);
        emailSwitch.setChecked(repo.emailEnabled);
        if (balanceChange != null) balanceChange.setChecked(repo.balanceChangeEmailEnabled);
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
        if (balanceChange != null) {
            balanceChange.setOnCheckedChangeListener((button, checked) -> {
                if (!binding) {
                    repo.setNotificationSetting("balance_change", checked);
                }
            });
        }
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

        SwitchMaterial switchLowBalance = findViewById(R.id.switchLowBalance);
        TextView lowBalanceThresholdValue = findViewById(R.id.lowBalanceThresholdValue);
        View lowBalanceThresholdCard = findViewById(R.id.lowBalanceThresholdCard);

        if (switchLowBalance != null) {
            switchLowBalance.setChecked(repo.lowBalanceAlertEnabled);
            switchLowBalance.setOnCheckedChangeListener((btn, checked) -> {
                if (!binding) {
                    repo.setNotificationSetting("low_balance_alert", checked);
                }
            });
        }

        Runnable updateThresholdLabel = () -> {
            if (lowBalanceThresholdValue != null) {
                if (repo.lowBalanceThreshold <= 0) {
                    lowBalanceThresholdValue.setText("0 ₫ (Cảnh báo khi bị âm tiền)");
                } else {
                    lowBalanceThresholdValue.setText(vn.hoanglan.qlct.nep.util.Money.format(repo.lowBalanceThreshold));
                }
            }
        };
        updateThresholdLabel.run();

        if (lowBalanceThresholdCard != null) {
            lowBalanceThresholdCard.setOnClickListener(v -> {
                String[] options = {
                        "0 ₫ (Cảnh báo khi bị âm tiền)",
                        "200.000 ₫",
                        "500.000 ₫",
                        "1.000.000 ₫",
                        "2.000.000 ₫",
                        "5.000.000 ₫",
                        "Tự nhập số tiền..."
                };
                long[] values = {0L, 200_000L, 500_000L, 1_000_000L, 2_000_000L, 5_000_000L};
                int currentIdx = values.length;
                for (int i = 0; i < values.length; i++) {
                    if (values[i] == repo.lowBalanceThreshold) {
                        currentIdx = i;
                        break;
                    }
                }
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                        .setTitle("Chọn mức số dư tối thiểu cảnh báo")
                        .setSingleChoiceItems(options, currentIdx, (dialog, which) -> {
                            dialog.dismiss();
                            if (which < values.length) {
                                repo.setLowBalanceThreshold(values[which]);
                                updateThresholdLabel.run();
                            } else {
                                showCustomLowBalanceDialog(updateThresholdLabel);
                            }
                        })
                        .show();
            });
        }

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
                String to = email.getText().toString().trim();
                repo.setEmailAddress(to);
                v.setEnabled(false);
                Toast.makeText(this, "Đang gửi email thử nghiệm...", Toast.LENGTH_SHORT).show();
                repo.sendTestAlertEmail(to, (err) -> {
                    v.setEnabled(true);
                    if (err == null) {
                        Toast.makeText(this, getString(R.string.notif_test_done, to), Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Lỗi gửi email: " + err, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });

    }

    private void showCustomLowBalanceDialog(Runnable updateThresholdLabel) {
        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint("Ví dụ: 10000000");
        input.setSingleLine(true);
        if (repo.lowBalanceThreshold > 0) {
            input.setText(String.valueOf(repo.lowBalanceThreshold));
            input.setSelection(input.getText().length());
        }
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(input);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle("Nhập ngưỡng số dư tối thiểu (₫)")
                .setMessage("Nhập 0 nếu chỉ muốn cảnh báo khi số dư bị âm.")
                .setView(box)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String raw = input.getText().toString().trim();
                    long customVal = raw.isEmpty() ? 0L : vn.hoanglan.qlct.nep.util.Money.parseAmount(raw);
                    if (customVal < 0) customVal = 0L;
                    repo.setLowBalanceThreshold(customVal);
                    updateThresholdLabel.run();
                })
                .show();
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
                vn.hoanglan.qlct.data.model.NotificationItem n = items.get(i);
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

                if (kind.startsWith("approval") || kind.equals("fund_tx")) {
                    row.setOnClickListener(v -> {
                        Intent intent = new Intent(this, MainActivity.class);
                        intent.putExtra("open_tab", MainActivity.TAB_SHARED);
                        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        startActivity(intent);
                        finish();
                    });
                }
                list.addView(row);
            }
            // Đã hiện danh sách (kèm chấm chưa đọc) rồi mới đánh dấu đã đọc.
            repo.markNotificationsRead();
        });
    }

    private String timeLabel(String createdAt) {
        if (createdAt == null) return "";
        String time = vn.hoanglan.qlct.core.DateUtils.time(createdAt);
        String day = vn.hoanglan.qlct.core.DateUtils.displayDateTime(createdAt);
        try {
            java.time.LocalDate d = java.time.OffsetDateTime.parse(createdAt)
                    .atZoneSameInstant(vn.hoanglan.qlct.core.DateUtils.VN).toLocalDate();
            java.time.LocalDate today = vn.hoanglan.qlct.core.DateUtils.today();
            if (d.equals(today)) return getString(R.string.notif_today_fmt, time);
            if (d.equals(today.minusDays(1))) return getString(R.string.notif_yesterday_fmt, time);
        } catch (RuntimeException ignored) {
            // định dạng lạ: dùng ngày giờ đầy đủ
        }
        return day;
    }
}
