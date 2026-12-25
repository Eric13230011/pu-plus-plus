package app.pufinder.tool;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机自启：重启后自动把自动签到服务拉起来。 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            String a = intent == null ? "" : String.valueOf(intent.getAction());
            if (Intent.ACTION_BOOT_COMPLETED.equals(a)
                    || "android.intent.action.QUICKBOOT_POWERON".equals(a)
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
                if (AutoSign.enabled(context)) {
                    AutoSign.start(context);
                    AutoSign.scheduleWake(context, 2);
                }
            }
        } catch (Throwable t) {
            // ignore
        }
    }
}
