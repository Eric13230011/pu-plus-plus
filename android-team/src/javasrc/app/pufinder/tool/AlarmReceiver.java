package app.pufinder.tool;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 定时唤醒：静默拉起服务，由服务自己判断窗口并提交（不再弹「到点了」提示）。 */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (!AutoSign.enabled(context)) {
                return;
            }
            final Context app = context.getApplicationContext();
            AutoSign.start(app);
            AutoSign.scheduleWake(app, 5);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (AutoSign.tick(app)) {
                            Notifier.refresh(app);
                        }
                    } catch (Throwable t) {
                        // ignore
                    }
                }
            }).start();
        } catch (Throwable t) {
            // ignore
        }
    }
}
