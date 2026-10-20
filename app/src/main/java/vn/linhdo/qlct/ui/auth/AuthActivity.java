package vn.linhdo.qlct.ui.auth;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.data.repo.AuthRepository;
import vn.linhdo.qlct.databinding.ActivityAuthBinding;
import vn.linhdo.qlct.ui.common.Ui;
import vn.linhdo.qlct.ui.main.MainActivity;

/** Màn khởi động: đã có phiên thì vào thẳng app (F0.1 AC3), chưa thì đăng nhập / đăng ký. */
@AndroidEntryPoint
public class AuthActivity extends AppCompatActivity {
    @Inject
    AuthRepository auth;

    private ActivityAuthBinding b;
    private AuthViewModel vm;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        vn.linhdo.qlct.ui.common.Palette.apply(this);
        super.onCreate(savedInstanceState);
        if (auth.isSignedIn()) {
            openMain();
            return;
        }
        b = ActivityAuthBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        vm = new ViewModelProvider(this).get(AuthViewModel.class);

        b.submit.setOnClickListener(v -> submit());
        Ui.onSubmit(b.password, this::submit);
        b.toggle.setOnClickListener(v -> vm.toggleMode());

        vm.registerMode().observe(this, register -> {
            Ui.visible(b.nameLayout, register);
            b.submit.setText(register ? "Đăng ký" : "Đăng nhập");
            b.toggle.setText(register ? "Đã có tài khoản? Đăng nhập" : "Chưa có tài khoản? Đăng ký");
            b.subtitle.setText(register ? "Tạo tài khoản mới" : "Đăng nhập để tiếp tục");
        });
        vm.state().observe(this, s -> {
            Ui.visible(b.progress, s.loading);
            b.submit.setEnabled(!s.loading);
            Ui.visible(b.error, s.error != null);
            b.error.setText(s.error);
            if (Boolean.TRUE.equals(s.data)) openMain();
        });
    }

    private void submit() {
        vm.submit(text(b.name), text(b.email), text(b.password));
    }

    private static String text(android.widget.EditText e) {
        return e.getText() == null ? "" : e.getText().toString();
    }

    private void openMain() {
        Intent intent = new Intent(this, MainActivity.class);
        if (getIntent() != null && getIntent().getData() != null) intent.setData(getIntent().getData());
        startActivity(intent);
        finish();
    }
}
