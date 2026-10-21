package vn.linhdo.qlct.nep.ui;

import android.content.Intent;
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
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.data.repo.AuthRepository;
import vn.linhdo.qlct.nep.MainActivity;

/** Đăng nhập / đăng ký (F0.1) theo giao diện Nếp — docs/NEW-DESIGN-PLAN.md N1.1. */
@AndroidEntryPoint
public class AuthActivity extends AppCompatActivity {
    @Inject
    AuthRepository auth;
    @Inject
    AppExecutors executors;

    private boolean register;
    private boolean busy;
    private View nameGroup;
    private EditText name;
    private EditText email;
    private EditText password;
    private TextView title;
    private TextView error;
    private TextView toggle;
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
        name = findViewById(R.id.authName);
        email = findViewById(R.id.authEmail);
        password = findViewById(R.id.authPassword);
        title = findViewById(R.id.authTitle);
        error = findViewById(R.id.authError);
        toggle = findViewById(R.id.authToggle);
        submit = findViewById(R.id.authSubmit);
        progress = findViewById(R.id.authProgress);

        submit.setOnClickListener(v -> submit());
        password.setOnEditorActionListener((v, action, e) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            submit();
            return true;
        });
        toggle.setOnClickListener(v -> {
            register = !register;
            render();
        });
        render();
    }

    private void render() {
        nameGroup.setVisibility(register ? View.VISIBLE : View.GONE);
        title.setText(register ? R.string.auth_title_sign_up : R.string.auth_title_sign_in);
        submit.setText(register ? R.string.auth_sign_up : R.string.auth_sign_in);
        toggle.setText(register ? R.string.auth_to_sign_in : R.string.auth_to_sign_up);
        error.setVisibility(View.GONE);
    }

    private void submit() {
        if (busy) return;
        String n = text(name), e = text(email).trim(), p = text(password);
        String problem = validate(register, n, e, p);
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

    static String validate(boolean register, String name, String email, String password) {
        if (register && (name == null || name.trim().isEmpty())) return "Hãy nhập tên hiển thị.";
        if (email == null || !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) return "Email không hợp lệ.";
        if (password == null || password.length() < 6) return "Mật khẩu cần ít nhất 6 ký tự.";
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
