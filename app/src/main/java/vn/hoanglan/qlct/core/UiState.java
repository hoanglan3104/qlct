package vn.hoanglan.qlct.core;

/**
 * Trạng thái một màn hình: đang tải / có dữ liệu / lỗi (DESIGN 3.2). Bất biến.
 *
 * @param <T> kiểu dữ liệu hiển thị
 */
public final class UiState<T> {
    public final boolean loading;
    public final T data;
    public final String error;

    private UiState(boolean loading, T data, String error) {
        this.loading = loading;
        this.data = data;
        this.error = error;
    }

    public static <T> UiState<T> loading(T previous) {
        return new UiState<>(true, previous, null);
    }

    public static <T> UiState<T> success(T data) {
        return new UiState<>(false, data, null);
    }

    public static <T> UiState<T> error(String message, T previous) {
        return new UiState<>(false, previous, message);
    }
}
