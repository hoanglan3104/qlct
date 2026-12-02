package vn.hoanglan.qlct.nep.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.core.AppExecutors;
import vn.hoanglan.qlct.data.repo.AuthRepository;
import vn.hoanglan.qlct.nep.MainActivity;

/** Đăng nhập / đăng ký (F0.1) theo giao diện Nếp — docs/NEW-DESIGN-PLAN.md N1.1. */
@AndroidEntryPoint
public class AuthActivity extends AppCompatActivity {
    private String pendingRecoveryEmail = null;
    private String pendingRecoveryOtp = null;
    private long pendingRecoveryOtpTime = 0L;
    @Inject
    AuthRepository auth;
    @Inject
    AppExecutors executors;

    private boolean register;
    private boolean busy;
    private View nameGroup;
    private View confirmPasswordGroup;
    private EditText name;
    private EditText email;
    private EditText password;
    private EditText confirmPassword;
    private TextView title;
    private TextView error;
    private TextView toggle;
    private TextView forgotPassword;
    private MaterialButton submit;
    private View progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (auth.isSignedIn()) {
            openMain();
            return;
        }
        setContentView(R.layout.activity_auth);
        nameGroup = findViewById(R.id.nameGroup);
        confirmPasswordGroup = findViewById(R.id.confirmPasswordGroup);
        name = findViewById(R.id.authName);
        email = findViewById(R.id.authEmail);
        password = findViewById(R.id.authPassword);
        confirmPassword = findViewById(R.id.authConfirmPassword);
        title = findViewById(R.id.authTitle);
        error = findViewById(R.id.authError);
        toggle = findViewById(R.id.authToggle);
        forgotPassword = findViewById(R.id.authForgotPassword);
        if (forgotPassword != null) {
            forgotPassword.setOnClickListener(v -> showForgotPasswordDialog());
        }
        submit = findViewById(R.id.authSubmit);
        progress = findViewById(R.id.authProgress);

        submit.setOnClickListener(v -> submit());
        password.setOnEditorActionListener((v, action, e) -> {
            if (register) return false;
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            submit();
            return true;
        });
        if (confirmPassword != null) {
            confirmPassword.setOnEditorActionListener((v, action, e) -> {
                if (action != EditorInfo.IME_ACTION_DONE) return false;
                submit();
                return true;
            });
        }
        toggle.setOnClickListener(v -> {
            register = !register;
            render();
        });
        render();
        vn.hoanglan.qlct.data.remote.SystemStatusService.check(this);
    }

    private void render() {
        nameGroup.setVisibility(register ? View.VISIBLE : View.GONE);
        if (confirmPasswordGroup != null) {
            confirmPasswordGroup.setVisibility(register ? View.VISIBLE : View.GONE);
        }
        if (forgotPassword != null) {
            forgotPassword.setVisibility(register ? View.GONE : View.VISIBLE);
        }
        title.setText(register ? R.string.auth_title_sign_up : R.string.auth_title_sign_in);
        submit.setText(register ? R.string.auth_sign_up : R.string.auth_sign_in);
        toggle.setText(register ? R.string.auth_to_sign_in : R.string.auth_to_sign_up);
        error.setVisibility(View.GONE);
    }

    private void showForgotPasswordDialog() {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setHint(R.string.auth_email_hint);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        String currentEmail = email.getText().toString().trim();
        if (!currentEmail.isEmpty()) {
            input.setText(currentEmail);
        }

        android.widget.FrameLayout container = new android.widget.FrameLayout(this);
        int pad = vn.hoanglan.qlct.nep.ui.Ui.dp(this, 20);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input);

        androidx.appcompat.app.AlertDialog forgotDialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle("Khôi phục mật khẩu")
                .setMessage("Nhập email tài khoản của bạn để nhận mã OTP 6 số:")
                .setView(container)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Gửi mã OTP", null)
                .create();

        forgotDialog.setOnShowListener(d -> {
            android.widget.Button sendBtn = forgotDialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE);
            sendBtn.setOnClickListener(v -> {
                String em = input.getText().toString().trim();
                if (em.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(em).matches()) {
                    android.widget.Toast.makeText(this, "Vui lòng nhập địa chỉ email hợp lệ!", android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }

                sendBtn.setEnabled(false);
                sendBtn.setText("Đang gửi qua Gmail...");

                // Sinh mã OTP 6 chữ số ngẫu nhiên
                int code = 100000 + new java.util.Random().nextInt(900000);
                String generatedOtp = String.valueOf(code);

                // Gửi trực tiếp qua Gmail SMTP, KHÔNG GỌI SUPABASE!
                executors.io(() -> {
                    try {
                        vn.hoanglan.qlct.data.remote.GmailSmtpSender.sendOtpEmail(em, generatedOtp);
                        executors.main(() -> {
                            pendingRecoveryEmail = em;
                            pendingRecoveryOtp = generatedOtp;
                            pendingRecoveryOtpTime = System.currentTimeMillis();
                            forgotDialog.dismiss();
                            android.widget.Toast.makeText(this, "Đã gửi mã OTP 6 số qua Gmail tới " + em, android.widget.Toast.LENGTH_SHORT).show();
                            showOtp6DigitsDialog(em);
                        });
                    } catch (Exception ex) {
                        executors.main(() -> {
                            sendBtn.setEnabled(true);
                            sendBtn.setText("Gửi mã OTP");
                            android.widget.Toast.makeText(this, "Lỗi gửi Gmail OTP: " + ex.getMessage(), android.widget.Toast.LENGTH_LONG).show();
                        });
                    }
                });
            });
        });

        forgotDialog.show();
    }

    private void showOtp6DigitsDialog(String targetEmail) {
        View view = getLayoutInflater().inflate(R.layout.dialog_otp_6_digits, null);
        TextView subtitle = view.findViewById(R.id.otpSubtitle);
        subtitle.setText("Mã OTP 6 số đã được gửi qua Gmail tới email:\n" + targetEmail + "\n\nVui lòng kiểm tra hộp thư và nhập 6 chữ số bên dưới:");

        EditText box1 = view.findViewById(R.id.otpBox1);
        EditText box2 = view.findViewById(R.id.otpBox2);
        EditText box3 = view.findViewById(R.id.otpBox3);
        EditText box4 = view.findViewById(R.id.otpBox4);
        EditText box5 = view.findViewById(R.id.otpBox5);
        EditText box6 = view.findViewById(R.id.otpBox6);
        TextView errorText = view.findViewById(R.id.otpErrorText);

        EditText[] boxes = new EditText[]{box1, box2, box3, box4, box5, box6};

        for (int i = 0; i < boxes.length; i++) {
            final int index = i;
            boxes[i].addTextChangedListener(new android.text.TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(android.text.Editable s) {
                    String str = s.toString();
                    if (str.length() == 1) {
                        if (index < boxes.length - 1) {
                            boxes[index + 1].requestFocus();
                        }
                    } else if (str.length() > 1) {
                        String digits = str.replaceAll("\\D", "");
                        for (int j = 0; j < boxes.length && j < digits.length(); j++) {
                            boxes[j].setText(String.valueOf(digits.charAt(j)));
                        }
                        int nextFocus = Math.min(digits.length(), boxes.length - 1);
                        boxes[nextFocus].requestFocus();
                    }
                }
            });

            boxes[i].setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN
                        && keyCode == android.view.KeyEvent.KEYCODE_DEL
                        && boxes[index].getText().length() == 0
                        && index > 0) {
                    boxes[index - 1].requestFocus();
                    boxes[index - 1].setText("");
                    return true;
                }
                return false;
            });
        }

        androidx.appcompat.app.AlertDialog dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle("Nhập mã OTP (6 số)")
                .setView(view)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Xác nhận", null)
                .create();

        dialog.setOnShowListener(d -> {
            android.widget.Button confirmBtn = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE);
            confirmBtn.setOnClickListener(v -> {
                StringBuilder sb = new StringBuilder();
                for (EditText b : boxes) {
                    sb.append(b.getText().toString().trim());
                }
                String enteredOtp = sb.toString();
                if (enteredOtp.length() < 6) {
                    errorText.setVisibility(View.VISIBLE);
                    errorText.setText("Vui lòng nhập đủ 6 chữ số OTP!");
                    return;
                }

                // Kiểm tra OTP nội bộ hoàn toàn, KHÔNG GỌI SUPABASE!
                if (pendingRecoveryOtp == null || !enteredOtp.equals(pendingRecoveryOtp)) {
                    errorText.setVisibility(View.VISIBLE);
                    errorText.setText("Mã OTP không đúng! Vui lòng kiểm tra lại email.");
                    return;
                }

                if (System.currentTimeMillis() - pendingRecoveryOtpTime > 10 * 60 * 1000) {
                    errorText.setVisibility(View.VISIBLE);
                    errorText.setText("Mã OTP đã hết hạn (quá 10 phút). Vui lòng gửi lại!");
                    return;
                }

                errorText.setVisibility(View.GONE);
                dialog.dismiss();
                android.widget.Toast.makeText(this, "Xác thực OTP thành công!", android.widget.Toast.LENGTH_SHORT).show();
                showNewPasswordDialog(targetEmail);
            });
            box1.requestFocus();
        });

        dialog.show();
    }

    private void showNewPasswordDialog(String targetEmail) {
        View view = getLayoutInflater().inflate(R.layout.dialog_new_password, null);
        com.google.android.material.textfield.TextInputEditText newPassInput = view.findViewById(R.id.newPassInput);
        com.google.android.material.textfield.TextInputEditText confirmNewPassInput = view.findViewById(R.id.confirmNewPassInput);
        TextView errorText = view.findViewById(R.id.newPassErrorText);

        androidx.appcompat.app.AlertDialog dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle("Đặt mật khẩu mới")
                .setView(view)
                .setCancelable(false)
                .setPositiveButton("Lưu mật khẩu", null)
                .setNegativeButton(R.string.action_cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            android.widget.Button saveBtn = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE);
            saveBtn.setOnClickListener(v -> {
                String p1 = newPassInput.getText() != null ? newPassInput.getText().toString().trim() : "";
                String p2 = confirmNewPassInput.getText() != null ? confirmNewPassInput.getText().toString().trim() : "";

                if (p1.length() < 6) {
                    errorText.setVisibility(View.VISIBLE);
                    errorText.setText("Mật khẩu mới phải có tối thiểu 6 ký tự!");
                    return;
                }
                if (!p1.equals(p2)) {
                    errorText.setVisibility(View.VISIBLE);
                    errorText.setText("Mật khẩu xác nhận không khớp!");
                    return;
                }
                errorText.setVisibility(View.GONE);
                saveBtn.setEnabled(false);
                saveBtn.setText("Đang lưu...");

                // ĐẾN ĐÂY MỚI QUERY SUPABASE ĐỂ LƯU MẬT KHẨU MỚI!
                executors.io(() -> {
                    try {
                        auth.resetPasswordWithAdminKeyOrFallback(targetEmail, p1);
                        executors.main(() -> {
                            dialog.dismiss();
                            android.widget.Toast.makeText(this, "Đổi mật khẩu thành công! Mời bạn đăng nhập.", android.widget.Toast.LENGTH_LONG).show();
                            email.setText(targetEmail);
                            password.setText(p1);
                            register = false;
                            render();
                        });
                    } catch (Exception ex) {
                        executors.main(() -> {
                            saveBtn.setEnabled(true);
                            saveBtn.setText("Lưu mật khẩu");
                            errorText.setVisibility(View.VISIBLE);
                            errorText.setText(ex.getMessage());
                        });
                    }
                });
            });
        });

        dialog.show();
    }

    private void handleAuthDeepLink(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        android.net.Uri data = intent.getData();
        String host = data.getHost();
        if ("reset-password".equals(host) || "auth-callback".equals(host) || data.toString().contains("reset-password")) {
            String fragment = data.getFragment();
            String accessToken = null;
            String refreshToken = null;

            if (fragment != null && !fragment.isEmpty()) {
                for (String param : fragment.split("&")) {
                    String[] pair = param.split("=");
                    if (pair.length == 2) {
                        if ("access_token".equals(pair[0])) accessToken = pair[1];
                        else if ("refresh_token".equals(pair[0])) refreshToken = pair[1];
                    }
                }
            }
            if (accessToken == null) {
                accessToken = data.getQueryParameter("access_token");
            }
            if (accessToken != null && !accessToken.isEmpty()) {
                showNewPasswordDialogWithToken(accessToken, refreshToken);
            }
        }
    }

    private void showNewPasswordDialogWithToken(String accessToken, String refreshToken) {
        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = vn.hoanglan.qlct.nep.ui.Ui.dp(this, 20);
        layout.setPadding(pad, pad / 2, pad, pad / 2);

        TextView info = new TextView(this);
        info.setText("Xác thực liên kết thành công! Vui lòng nhập mật khẩu mới cho tài khoản:");
        info.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.ink));
        info.setTextSize(13f);
        layout.addView(info);

        android.widget.EditText newPassInput = new android.widget.EditText(this);
        newPassInput.setHint("Mật khẩu mới (tối thiểu 6 ký tự)...");
        newPassInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(newPassInput);

        android.widget.EditText confirmPassInput = new android.widget.EditText(this);
        confirmPassInput.setHint("Xác nhận lại mật khẩu mới...");
        confirmPassInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(confirmPassInput);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle("Đặt mật khẩu mới")
                .setView(layout)
                .setCancelable(false)
                .setPositiveButton("Lưu mật khẩu", (dialog, which) -> {
                    String newPass = newPassInput.getText().toString();
                    String confirmPass = confirmPassInput.getText().toString();
                    if (newPass.length() < 6) {
                        android.widget.Toast.makeText(this, "Mật khẩu mới tối thiểu 6 ký tự!", android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!newPass.equals(confirmPass)) {
                        android.widget.Toast.makeText(this, "Mật khẩu xác nhận không khớp!", android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }

                    executors.io(() -> {
                        try {
                            auth.handleRecoveryToken(accessToken, refreshToken, newPass);
                            executors.main(() -> {
                                android.widget.Toast.makeText(this, "Đổi mật khẩu thành công!", android.widget.Toast.LENGTH_SHORT).show();
                                openMain();
                            });
                        } catch (Exception ex) {
                            executors.main(() -> {
                                android.widget.Toast.makeText(this, "Lỗi: " + ex.getMessage(), android.widget.Toast.LENGTH_LONG).show();
                            });
                        }
                    });
                })
                .show();
    }

    private void submit() {
        if (busy) return;
        String n = text(name), e = text(email).trim(), p = text(password);
        String cp = text(confirmPassword);
        String problem = validate(register, n, e, p, cp);
        if (problem != null) {
            showError(problem);
            return;
        }
        setBusy(true);
        executors.io(() -> {
            try {
                if (register) auth.signUp(n.trim(), e, p);
                else auth.signIn(e, p);
                executors.main(this::openMain);
            } catch (ApiException ex) {
                executors.main(() -> {
                    setBusy(false);
                    showError(ex.getMessage());
                });
            }
        });
    }

    static String validate(boolean register, String name, String email, String password, String confirmPassword) {
        if (register && (name == null || name.trim().isEmpty())) return "Hãy nhập tên hiển thị.";
        if (email == null || !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) return "Email không hợp lệ.";
        if (password == null || password.length() < 6) return "Mật khẩu cần ít nhất 6 ký tự.";
        if (register && (confirmPassword == null || !confirmPassword.equals(password))) {
            return "Mật khẩu xác nhận không khớp, vui lòng kiểm tra lại.";
        }
        return null;
    }

    private void setBusy(boolean value) {
        busy = value;
        submit.setEnabled(!value);
        progress.setVisibility(value ? View.VISIBLE : View.GONE);
    }

    private void showError(String message) {
        error.setText(message);
        error.setVisibility(View.VISIBLE);
    }

    private static String text(EditText e) {
        return e.getText() == null ? "" : e.getText().toString();
    }

    private void openMain() {
        Intent intent = new Intent(this, MainActivity.class);
        if (getIntent() != null && getIntent().getData() != null) intent.setData(getIntent().getData());
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
