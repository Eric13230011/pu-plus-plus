package app.pufinder.tool;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.widget.Toast;

/**
 * 注入到 WebView 的第二个桥接对象 window.PuLoc。
 * 主流程（地图选点 + 直连签到）走网页层，这里只提供坐标存取、预设与可选的系统模拟定位。
 */
public class PuLocBridge {

    private final Activity activity;

    public PuLocBridge(Activity a) {
        this.activity = a;
    }

    @JavascriptInterface
    public void open() {
        run(new Runnable() {
            @Override
            public void run() {
                LocationPanel.show(activity);
            }
        });
    }

    @JavascriptInterface
    public void setMock(final double lat, final double lng) {
        run(new Runnable() {
            @Override
            public void run() {
                LocationPanel.applyTarget(activity, lat, lng, MockLoc.name(activity), false);
            }
        });
    }

    @JavascriptInterface
    public void stopMock() {
        run(new Runnable() {
            @Override
            public void run() {
                LocationPanel.stopMock(activity);
            }
        });
    }

    @JavascriptInterface
    public boolean saveTarget(final double lat, final double lng, final String name) {
        MockLoc.remember(activity, lat, lng, name == null ? "" : name);
        return true;
    }

    @JavascriptInterface
    public String info() {
        return MockLoc.info(activity);
    }

    @JavascriptInterface
    public String presets() {
        return MockLoc.presets(activity).toString();
    }

    /* ---------- 按活动隔离的预设 ---------- */
    @JavascriptInterface
    public String presetsOf(final String scope) {
        return MockLoc.presetsOf(activity, scope).toString();
    }

    @JavascriptInterface
    public boolean addPresetOf(final String scope, final String name, final double lat, final double lng) {
        MockLoc.addPresetOf(activity, scope, name == null || name.length() == 0 ? "未命名" : name, lat, lng);
        return true;
    }

    @JavascriptInterface
    public boolean delPresetOf(final String scope, final int index) {
        MockLoc.dropPresetOf(activity, scope, index);
        return true;
    }

    @JavascriptInterface
    public boolean addPreset(final String name, final double lat, final double lng) {
        MockLoc.addPreset(activity, name == null || name.length() == 0 ? "未命名" : name, lat, lng);
        return true;
    }

    @JavascriptInterface
    public boolean delPreset(final int index) {
        MockLoc.dropPreset(activity, index);
        return true;
    }

    @JavascriptInterface
    public void mockAppSettings() {
        run(new Runnable() {
            @Override
            public void run() {
                try {
                    activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                    Toast.makeText(activity, "在「选择模拟位置信息应用」里选中 PU++", Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Toast.makeText(activity, "打不开开发者选项，请手动到系统设置里选", Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    @JavascriptInterface
    public boolean openPu() {
        return LocationPanel.launchPu(activity);
    }

    /* ---------- 自动签到 ---------- */
    @JavascriptInterface
    public void armAutoSign(final String planJson, final String token, final String sid) {
        run(new Runnable() {
            @Override
            public void run() {
                AutoSign.arm(activity, planJson, token, sid);
                AutoSign.start(activity);
                Toast.makeText(activity, "自动签到已开启", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @JavascriptInterface
    public void armAutoSignQuiet(final String planJson, final String token, final String sid) {
        run(new Runnable() {
            @Override
            public void run() {
                AutoSign.arm(activity, planJson, token, sid);
                AutoSign.start(activity);
            }
        });
    }

    @JavascriptInterface
    public void disarmAutoSign() {
        run(new Runnable() {
            @Override
            public void run() {
                AutoSign.disarm(activity);
                Toast.makeText(activity, "自动签到已关闭", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @JavascriptInterface
    public void refreshAutoSignToken(final String token, final String sid) {
        AutoSign.refreshToken(activity, token, sid);
    }

    @JavascriptInterface
    public String autoSignStatus() {
        return AutoSign.statusJson(activity);
    }

    @JavascriptInterface
    public boolean markAutoSignDone(final String id) {
        AutoSign.markDone(activity, id);
        return true;
    }

    /** 登录成功后弹一次：说明 + 申请通知权限 + 引导忽略电池优化。 */
    @JavascriptInterface
    public void requestSetupPermissions() {
        run(new Runnable() {
            @Override
            public void run() {
                final android.content.SharedPreferences p =
                        activity.getSharedPreferences("pu_setup", android.content.Context.MODE_PRIVATE);
                boolean done = p.getBoolean("perm_done", false);
                boolean needNoti = false;
                try {
                    needNoti = Build.VERSION.SDK_INT >= 33
                            && activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                            != android.content.pm.PackageManager.PERMISSION_GRANTED;
                } catch (Throwable t) {
                    // ignore
                }
                if (done && !needNoti) {
                    return;
                }
                new android.app.AlertDialog.Builder(activity)
                        .setTitle("开启自动签到需要两项授权")
                        .setMessage("1）通知权限：签到结果用通知告诉你（没有它你看不到成功/失败）\n"
                                + "2）忽略电池优化：让后台自动签到不被系统清掉\n\n"
                                + "两项都可以在系统设置里随时改。")
                        .setPositiveButton("去授权", new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                p.edit().putBoolean("perm_done", true).apply();
                                java.util.ArrayList<String> need = new java.util.ArrayList<String>();
                                try {
                                    if (Build.VERSION.SDK_INT >= 33
                                            && activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                                            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                        need.add("android.permission.POST_NOTIFICATIONS");
                                    }
                                } catch (Throwable t) {
                                    // ignore
                                }
                                if (!need.isEmpty()) {
                                    activity.requestPermissions(need.toArray(new String[0]), 0x5202);
                                }
                                askBattery();
                            }
                        })
                        .setNegativeButton("稍后", new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                p.edit().putBoolean("perm_done", true).apply();
                            }
                        })
                        .show();
            }
        });
    }

    private void askBattery() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    activity.getSystemService(Activity.POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(activity.getPackageName())) {
                Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                i.setData(android.net.Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(i);
            }
        } catch (Throwable t) {
            try {
                activity.startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable t2) {
                // ignore
            }
        }
    }

    /** 只做通知/电池检查（卡片上的按钮用）。 */
    @JavascriptInterface
    public void requestKeepAlive() {
        run(new Runnable() {
            @Override
            public void run() {
                askBattery();
            }
        });
    }

    /* ---------- 登录态本地留存（cookie/localStorage 兜底） ---------- */
    @JavascriptInterface
    public void saveSession(final String json) {
        try {
            activity.getSharedPreferences("pu_setup", android.content.Context.MODE_PRIVATE)
                    .edit().putString("session", json == null ? "" : json).apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    @JavascriptInterface
    public String loadSession() {
        try {
            return activity.getSharedPreferences("pu_setup", android.content.Context.MODE_PRIVATE)
                    .getString("session", "");
        } catch (Throwable t) {
            return "";
        }
    }

    @JavascriptInterface
    public boolean setAutoUa(final String ua) {
        AutoSign.setUa(activity, ua);
        return true;
    }

    /** 页面内自动签到完成后回传结果（原生只负责通知 + 记录，不再打接口）。 */
    @JavascriptInterface
    public void notifyAutoDone(final String name, final String coord) {
        AutoSign.markDone(activity, name);
        AutoSign.log(activity, "已自动签到：" + name + "（" + coord + "）", true);
        Notifier.post(activity, "PU++ 自动签到成功", name + " · " + coord);
    }

    @JavascriptInterface
    public void notifyAutoFail(final String name, final String msg) {
        AutoSign.log(activity, "签到未成功（" + name + "）：" + msg, false);
        Notifier.post(activity, "PU++ 签到未成功", name + "：" + msg);
    }

    /** 诊断：用当前 token 真打一次 signInGps，把服务端原话返回给页面。 */
    @JavascriptInterface
    public String diagnoseAutoSign(final String id, final double lat, final double lng) {
        return AutoSign.diagnose(activity, id, lat, lng);
    }

    /** 页面每发一个带 Authorization 的请求，就把活 token 同步给后台。 */
    @JavascriptInterface
    public void setLiveToken(final String token, final String sid) {
        AutoSign.updateLiveToken(activity, token, sid);
    }

    @JavascriptInterface
    public void retryAutoSignNow() {        run(new Runnable() {
            @Override
            public void run() {
                AutoSign.clearBackoff(activity);
                if (AutoSign.enabled(activity)) {
                    AutoSign.start(activity);
                    Toast.makeText(activity, "已立即重试", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @JavascriptInterface
    public void keepAutoSignAlive() {
        run(new Runnable() {
            @Override
            public void run() {
                try {
                    if (AutoSign.enabled(activity)) {
                        AutoSign.start(activity);
                    }
                } catch (Throwable t) {
                    // ignore
                }
            }
        });
    }

    /* ---------- 团队内部更新 ---------- */
    @JavascriptInterface
    public void openTeamUpdate() {
        run(new Runnable() {
            @Override
            public void run() {
                TeamUpdater.open(activity);
            }
        });
    }

    @JavascriptInterface
    public void checkTeamUpdate() {
        run(new Runnable() {
            @Override
            public void run() {
                TeamUpdater.check(activity);
            }
        });
    }

    @JavascriptInterface
    public String teamChannel() {
        return TeamUpdater.channel(activity);
    }

    @JavascriptInterface
    public boolean setTeamChannel(final String url) {
        TeamUpdater.setChannel(activity, url);
        return true;
    }

    @JavascriptInterface
    public String teamVersion() {
        return TeamUpdater.versionText(activity);
    }

    @JavascriptInterface
    public int teamVersionCode() {
        return TeamUpdater.versionCode(activity);
    }

    @JavascriptInterface
    public void installUpdate(final String url, final String sha, final String vname) {
        run(new Runnable() {
            @Override
            public void run() {
                TeamUpdater.download(activity, url, sha, vname == null ? "new" : vname);
            }
        });
    }

    @JavascriptInterface
    public boolean hasSmsPerm() {
        return SmsSender.allowed(activity);
    }

    @JavascriptInterface
    public void requestSmsPerm() {
        run(new Runnable() {
            @Override
            public void run() {
                try {
                    if (Build.VERSION.SDK_INT >= 23) {
                        activity.requestPermissions(new String[]{"android.permission.SEND_SMS"}, 2077);
                    }
                } catch (Throwable t) {
                    // ignore
                }
            }
        });
    }

    @JavascriptInterface
    public boolean sendSms(final String number, final String text) {
        return SmsSender.send(activity, number, text);
    }

    @JavascriptInterface
    public void scheduleAt(final long atMs) {
        AutoSign.scheduleAt(activity, atMs);
    }

    @JavascriptInterface
    public void toast(final String msg) {
        run(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(activity, msg == null ? "" : msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /* ---------- 匿名客户端统计用的设备信息（只读版本与系统属性，不含账号等个人信息） ---------- */

    private static String sysProp(String key) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method get = sp.getMethod("get", String.class, String.class);
            Object v = get.invoke(null, key, "");
            return v instanceof String ? ((String) v).trim() : "";
        } catch (Throwable t) {
            return "";
        }
    }

    /** 从字符串中提取版本号：majorMinor=true 取 x.y（OS2.0 → 2.0），否则取主版本号。 */
    private static String firstNum(String s, boolean majorMinor) {
        try {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile("(\\d+)(?:\\.(\\d+))?").matcher(s == null ? "" : s);
            if (m.find()) {
                if (majorMinor && m.group(2) != null) return m.group(1) + "." + m.group(2);
                return m.group(1);
            }
        } catch (Throwable t) {
            // ignore
        }
        return "";
    }

    /** 返回 {ROM 名称, ROM 版本}；识别不出时返回空字符串。 */
    private static String[] detectRom() {
        String hyper = sysProp("ro.mi.os.version.name");
        String hyperInc = sysProp("ro.mi.os.version.incremental");
        if (!hyper.isEmpty() || !hyperInc.isEmpty()) {
            // HyperOS：ro.mi.os.version.name 形如 OS2.0
            String ver = firstNum(!hyper.isEmpty() ? hyper : hyperInc, true);
            return new String[]{"HyperOS", ver};
        }
        String miui = sysProp("ro.miui.ui.version.name");
        if (!miui.isEmpty()) {
            return new String[]{"MIUI", firstNum(miui, true)};
        }
        String vivoName = sysProp("ro.vivo.os.name");
        String vivoVer = sysProp("ro.vivo.os.version");
        if (!vivoName.isEmpty() || !vivoVer.isEmpty()) {
            String name = vivoName.isEmpty() ? "OriginOS" : vivoName;
            String lower = name.toLowerCase();
            if (lower.contains("origin")) name = "OriginOS";
            else if (lower.contains("funtouch")) name = "Funtouch OS";
            String ver = firstNum(vivoVer, false);
            // vivo 内部版本号：OriginOS 5 为 15.x、6 为 16.x……对外显示为主版本减 10
            if (name.equals("OriginOS")) {
                try {
                    int n = Integer.parseInt(ver);
                    if (n >= 10) ver = String.valueOf(n - 10);
                } catch (Throwable t) {
                    // ignore
                }
            }
            return new String[]{name, ver};
        }
        String realme = sysProp("ro.build.version.realmeui");
        if (!realme.isEmpty()) return new String[]{"realme UI", firstNum(realme, true)};
        String oxygen = sysProp("ro.build.version.oxygenos");
        if (!oxygen.isEmpty()) return new String[]{"OxygenOS", firstNum(oxygen, true)};
        String oppo = sysProp("ro.build.version.opporom");
        if (!oppo.isEmpty()) return new String[]{"ColorOS", firstNum(oppo, true)};
        String oplus = sysProp("ro.build.version.oplusrom");
        if (!oplus.isEmpty()) {
            String name = "ColorOS";
            String brand = (Build.BRAND == null ? "" : Build.BRAND).toLowerCase();
            String manu = (Build.MANUFACTURER == null ? "" : Build.MANUFACTURER).toLowerCase();
            if (brand.contains("realme") || manu.contains("realme")) name = "realme UI";
            else if (brand.contains("oneplus") || manu.contains("oneplus")) name = "OxygenOS";
            return new String[]{name, firstNum(oplus, true)};
        }
        String magic = sysProp("ro.build.version.magic");
        if (!magic.isEmpty()) return new String[]{"MagicOS", firstNum(magic, true)};
        String harmony = sysProp("hw_sc.build.platform.version");
        if (!harmony.isEmpty()) return new String[]{"HarmonyOS", firstNum(harmony, true)};
        String emui = sysProp("ro.build.version.emui");
        if (!emui.isEmpty()) return new String[]{"EMUI", firstNum(emui, true)};
        String oneui = sysProp("ro.build.version.oneui");
        if (!oneui.isEmpty()) {
            String ver;
            try {
                int v = Integer.parseInt(oneui.trim());
                ver = (v / 10000) + "." + ((v % 10000) / 100);
            } catch (Throwable t) {
                ver = firstNum(oneui, true);
            }
            return new String[]{"One UI", ver};
        }
        return new String[]{"", ""};
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < 0x20 || c > 0x7e) out.append(String.format("\\u%04x", (int) c));
            else out.append(c);
        }
        return out.toString();
    }

    private static void appendJsonField(StringBuilder sb, String key, String val) {
        sb.append('"').append(key).append("\":\"").append(escapeJson(val)).append('"');
    }

    /** 匿名统计用的客户端信息 JSON：{pkg, ver, vc, android, sdk, rom, romVer}。 */
    @JavascriptInterface
    public String statsInfo() {
        String pkg = "", ver = "", rom = "", romVer = "";
        int vc = 0;
        try {
            android.content.pm.PackageInfo pi =
                    activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            pkg = pi.packageName == null ? "" : pi.packageName;
            ver = pi.versionName == null ? "" : pi.versionName;
            vc = pi.versionCode;
        } catch (Throwable t) {
            // ignore
        }
        try {
            String[] r = detectRom();
            rom = r[0];
            romVer = r[1];
        } catch (Throwable t) {
            // ignore
        }
        String release = Build.VERSION.RELEASE == null ? "" : Build.VERSION.RELEASE;
        StringBuilder sb = new StringBuilder(160);
        sb.append('{');
        appendJsonField(sb, "pkg", pkg);
        sb.append(',');
        appendJsonField(sb, "ver", ver);
        sb.append(',');
        sb.append("\"vc\":").append(vc).append(',');
        appendJsonField(sb, "android", release);
        sb.append(',');
        sb.append("\"sdk\":").append(Build.VERSION.SDK_INT).append(',');
        appendJsonField(sb, "rom", rom);
        sb.append(',');
        appendJsonField(sb, "romVer", romVer);
        sb.append('}');
        return sb.toString();
    }

    private void run(Runnable r) {
        try {
            activity.runOnUiThread(r);
        } catch (Throwable t) {
            // ignore
        }
    }
}
