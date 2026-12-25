package app.pufinder.tool;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 通知工具：前台服务常驻通知 + 签到结果通知。 */
final class Notifier {

    static final String CHANNEL = "pu_auto";
    /** 签到结果用高优先级渠道，保证弹出横幅（不要和常驻通知共用低优先级渠道）。 */
    static final String RESULT = "pu_result";

    private Notifier() {
    }

    private static void resultChannel(Context c) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(RESULT, "签到结果", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("签到成功或失败时弹出");
        ch.setShowBadge(true);
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
    }

    private static void channel(Context c) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(CHANNEL, "自动签到", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("PU++ 自动签到守护");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private static String stamp(Context c) {
        long t = AutoSign.lastTick(c);
        if (t <= 0) {
            return "还没开始";
        }
        try {
            return new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                    .format(new java.util.Date(t));
        } catch (Throwable e) {
            return String.valueOf(t);
        }
    }

    static Notification build(Context c, boolean on) {
        channel(c);
        Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (open == null) {
            open = new Intent();
        }
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = Build.VERSION.SDK_INT >= 23
                ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                : PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent pi = PendingIntent.getActivity(c, 0, open, flags);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(c, CHANNEL);
        } else {
            b = new Notification.Builder(c);
        }
        b.setContentTitle("PU++ 自动签到")
                .setContentText(on ? ("守护中 · 上次检查 " + stamp(c)) : "已暂停")
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setOngoing(true)
                .setContentIntent(pi)
                .setWhen(System.currentTimeMillis());
        if (Build.VERSION.SDK_INT >= 16) {
            return b.build();
        }
        return b.getNotification();
    }

    static void refresh(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(AutoSignService.NOTIF_ID, build(c, AutoSign.enabled(c)));
            }
        } catch (Throwable t) {
            // ignore
        }
    }

    static void post(Context c, String title, String text) {
        try {
            resultChannel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
            if (open == null) {
                open = new Intent();
            }
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = Build.VERSION.SDK_INT >= 23
                    ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    : PendingIntent.FLAG_UPDATE_CURRENT;
            PendingIntent pi = PendingIntent.getActivity(c, 1, open, flags);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(c, RESULT);
            } else {
                b = new Notification.Builder(c);
            }
            b.setContentTitle(title)
                    .setContentText(text)
                    .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                    .setAutoCancel(true)
                    .setPriority(Notification.PRIORITY_HIGH)
                    .setDefaults(Build.VERSION.SDK_INT < 26 ? Notification.DEFAULT_ALL : 0)
                    .setContentIntent(pi)
                    .setWhen(System.currentTimeMillis());
            Notification n = Build.VERSION.SDK_INT >= 16 ? b.build() : b.getNotification();
            nm.notify((int) (System.currentTimeMillis() % 100000), n);
        } catch (Throwable t) {
            // ignore
        }
    }
}
