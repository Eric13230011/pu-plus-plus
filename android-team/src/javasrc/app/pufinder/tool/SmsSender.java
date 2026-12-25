package app.pufinder.tool;

import android.content.Context;
import android.content.pm.PackageManager;
import android.telephony.SmsManager;

import java.util.ArrayList;

/** 短信通知：签到结果用短信告知，不依赖网络推送。 */
public final class SmsSender {

    static boolean allowed(Context c) {
        try {
            return c.checkSelfPermission("android.permission.SEND_SMS") == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean send(Context c, String number, String text) {
        if (c == null || number == null) {
            return false;
        }
        String num = number.replace(" ", "").replace("-", "").trim();
        if (num.length() < 5) {
            return false;
        }
        if (!allowed(c)) {
            return false;
        }
        try {
            SmsManager m = SmsManager.getDefault();
            String body = text == null ? "" : text;
            if (body.length() > 300) {
                body = body.substring(0, 300);
            }
            ArrayList<String> parts = m.divideMessage(body);
            m.sendMultipartTextMessage(num, null, parts, null, null);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
