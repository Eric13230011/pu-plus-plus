package app.pufinder.tool;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * 常驻前台服务：每秒把选定坐标推回系统 provider，
 * 供「进阶」用法使用（让 PU 官方客户端也读到远程坐标）。直接签到不需要它。
 */
public class MockService extends Service {

    public static final int NOTIF_ID = 10021;
    public static final String CHANNEL = "pu_loc";

    private Handler handler;
    private Runnable tick;
    private boolean started;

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
                MockLoc.push(MockService.this);
                if (handler != null) {
                    handler.postDelayed(this, 1000L);
                }
            }
        };
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        double la = 32.2051d;
        double ln = 118.7172d;
        try {
            la = Double.parseDouble(MockLoc.prefs(this).getString("lat", MockLoc.DEF_LAT));
            ln = Double.parseDouble(MockLoc.prefs(this).getString("lng", MockLoc.DEF_LNG));
        } catch (Throwable t) {
            // 用默认值
        }
        MockLoc.start(this, la, ln);
        try {
            Notification n = buildNotification();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            } else {
                startForeground(NOTIF_ID, n);
            }
            started = true;
        } catch (Throwable t) {
            // 无定位权限或前台服务受限：退化为进程内推送
            started = false;
        }
        if (handler != null && tick != null) {
            handler.removeCallbacks(tick);
            handler.post(tick);
        }
        return START_STICKY;
    }

    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "远程定位", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("保持远程定位坐标生效");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (open == null) {
            open = new Intent();
        }
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flagsPi = Build.VERSION.SDK_INT >= 23
                ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                : PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, flagsPi);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        b.setContentTitle("PU++ 远程定位已开启")
                .setContentText("当前坐标 " + MockLoc.lat() + ", " + MockLoc.lng() + " · 打开 PU 客户端点签到")
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setOngoing(true)
                .setContentIntent(pi)
                .setWhen(System.currentTimeMillis());
        if (Build.VERSION.SDK_INT >= 16) {
            return b.build();
        }
        return b.getNotification();
    }

    @Override
    public void onDestroy() {
        if (handler != null) {
            if (tick != null) {
                handler.removeCallbacks(tick);
            }
            handler = null;
        }
        MockLoc.stop(this);
        super.onDestroy();
    }
}
