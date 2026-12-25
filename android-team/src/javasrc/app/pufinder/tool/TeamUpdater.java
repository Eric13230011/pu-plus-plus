package app.pufinder.tool;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * 团队内部更新通道：读取一个 latest.json（versionCode / versionName / apkUrl / sha256 / notes），
 * 比当前版本新就下载、校验、调系统安装器。通道地址存在本机，两个开发者各填各自的地址即可。
 */
public final class TeamUpdater {

    static final String PREFS = "pu_team";
    static final String KEY_CHANNEL = "channel";
    static final String DEFAULT_CHANNEL = "";

    private TeamUpdater() {
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String channel(Context c) {
        return prefs(c).getString(KEY_CHANNEL, DEFAULT_CHANNEL);
    }

    public static void setChannel(Context c, String url) {
        prefs(c).edit().putString(KEY_CHANNEL, url == null ? "" : url.trim()).apply();
    }

    public static String versionText(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName + " (" + pi.versionCode + ")";
        } catch (Throwable t) {
            return "?";
        }
    }

    static int versionCode(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 面板：看当前通道 / 改通道 / 立刻检查。 */
    public static void open(final Activity a) {
        if (a == null || a.isFinishing()) {
            return;
        }
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * a.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);

        TextView info = new TextView(a);
        info.setTextSize(13f);
        String ch = channel(a);
        info.setText("当前版本：" + versionText(a) + "\n通道地址：" + (ch.length() == 0 ? "（未设置）" : ch));
        box.addView(info);

        final EditText input = new EditText(a);
        input.setHint("https://…/latest.json");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(ch);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = pad / 2;
        box.addView(input, lp);

        TextView tip = new TextView(a);
        tip.setTextSize(11f);
        tip.setText("填你们自己的 latest.json 地址（HTTP 或 GitHub Raw 都行）。两个人都填同一个地址，就能互相收到对方的版本。");
        tip.setPadding(0, pad / 2, 0, 0);
        box.addView(tip);

        new AlertDialog.Builder(a)
                .setTitle("内部更新")
                .setView(box)
                .setPositiveButton("保存并检查", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        setChannel(a, input.getText().toString());
                        check(a);
                    }
                })
                .setNeutralButton("只保存", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        setChannel(a, input.getText().toString());
                        Toast.makeText(a, "通道已保存", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    /** 拉 latest.json，比较版本。 */
    public static void check(final Activity a) {
        final String ch = channel(a);
        if (ch.length() == 0) {
            open(a);
            return;
        }
        final ProgressDialog pd = new ProgressDialog(a);
        pd.setMessage("正在检查内部更新…");
        pd.setCancelable(false);
        try {
            pd.show();
        } catch (Throwable t) {
            // ignore
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = null;
                JSONObject j = null;
                try {
                    j = new JSONObject(httpGet(ch));
                } catch (Throwable t) {
                    err = t.getMessage() == null ? t.toString() : t.getMessage();
                }
                final JSONObject fj = j;
                final String ferr = err;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            pd.dismiss();
                        } catch (Throwable t) {
                            // ignore
                        }
                        if (ferr != null || fj == null) {
                            new AlertDialog.Builder(a)
                                    .setTitle("检查失败")
                                    .setMessage("读不到通道：\n" + ferr + "\n\n地址：" + ch)
                                    .setPositiveButton("改通道", new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface d, int w) {
                                            open(a);
                                        }
                                    })
                                    .setNegativeButton("关闭", null)
                                    .show();
                            return;
                        }
                        final int remote = fj.optInt("versionCode", 0);
                        final String remoteName = fj.optString("versionName", String.valueOf(remote));
                        int local = versionCode(a);
                        if (remote <= local) {
                            Toast.makeText(a, "已是最新（本地 " + local + "，通道 " + remote + "）", Toast.LENGTH_LONG).show();
                            return;
                        }
                        String notes = fj.optString("notes", "");
                        if (notes.startsWith("[")) {
                            notes = notes.replace("\",\"", "\n· ").replace("[", "· ").replace("\"", "").replace("]", "");
                        }
                        String apkUrl = absolute(ch, fj.optString("apkUrl", ""));
                        final String url = apkUrl;
                        final String sha = fj.optString("sha256", "");
                        new AlertDialog.Builder(a)
                                .setTitle("发现内部版本 v" + remoteName)
                                .setMessage("本地：" + local + " → 通道：" + remote
                                        + (notes.length() == 0 ? "" : "\n\n更新内容：\n" + notes)
                                        + "\n\n包地址：" + apkUrl)
                                .setPositiveButton("下载并安装", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        if (url.length() == 0) {
                                            Toast.makeText(a, "通道里没写 apkUrl", Toast.LENGTH_LONG).show();
                                            return;
                                        }
                                        download(a, url, sha, remoteName);
                                    }
                                })
                                .setNegativeButton("稍后", null)
                                .show();
                    }
                });
            }
        }).start();
    }

    /** 下载 → 校验 sha256 → 调系统安装器。 */
    public static void download(final Activity a, final String url, final String sha, final String vname) {
        final ProgressDialog pd = new ProgressDialog(a);
        pd.setMessage("正在下载 v" + vname + "…");
        pd.setCancelable(false);
        try {
            pd.show();
        } catch (Throwable t) {
            // ignore
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = null;
                File out = null;
                try {
                    File dir = updatesDir(a);
                    if (!dir.exists() && !dir.mkdirs()) {
                        throw new java.io.IOException("无法创建更新目录");
                    }
                    out = new File(dir, "pu-team-" + vname + ".apk");
                    byte[] data = httpBytes(url);
                    if (data == null || data.length < 1024) {
                        throw new java.io.IOException("下载内容为空");
                    }
                    if (sha != null && sha.length() > 0) {
                        String got = sha256(data);
                        if (!sha.equalsIgnoreCase(got)) {
                            throw new java.io.IOException("校验失败：sha256 不一致");
                        }
                    }
                    FileOutputStream fos = new FileOutputStream(out);
                    fos.write(data);
                    fos.flush();
                    fos.close();
                } catch (Throwable t) {
                    err = t.getMessage() == null ? t.toString() : t.getMessage();
                }
                final String ferr = err;
                final File fout = out;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            pd.dismiss();
                        } catch (Throwable t) {
                            // ignore
                        }
                        if (ferr != null || fout == null) {
                            Toast.makeText(a, "下载失败：" + ferr, Toast.LENGTH_LONG).show();
                            return;
                        }
                        install(a, fout);
                    }
                });
            }
        }).start();
    }

    static void install(Activity a, File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + a.getPackageName())));
                Toast.makeText(a, "请允许本应用安装应用，再点一次更新", Toast.LENGTH_LONG).show();
                return;
            } catch (Throwable t) {
                // 继续尝试直接装
            }
        }
        try {
            Uri uri = Uri.parse("content://app.pufinder.tool.updates/" + Uri.encode(apk.getName()));
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(0x10000001); // NEW_TASK | GRANT_READ_URI_PERMISSION
            a.startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(a, "打不开安装器：" + t, Toast.LENGTH_LONG).show();
        }
    }

    static File updatesDir(Context c) {
        File d = c.getExternalFilesDir("updates");
        if (d == null) {
            d = new File(c.getFilesDir(), "updates");
        }
        return d;
    }

    static String absolute(String base, String ref) {
        if (ref == null) {
            return "";
        }
        ref = ref.trim();
        if (ref.length() == 0) {
            return "";
        }
        if (ref.startsWith("http://") || ref.startsWith("https://")) {
            return ref;
        }
        try {
            return new URL(new URL(base), ref).toString();
        } catch (Throwable t) {
            return ref;
        }
    }

    static String httpGet(String url) throws Exception {
        byte[] b = httpBytes(url);
        if (b == null) {
            throw new java.io.IOException("空响应");
        }
        return new String(b, "UTF-8");
    }

    static byte[] httpBytes(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("Cache-Control", "no-cache");
        c.setRequestProperty("User-Agent", "PuFinderApp/team");
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) {
            throw new java.io.IOException("HTTP " + code);
        }
        InputStream in = c.getInputStream();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            bos.write(buf, 0, n);
        }
        in.close();
        c.disconnect();
        return bos.toByteArray();
    }

    static String sha256(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] d = md.digest(data);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length; i++) {
            sb.append(String.format("%02x", d[i]));
        }
        return sb.toString();
    }
}
