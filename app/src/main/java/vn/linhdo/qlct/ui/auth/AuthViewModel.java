package vn.linhdo.qlct.ui.auth;

import android.util.Patterns;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.UiState;
import vn.linhdo.qlct.data.repo.AuthRepository;

@HiltViewModel
public class AuthViewModel extends ViewModel {
    private final AuthRepository auth;
    private final AppExecutors executors;
    private final MutableLiveData<UiState<Boolean>> state = new MutableLiveData<>(UiState.success(false));
    private final MutableLiveData<Boolean> registerMode = new MutableLiveData<>(false);

    @Inject
    public AuthViewModel(AuthRepository auth, AppExecutors executors) {
        this.auth = auth;
        this.executors = executors;
    }

    /** data = true khi đã đăng nhập xong. */
    public LiveData<UiState<Boolean>> state() {
        return state;
    }

    public LiveData<Boolean> registerMode() {
        return registerMode;
    }

    public void toggleMode() {
        registerMode.setValue(!Boolean.TRUE.equals(registerMode.getValue()));
        state.setValue(UiState.success(false));
    }

    public void submit(String name, String email, String password) {
        boolean register = Boolean.TRUE.equals(registerMode.getValue());
        String error = validate(register, name, email, password);
        if (error != null) {
            state.setValue(UiState.error(error, false));
            return;
        }
        state.setValue(UiState.loading(false));
        executors.io(() -> {
            try {
                if (register) auth.signUp(name.trim(), email.trim(), password);
                else auth.signIn(email.trim(), password);
                state.postValue(UiState.success(true));
            } catch (ApiException e) {
                state.postValue(UiState.error(e.getMessage(), false));
            }
        });
    }

    static String validate(boolean register, String name, String email, String password) {
        if (register && (name == null || name.trim().isEmpty())) return "Hãy nhập tên hiển thị.";
        if (email == null || !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) return "Email không hợp lệ.";
        if (password == null || password.length() < 6) return "Mật khẩu cần ít nhất 6 ký tự.";
        return null;
    }
}
