package app.pufinder.tool;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 自动签到：网页层把「活动 id + 时间窗 + 该活动专属坐标」排成计划交给这里。
 * 前台服务每分钟检查一次；到窗口就提交 signInGps，成功后通知 + 短信。
 * 登录失效时只暂停 5 分钟（不关闭），重新登录后自动恢复。
 */
public final class AutoSign {

    static final String PREFS = "pu_auto";
    static final String KEY_PLAN = "plan";
    static final String KEY_DONE = "done";
    static final String KEY_LOG = "log";
    static final String KEY_ON = "on";
    static final String KEY_TOKEN = "token";
    static final String KEY_SID = "sid";
    static final String KEY_PAUSE = "pause_until";
    static final String KEY_SMS = "sms";
    static final String KEY_UA = "ua";
    static final String KEY_LASTRAW = "last_raw";
    static final String KEY_FAIL = "fail_count";

    static final String API = "https://apis.pocketuni.net";
    static final long PAUSE_MS = 5 * 60 * 1000L;

    private AutoSign() {
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean enabled(Context c) {
        // v2.4.4：自动签到恒定开启，不再提供关闭入口。
        // 历史版本遗留的 on=false 在这里被就地纠正，任何外部调用都无法关掉它。
        SharedPreferences p = prefs(c);
        if (!p.getBoolean(KEY_ON, true)) {
            p.edit().putBoolean(KEY_ON, true).apply();
        }
        return true;
    }

    public static void arm(Context c, String planJson, String token, String sid) {
        SharedPreferences.Editor e = prefs(c).edit();
        e.putBoolean(KEY_ON, true);
        e.putLong(KEY_PAUSE, 0L);
        e.putString(KEY_PLAN, planJson == null ? "[]" : planJson);
        if (token != null) {
            e.putString(KEY_TOKEN, token);
        }
        if (sid != null) {
            e.putString(KEY_SID, sid);
        }
        e.apply();
        start(c);
        scheduleWake(c, 15);
    }

    /** 网页层每次发请求都会把实际使用的 Bearer 交给这里，保证后台用的是"活的"token。 */
    public static void updateLiveToken(Context c, String token, String sid) {
        if (token == null || token.length() < 8) {
            return;
        }
        SharedPreferences.Editor e = prefs(c).edit();
        e.putString(KEY_TOKEN, token);
        if (sid != null && sid.length() > 0) {
            e.putString(KEY_SID, sid);
        }
        e.putLong(KEY_PAUSE, 0L);
        e.putInt(KEY_FAIL, 0);
        e.apply();
    }

    public static void refreshToken(Context c, String token, String sid) {
        if (token == null) {
            return;
        }
        SharedPreferences.Editor e = prefs(c).edit();
        e.putString(KEY_TOKEN, token);
        if (sid != null) {
            e.putString(KEY_SID, sid);
        }
        // 登录恢复：清掉暂停并重启服务
        e.putLong(KEY_PAUSE, 0L);
        e.apply();
        if (enabled(c)) {
            start(c);
        }
    }

    /** 关闭入口已删除：任何 disarm 调用都只做一次健康检查并让服务继续运行。 */
    public static void disarm(Context c) {
        prefs(c).edit().putBoolean(KEY_ON, true).putLong(KEY_PAUSE, 0L).apply();
        start(c);
        scheduleWake(c, 15);
    }

    public static void stop(Context c) {
        try {
            c.stopService(new Intent(c, AutoSignService.class));
        } catch (Throwable t) {
            // ignore
        }
    }

    public static void start(Context c) {
        try {
            Intent i = new Intent(c, AutoSignService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Throwable t) {
            // ignore
        }
    }

    /* ---------- 定时唤醒：防止服务被系统杀掉后彻底不动 ---------- */
    /** 到点精确唤醒：签到窗口一开就立刻把页面拉起来提交。 */
    static void scheduleAt(Context c, long atMs) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(c, AlarmReceiver.class);
            int flags = Build.VERSION.SDK_INT >= 23
                    ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    : PendingIntent.FLAG_UPDATE_CURRENT;
            PendingIntent pi = PendingIntent.getBroadcast(c, 2002, i, flags);
            long at = atMs - 2000L;
            long now = System.currentTimeMillis();
            if (at < now + 1000L) {
                at = now + 1000L;
            }
            if (Build.VERSION.SDK_INT >= 23) {
                try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                } catch (Throwable t) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                }
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (Throwable t) {
            // ignore
        }
    }

    static void scheduleWake(Context c, int minutes) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(c, AlarmReceiver.class);
            int flags = Build.VERSION.SDK_INT >= 23
                    ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    : PendingIntent.FLAG_UPDATE_CURRENT;
            PendingIntent pi = PendingIntent.getBroadcast(c, 2001, i, flags);
            long at = System.currentTimeMillis() + minutes * 60 * 1000L;
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (Throwable t) {
            // ignore
        }
    }

    static void cancelWake(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(c, AlarmReceiver.class);
            int flags = Build.VERSION.SDK_INT >= 23
                    ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    : PendingIntent.FLAG_UPDATE_CURRENT;
            am.cancel(PendingIntent.getBroadcast(c, 2001, i, flags));
        } catch (Throwable t) {
            // ignore
        }
    }

    public static void markDone(Context c, String id) {
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(KEY_DONE, "[]"));
            JSONArray out = new JSONArray();
            out.put(String.valueOf(id));
            for (int i = 0; i < arr.length() && out.length() < 200; i++) {
                if (!String.valueOf(arr.get(i)).equals(String.valueOf(id))) {
                    out.put(arr.get(i));
                }
            }
            prefs(c).edit().putString(KEY_DONE, out.toString()).apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    static boolean isDone(Context c, String id) {
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(KEY_DONE, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                if (String.valueOf(arr.get(i)).equals(String.valueOf(id))) {
                    return true;
                }
            }
        } catch (Throwable t) {
            // ignore
        }
        return false;
    }

    static void saveRaw(Context c, String raw) {
        try {
            prefs(c).edit().putString(KEY_LASTRAW, raw == null ? "" : raw.substring(0, Math.min(400, raw.length()))).apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    public static String lastRaw(Context c) {
        return prefs(c).getString(KEY_LASTRAW, "");
    }

    static void log(Context c, String msg, boolean ok) {
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(KEY_LOG, "[]"));
            JSONArray out = new JSONArray();
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("ok", ok);
            o.put("msg", msg == null ? "" : msg);
            out.put(o);
            for (int i = 0; i < arr.length() && out.length() < 30; i++) {
                out.put(arr.get(i));
            }
            prefs(c).edit().putString(KEY_LOG, out.toString()).apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    public static void setUa(Context c, String ua) {
        if (ua != null && ua.length() > 10) {
            prefs(c).edit().putString(KEY_UA, ua).apply();
        }
    }

    static String getUa(Context c) {
        String ua = prefs(c).getString(KEY_UA, "");
        return (ua == null || ua.length() < 10) ? "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36" : ua;
    }

    public static void clearBackoff(Context c) {
        prefs(c).edit().putLong(KEY_PAUSE, 0L).putInt(KEY_FAIL, 0).apply();
    }

    public static String statusJson(Context c) {
        try {
            JSONObject o = new JSONObject();
            o.put("on", enabled(c));
            o.put("pauseUntil", prefs(c).getLong(KEY_PAUSE, 0L));
            o.put("fail", prefs(c).getInt(KEY_FAIL, 0));
            o.put("plan", new JSONArray(prefs(c).getString(KEY_PLAN, "[]")));
            o.put("done", new JSONArray(prefs(c).getString(KEY_DONE, "[]")));
            o.put("log", new JSONArray(prefs(c).getString(KEY_LOG, "[]")));
            return o.toString();
        } catch (Throwable t) {
            return "{\"on\":false,\"plan\":[],\"done\":[],\"log\":[]}";
        }
    }

    /** 每分钟检查：窗口一开就由原生直接提交（不再依赖网页 JS，网页在后台会被冻结）。 */
    static boolean tick(Context c) {
        if (!enabled(c)) {
            return false;
        }
        long now = System.currentTimeMillis();
        String token = prefs(c).getString(KEY_TOKEN, "");
        String sid = prefs(c).getString(KEY_SID, "");
        if (token == null || token.length() == 0) {
            return false;
        }
        if (now < prefs(c).getLong(KEY_PAUSE, 0L)) {
            return false;
        }
        prefs(c).edit().putLong("last_tick", now).apply();
        boolean changed = false;
        try {
            JSONArray plan = new JSONArray(prefs(c).getString(KEY_PLAN, "[]"));
            if (plan.length() == 0) {
                return false;
            }
            for (int i = 0; i < plan.length(); i++) {
                JSONObject p = plan.optJSONObject(i);
                if (p == null) {
                    continue;
                }
                String id = p.optString("id", "");
                if (id.length() == 0) {
                    continue;
                }
                String name = p.optString("name", id);
                if (isDone(c, id)) {
                    removePlan(c, id);
                    changed = true;
                    continue;
                }
                long open = p.optLong("openAt", 0L);
                long close = p.optLong("closeAt", 0L);
                if (close > 0 && now > close + 5 * 60 * 1000L) {
                    removePlan(c, id);
                    changed = true;
                    log(c, "已过期移除：" + name, false);
                    continue;
                }
                if (now < open - 60 * 1000L) {
                    continue;
                }
                long lastTry = prefs(c).getLong("last_try_" + id, 0L);
                if (now - lastTry < 3 * 60 * 1000L) {
                    continue;
                }
                prefs(c).edit().putLong("last_try_" + id, now).apply();

                String r = submit(c, token, sid, id,
                        p.optDouble("lat", 0), p.optDouble("lng", 0), p.optString("addr", ""));
                if (r == null) {
                    markDone(c, id);
                    removePlan(c, id);
                    changed = true;
                    log(c, "已自动签到：" + name, true);
                    Notifier.post(c, "PU++ 签到成功", name);
                    continue;
                }
                if (r.startsWith("DONE:")) {
                    markDone(c, id);
                    removePlan(c, id);
                    changed = true;
                    log(c, "已在 PU 签到过，移出队列：" + name + "（" + r.substring(5) + "）", true);
                    continue;
                }
                if (r.startsWith("EARLY:")) {
                    String em = prefs(c).getString("last_msg_" + id, "");
                    if (!r.equals(em)) {
                        prefs(c).edit().putString("last_msg_" + id, r).apply();
                        log(c, "通道还没开：" + name + "（" + r.substring(6) + "）", false);
                    }
                    continue;
                }
                if (r.startsWith("AUTH:")) {
                    prefs(c).edit().putLong(KEY_PAUSE, now + PAUSE_MS).apply();
                    log(c, "登录凭证失效，暂停 5 分钟：" + name, false);
                    return changed;
                }
                String lastMsg = prefs(c).getString("last_msg_" + id, "");
                if (!r.equals(lastMsg)) {
                    prefs(c).edit().putString("last_msg_" + id, r).apply();
                    log(c, "签到未成功（" + name + "）：" + r, false);
                }
            }
        } catch (Throwable t) {
            log(c, "自动签到异常：" + t, false);
        }
        return changed;
    }

    /** 上一次真正跑检查的时间，用来在常驻通知里显示“守护还活着”。 */
    static long lastTick(Context c) {
        return prefs(c).getLong("last_tick", 0L);
    }

    static void removePlan(Context c, String id) {
        try {
            JSONArray plan = new JSONArray(prefs(c).getString(KEY_PLAN, "[]"));
            JSONArray out = new JSONArray();
            for (int i = 0; i < plan.length(); i++) {
                JSONObject p = plan.optJSONObject(i);
                if (p == null) {
                    continue;
                }
                if (!String.valueOf(p.optString("id", "")).equals(String.valueOf(id))) {
                    out.put(p);
                }
            }
            prefs(c).edit().putString(KEY_PLAN, out.toString()).apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    static String esc(String s) {
        StringBuilder b = new StringBuilder();
        if (s == null) {
            return "";
        }
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"' || ch == '\\') {
                b.append('\\').append(ch);
            } else if (ch == '\n') {
                b.append("\\n");
            } else if (ch == '\r') {
                b.append("\\r");
            } else {
                b.append(ch);
            }
        }
        return b.toString();
    }


    /** 手动诊断：直接用当前 token 试一次签到，把服务端原话返回给页面。 */
    public static String diagnose(Context c, String id, double lat, double lng) {
        String token = prefs(c).getString(KEY_TOKEN, "");
        String sid = prefs(c).getString(KEY_SID, "");
        if (token == null || token.length() == 0) {
            return "本地没有保存登录凭证：请先打开 App 登录，再开启自动签到";
        }
        try {
            String body = "{\"activityId\":\"" + id + "\",\"latitude\":" + lat + ",\"longitude\":" + lng + "}";
            String raw = postJson(c, "/apis/activity/signInGps", body, token, sid);
            saveRaw(c, raw);
            return raw;
        } catch (Throwable t) {
            return "请求异常：" + t;
        }
    }

    /**
     * 直接提交签到。返回 null=成功；"DONE:"=服务端说已签过；"EARLY:"=通道没开；
     * "AUTH:"=登录失效；其他=失败原话。
     */
    static String submit(Context c, String token, String sid, String id, double lat, double lng, String addr) {
        String a = esc(addr);
        boolean numeric = id.matches("\\d+");
        String numBody = "{\"activityId\":" + id + ",\"latitude\":" + lat + ",\"longitude\":" + lng
                + ",\"signInAddress\":\"" + a + "\"}";
        String strBody = "{\"activityId\":\"" + id + "\",\"latitude\":" + lat + ",\"longitude\":" + lng
                + ",\"signInAddress\":\"" + a + "\"}";
        String[] bodies = numeric ? new String[] { numBody, strBody } : new String[] { strBody };
        String last = "";
        for (int i = 0; i < bodies.length; i++) {
            try {
                String raw = postJson(c, "/apis/activity/signInGps", bodies[i], token, sid);
                saveRaw(c, raw);
                JSONObject j = new JSONObject(raw);
                int code = j.optInt("code", -1);
                String msg = j.optString("msg", j.optString("message", ""));
                if (code == 0) {
                    return null;
                }
                if (code == 401 || code == 403) {
                    return "AUTH:code" + code;
                }
                if (msg.contains("已签到") || msg.contains("已参加") || msg.contains("重复")) {
                    return "DONE:" + msg;
                }
                if (msg.contains("未开始") || msg.contains("未到") || msg.contains("还没开始")) {
                    return "EARLY:" + msg;
                }
                last = msg.length() > 0 ? msg : ("代码 " + code);
            } catch (Throwable t) {
                last = String.valueOf(t.getMessage());
            }
        }
        return last;
    }

    static String postJson(Context ctx, String path, String body, String token, String sid) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(API + path).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("Authorization", "Bearer " + token + ":" + sid);
        c.setRequestProperty("token", token);
        c.setRequestProperty("sid", sid);
        c.setRequestProperty("platform", "android");
        c.setRequestProperty("X-Requested-With", "com.xyhui");
        c.setRequestProperty("User-Agent", getUa(ctx));
        c.setRequestProperty("Origin", "https://class.pocketuni.net");
        c.setRequestProperty("Referer", "https://class.pocketuni.net/");
        c.setRequestProperty("Accept", "application/json, text/plain, */*");
        OutputStream os = c.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.flush();
        os.close();
        int code = c.getResponseCode();
        if (code == 401 || code == 403) {
            return "{\"code\":401,\"msg\":\"HTTP " + code + "\"}";
        }
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            in.close();
        }
        c.disconnect();
        return new String(bos.toByteArray(), "UTF-8");
    }
}
