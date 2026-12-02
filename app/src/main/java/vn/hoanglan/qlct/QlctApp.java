package vn.hoanglan.qlct;

import android.app.Application;

import dagger.hilt.android.HiltAndroidApp;
import vn.hoanglan.qlct.data.remote.RemoteConfig;
import vn.hoanglan.qlct.push.Notifier;

@HiltAndroidApp
public class QlctApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        RemoteConfig.init(this);
        Notifier.createChannel(this);
    }
}
