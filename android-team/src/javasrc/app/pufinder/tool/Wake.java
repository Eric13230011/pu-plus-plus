package app.pufinder.tool;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * 唤醒器：到点时把 App 拉到前台（或弹全屏通知），让页面里的 JS 用"页面自己的 token"完成签到。
 * 不再由原生直接打接口 —— 这样彻底避开 401。
 */
final class Wake {

    static final String CH = "pu_wake";
    static final int ID = 10041;

    private Wake() {
    }

    static void channel(Context c) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(CH, "自动签到提醒", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("到点提醒打开应用完成自动签到");
        nm.createNotificationChannel(ch);
    }

    static void fire(Context c, String title, String text) {
        try {
            channel(c);
            Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
            if (open == null) {
                return;
            }
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            open.putExtra("pu_auto_wake", "1");
            int flags = Build.VERSION.SDK_INT >= 23
                    ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    : PendingIntent.FLAG_UPDATE_CURRENT;
            PendingIntent pi = PendingIntent.getActivity(c, 30, open, flags);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(c, CH);
            } else {
                b = new Notification.Builder(c);
            }
            b.setContentTitle(title)
                    .setContentText(text)
                    .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .setWhen(System.currentTimeMillis())
                    .setPriority(Notification.PRIORITY_HIGH);
            if (Build.VERSION.SDK_INT >= 29) {
                b.setFullScreenIntent(pi, true);
            }
            Notification n = Build.VERSION.SDK_INT >= 16 ? b.build() : b.getNotification();
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(ID, n);
            }
        } catch (Throwable t) {
            // ignore
        }
    }
}
