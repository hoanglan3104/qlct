package vn.hoanglan.qlct.core;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Chạy việc mạng trên thread nền (DESIGN 3.1: không dùng RxJava). Repository gọi Retrofit đồng bộ,
 * ViewModel bọc lời gọi trong {@link #io(Runnable)} và đẩy kết quả về LiveData bằng postValue.
 */
@Singleton
public class AppExecutors {
    private final ExecutorService io = Executors.newFixedThreadPool(4);
    private final Handler main = new Handler(Looper.getMainLooper());

    @Inject
    public AppExecutors() {}

    public void io(Runnable task) {
        io.execute(task);
    }

    public void main(Runnable task) {
        main.post(task);
    }

    public void mainDelayed(Runnable task, long delayMs) {
        main.postDelayed(task, delayMs);
    }

    public void cancelMain(Runnable task) {
        main.removeCallbacks(task);
    }
}
