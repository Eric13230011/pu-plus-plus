package app.pufinder.tool;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** 自动签到守护：前台服务，每分钟检查一次计划里活动的签到窗口。 */
public class AutoSignService extends Service {

    private Context appCtx() {
        return getApplicationContext();
    }

    public static final int NOTIF_ID = 10031;
    public static final String CHANNEL = "pu_auto";

    private Handler handler;
    private Runnable tick;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        tick = new Runnable() {
            @Override
            public void run() {
                final Context ctx = getApplicationContext();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            AutoSign.tick(ctx);
                            Notifier.refresh(ctx);
                        } catch (Throwable t) {
                            // ignore
                        }
                    }
                }).start();
                if (handler != null) {
                    handler.postDelayed(this, 60 * 1000L);
                }
            }
        };
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            Notification n = Notifier.build(this, AutoSign.enabled(this));
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Throwable t) {
            // 前台服务被限制：仍然在进程内跑
        }
        if (handler != null && tick != null) {
            handler.removeCallbacks(tick);
            handler.post(tick);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (handler != null) {
            if (tick != null) {
                handler.removeCallbacks(tick);
            }
            handler = null;
        }
        try {
            if (AutoSign.enabled(this)) {
                AutoSign.scheduleWake(this, 5);
            }
        } catch (Throwable t) {
            // ignore
        }
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        try {
            if (AutoSign.enabled(this)) {
                AutoSign.scheduleWake(this, 3);
            }
        } catch (Throwable t) {
            // ignore
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        try {
            if (AutoSign.enabled(this)) {
                AutoSign.scheduleWake(this, 5);
            }
        } catch (Throwable t) {
            // ignore
        }
    }
}
