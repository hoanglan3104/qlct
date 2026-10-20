package vn.linhdo.qlct;

import android.app.Application;

import dagger.hilt.android.HiltAndroidApp;
import vn.linhdo.qlct.ui.notification.Notifier;

@HiltAndroidApp
public class QlctApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Notifier.createChannel(this);
    }
}
