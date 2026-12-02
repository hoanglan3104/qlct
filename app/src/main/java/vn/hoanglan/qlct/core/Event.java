package vn.hoanglan.qlct.core;

/**
 * Giá trị chỉ được xử lý một lần (thông báo, điều hướng) khi đặt trong LiveData — xoay màn hình không bắn lại.
 */
public final class Event<T> {
    private final T content;
    private boolean handled;

    public Event(T content) {
        this.content = content;
    }

    /** @return nội dung lần đầu gọi, null ở các lần sau */
    public T take() {
        if (handled) return null;
        handled = true;
        return content;
    }

    public T peek() {
        return content;
    }
}
