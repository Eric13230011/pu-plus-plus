package app.pufinder.tool;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 原生兜底面板：页面里的「定位签到」标签才是主入口，
 * 这里只在注入脚本没跑起来时提供同一套开关（开启/停止/打开 PU/去设置）。
 */
public final class LocationPanel {

    private static final int ACCENT = 0xFFF26B1D;
    private static final int INK = 0xFF22201D;
    private static final int MUTED = 0xFF7A756D;
    private static final int REQ_PERM = 0x5101;
    private static final String[] PU_PACKAGES = new String[] {"com.xyhui", "com.tiangongwang.PocketUni"};

    private LocationPanel() {
    }

    public static void show(final Activity a) {
        if (a == null || a.isFinishing()) {
            return;
        }
        final SharedPreferences p = MockLoc.prefs(a);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFFF6F4F0);
        int pad = dp(a, 16);
        root.setPadding(pad, pad, pad, pad);

        final TextView status = new TextView(a);
        status.setTextSize(13f);
        status.setTextColor(MUTED);
        status.setPadding(0, 0, 0, dp(a, 8));
        root.addView(status);

        final EditText latIn = field(a, "纬度", InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        final EditText lngIn = field(a, "经度", InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        latIn.setText(p.getString("lat", MockLoc.DEF_LAT));
        lngIn.setText(p.getString("lng", MockLoc.DEF_LNG));
        root.addView(latIn);
        root.addView(lngIn);

        LinearLayout row1 = new LinearLayout(a);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(a, 10), 0, 0);
        Button on = smallButton(a, "开启", ACCENT, Color.WHITE);
        Button off = smallButton(a, "停止", 0xFFFFFFFF, INK);
        Button pu = smallButton(a, "打开 PU", 0xFFFFFFFF, INK);
        row1.addView(on, weight());
        row1.addView(off, weight());
        row1.addView(pu, weight());
        root.addView(row1);

        Button setApp = smallButton(a, "模拟位置设置（进阶）", 0xFFFFFFFF, INK);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(a, 8);
        root.addView(setApp, lp);

        TextView tip = new TextView(a);
        tip.setTextSize(11f);
        tip.setTextColor(MUTED);
        tip.setPadding(0, dp(a, 12), 0, 0);
        tip.setText("直接签到不需要这里；这一档只是让 PU 官方客户端也读到这个坐标。");
        root.addView(tip);

        final ScrollView sc = new ScrollView(a);
        sc.addView(root);

        final AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle("定位签到 · 兜底面板")
                .setView(sc)
                .setNegativeButton("关闭", null)
                .create();

        final Runnable paint = new Runnable() {
            @Override
            public void run() {
                boolean on_ = MockLoc.active();
                status.setText((on_ ? "运行中 " : "未开启 ")
                        + p.getString("lat", MockLoc.DEF_LAT) + ", " + p.getString("lng", MockLoc.DEF_LNG)
                        + (MockLoc.mockAllowed(a) ? "" : "（未设为模拟位置应用）"));
            }
        };

        on.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    double la = Double.parseDouble(latIn.getText().toString().trim());
                    double ln = Double.parseDouble(lngIn.getText().toString().trim());
                    applyTarget(a, la, ln, "", true);
                } catch (Throwable t) {
                    Toast.makeText(a, "经纬度格式不对", Toast.LENGTH_SHORT).show();
                }
                paint.run();
            }
        });
        off.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopMock(a);
                paint.run();
            }
        });
        pu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!launchPu(a)) {
                    Toast.makeText(a, "没找到 PU 客户端", Toast.LENGTH_SHORT).show();
                }
            }
        });
        setApp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    a.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                } catch (Throwable t) {
                    Toast.makeText(a, "打不开开发者选项", Toast.LENGTH_SHORT).show();
                }
            }
        });
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                paint.run();
            }
        });
        try {
            dlg.show();
            ensurePermissions(a);
        } catch (Throwable t) {
            // ignore
        }
    }

    public static void applyTarget(Activity a, double lat, double lng, String name, boolean toast) {
        if (a == null) {
            return;
        }
        MockLoc.remember(a, lat, lng, name == null ? "" : name);
        MockLoc.prefs(a).edit().putBoolean("want_on", true).apply();
        ensurePermissions(a);
        boolean ok = MockLoc.start(a.getApplicationContext(), lat, lng);
        try {
            Intent svc = new Intent(a.getApplicationContext(), MockService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                a.getApplicationContext().startForegroundService(svc);
            } else {
                a.getApplicationContext().startService(svc);
            }
        } catch (Throwable t) {
            // 前台服务起不来也不影响进程内推送
        }
        if (!ok && !MockLoc.mockAllowed(a)) {
            Toast.makeText(a, "未获模拟定位授权：开发者选项里选中 PU++ 后再开启", Toast.LENGTH_LONG).show();
        } else if (toast) {
            Toast.makeText(a, "系统模拟定位已开启：" + lat + ", " + lng, Toast.LENGTH_SHORT).show();
        }
    }

    public static void stopMock(Activity a) {
        if (a == null) {
            return;
        }
        try {
            a.getApplicationContext().stopService(new Intent(a.getApplicationContext(), MockService.class));
        } catch (Throwable t) {
            // ignore
        }
        MockLoc.stop(a.getApplicationContext());
        MockLoc.prefs(a).edit().putBoolean("want_on", false).apply();
    }

    public static boolean launchPu(Activity a) {
        if (a == null) {
            return false;
        }
        for (int i = 0; i < PU_PACKAGES.length; i++) {
            try {
                Intent it = a.getPackageManager().getLaunchIntentForPackage(PU_PACKAGES[i]);
                if (it != null) {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    a.startActivity(it);
                    return true;
                }
            } catch (Throwable t) {
                // try next
            }
        }
        return false;
    }

    private static void ensurePermissions(Activity a) {
        if (Build.VERSION.SDK_INT < 23) {
            return;
        }
        try {
            boolean needLoc = a.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED;
            boolean needNoti = Build.VERSION.SDK_INT >= 33
                    && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED;
            if (needLoc && needNoti) {
                a.requestPermissions(new String[] {
                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                        android.Manifest.permission.ACCESS_COARSE_LOCATION,
                        "android.permission.POST_NOTIFICATIONS"}, REQ_PERM);
            } else if (needLoc) {
                a.requestPermissions(new String[] {
                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                        android.Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_PERM);
            } else if (needNoti) {
                a.requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, REQ_PERM);
            }
        } catch (Throwable t) {
            // ignore
        }
    }

    private static EditText field(Context c, String hint, int inputType) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(INK);
        e.setTextSize(14f);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setBackgroundColor(Color.WHITE);
        int pad = dp(c, 10);
        e.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        e.setLayoutParams(lp);
        return e;
    }

    private static Button smallButton(Context c, String text, int bg, int fg) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(13f);
        b.setTextColor(fg);
        b.setBackgroundColor(bg);
        int pad = dp(c, 6);
        b.setPadding(pad, pad, pad, pad);
        b.setMinHeight(dp(c, 40));
        return b;
    }

    private static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private static int dp(Context c, int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }
}
