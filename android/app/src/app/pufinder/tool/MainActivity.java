package app.pufinder.tool;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends Activity {
    private static final String HOST = "nuist-pu-2026-11.pages.dev";
    private static final String START_URL = "https://" + HOST + "/";
    private static final String PRIVACY_URL = "https://" + HOST + "/privacy.html";
    private static final int PRIVACY_VERSION = 2;
    private static final long AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static final int BG = 0xFFF6F4F0;
    private static final int INK = 0xFF22201D;
    private static final int MUTED = 0xFF7A756D;
    private static final int ACCENT = 0xFFF26B1D;

    private WebView web;
    private LinearLayout offlineView;
    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private long lastBackAt = 0L;
    private boolean checkingUpdate = false;
    private boolean downloading = false;
    private boolean blocked = false;
    // JS 桥线程不能直接调 WebView.getUrl()，由 UI 线程在页面开始时缓存
    private volatile String currentPageUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("pu_app", MODE_PRIVATE);
        if (!Guard.ok(this)) {
            blocked = true;
            Guard.report(this);
            return;
        }
        buildUi();
        if (prefs.getInt("privacy_version", 0) >= PRIVACY_VERSION) {
            startApp();
        } else {
            showConsentDialog();
        }
    }

    private void startApp() {
        if (web == null || isFinishing()) return;
        web.loadUrl(START_URL);
        ui.postDelayed(new Runnable() {
            @Override public void run() { maybeAutoCheck(); }
        }, 3000);
    }

    private void showConsentDialog() {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle("使用前请阅读隐私政策")
                .setMessage("PU++ 不是 PU 官方应用。\n\n"
                        + "登录时输入的学号/手机号和密码仅用于向官方接口验证，应用不保存密码；"
                        + "登录凭证保存在本机用于下次自动登录，退出登录后清除。应用不收集设备信息，也不含广告或统计 SDK。\n\n"
                        + "点击「同意并继续」即表示你已阅读并同意《隐私政策》。")
                .setPositiveButton("同意并继续", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        prefs.edit().putInt("privacy_version", PRIVACY_VERSION).apply();
                        startApp();
                    }
                })
                .setNeutralButton("查看隐私政策", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        openExternal(Uri.parse(PRIVACY_URL));
                        ui.postDelayed(new Runnable() {
                            @Override public void run() { showConsentDialog(); }
                        }, 600);
                    }
                })
                .setNegativeButton("不同意", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        finish();
                    }
                })
                .setCancelable(false)
                .show();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        web = new WebView(this);
        web.setBackgroundColor(BG);
        configureWeb();
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        offlineView = buildOfflineView();
        offlineView.setVisibility(View.GONE);
        root.addView(offlineView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
    }

    private void configureWeb() {
        WebView.setWebContentsDebuggingEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setSaveFormData(false);
        s.setSavePassword(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= 29) {
            s.setForceDark(WebSettings.FORCE_DARK_OFF);
        }
        s.setUserAgentString(s.getUserAgentString() + " PuFinderApp/" + versionName());

        web.addJavascriptInterface(new Bridge(), "PuApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                currentPageUrl = url;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleNavigation(request.getUrl());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                currentPageUrl = url;
                if (isSiteUrl(url)) {
                    offlineView.setVisibility(View.GONE);
                    web.setVisibility(View.VISIBLE);
                    injectAppUi();
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    showOffline();
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient());
    }

    private boolean handleNavigation(Uri uri) {
        if (uri == null) return true;
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.US);
        if ("https".equals(scheme) && HOST.equals(uri.getHost())) {
            return false;
        }
        if ("http".equals(scheme) || "https".equals(scheme)
                || "mailto".equals(scheme) || "tel".equals(scheme)) {
            openExternal(uri);
            return true;
        }
        return true;
    }

    private boolean isSiteUrl(String url) {
        if (url == null) return false;
        Uri u = Uri.parse(url);
        return "https".equalsIgnoreCase(u.getScheme()) && HOST.equalsIgnoreCase(u.getHost());
    }

    private void injectAppUi() {
        String js = "(function(){try{" +
                "if(!window.PuApp)return;" +
                "if(window.__puAppInjected)return;window.__puAppInjected=true;" +
                "var box=document.getElementById('appBox');if(box)box.hidden=false;" +
                "var v=document.getElementById('appVersion');" +
                "if(v)v.textContent='Android 版 v'+PuApp.getVersionName();" +
                "var u=document.getElementById('appUpdate');" +
                "if(u)u.onclick=function(e){e.preventDefault();PuApp.checkUpdate();};" +
                "document.addEventListener('click',function(e){" +
                "var a=e.target&&e.target.closest?e.target.closest('a[href]'):null;if(!a)return;" +
                "if(a.target==='_blank'){e.preventDefault();e.stopPropagation();PuApp.openExternal(a.href);return;}" +
                "if(a.hasAttribute('download')){var h=a.href||'';" +
                "if(h.indexOf('blob:')===0||h.indexOf('data:')===0){" +
                "e.preventDefault();e.stopPropagation();" +
                "fetch(h).then(function(r){return r.blob();}).then(function(b){" +
                "var fr=new FileReader();fr.onload=function(){" +
                "var s=String(fr.result);var i=s.indexOf(',');" +
                "PuApp.saveBase64(a.getAttribute('download')||'export.csv'," +
                "b.type||'application/octet-stream',s.slice(i+1));};" +
                "fr.readAsDataURL(b);}).catch(function(){PuApp.toast('导出失败，请重试');});return;}}" +
                "},true);" +
                "}catch(e){}})();";
        web.evaluateJavascript(js, null);
    }

    private LinearLayout buildOfflineView() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(32), dp(32), dp(32), dp(32));
        box.setBackgroundColor(BG);

        TextView title = new TextView(this);
        title.setText("网络连接失败");
        title.setTextSize(20);
        title.setTextColor(INK);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        TextView desc = new TextView(this);
        desc.setText("登录和活动数据都需要访问 PU 官方接口，请检查网络后重试。");
        desc.setTextSize(14);
        desc.setTextColor(MUTED);
        desc.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = dp(10);
        box.addView(desc, descLp);

        Button retry = new Button(this);
        retry.setText("重新加载");
        retry.setTextColor(Color.WHITE);
        retry.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(
                dp(150), ViewGroup.LayoutParams.WRAP_CONTENT);
        retryLp.topMargin = dp(22);
        retry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                offlineView.setVisibility(View.GONE);
                web.setVisibility(View.VISIBLE);
                web.reload();
            }
        });
        box.addView(retry, retryLp);
        return box;
    }

    private void showOffline() {
        if (offlineView != null) offlineView.setVisibility(View.VISIBLE);
        if (web != null) web.setVisibility(View.INVISIBLE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.0.0";
        }
    }

    private int versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 1;
        }
    }

    private void toast(String msg) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void dialog(String title, String message) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("知道了", null)
                .show();
    }

    private void openExternal(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (Exception e) {
            toast("无法打开链接");
        }
    }

    private void maybeAutoCheck() {
        long last = prefs.getLong("last_check", 0L);
        if (System.currentTimeMillis() - last >= AUTO_CHECK_INTERVAL_MS) {
            checkUpdate(false);
        }
    }

    private void checkUpdate(final boolean manual) {
        if (downloading) {
            if (manual) toast("正在下载更新，请稍候");
            return;
        }
        if (checkingUpdate) {
            if (manual) toast("正在检查更新…");
            return;
        }
        checkingUpdate = true;
        if (manual) toast("正在检查更新…");
        new Thread(new Runnable() {
            @Override public void run() {
                AppUpdater.Info info = null;
                String error = null;
                try {
                    info = AppUpdater.fetch();
                } catch (Exception e) {
                    error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                }
                final AppUpdater.Info found = info;
                final String err = error;
                ui.post(new Runnable() {
                    @Override public void run() {
                        checkingUpdate = false;
                        if (err != null) {
                            if (manual) dialog("检查更新失败", "无法获取版本信息：" + err + "\n\n请检查网络后重试。");
                            return;
                        }
                        prefs.edit().putLong("last_check", System.currentTimeMillis()).apply();
                        if (found.versionCode <= versionCode()) {
                            if (manual) dialog("已是最新版本", "当前版本 v" + versionName() + "，无需更新。");
                            return;
                        }
                        showUpdateDialog(found);
                    }
                });
            }
        }).start();
    }

    private void showUpdateDialog(final AppUpdater.Info info) {
        StringBuilder sb = new StringBuilder();
        if (info.notes != null && !info.notes.isEmpty()) {
            sb.append("更新内容：\n").append(info.notes).append("\n\n");
        }
        if (info.size > 0) {
            sb.append("安装包大小：")
                    .append(String.format(Locale.US, "%.1f MB", info.size / 1048576.0))
                    .append("\n");
        }
        sb.append("下载完成后会打开系统安装界面，确认即可覆盖安装，原有设置会保留。");
        new AlertDialog.Builder(this)
                .setTitle("发现新版本 v" + info.versionName)
                .setMessage(sb.toString())
                .setPositiveButton("下载并安装", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        startDownload(info);
                    }
                })
                .setNegativeButton("稍后", null)
                .show();
    }

    private void startDownload(final AppUpdater.Info info) {
        if (downloading) return;
        downloading = true;
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle("正在下载 v" + info.versionName);
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);
        pd.setProgress(0);
        pd.setCancelable(true);
        pd.setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
            @Override public void onCancel(android.content.DialogInterface d) {
                cancelled.set(true);
            }
        });
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    File apk = AppUpdater.download(MainActivity.this, info,
                            new AppUpdater.Progress() {
                                @Override public void onProgress(final int pct, long done, long total) {
                                    ui.post(new Runnable() {
                                        @Override public void run() {
                                            if (!isFinishing() && pd.isShowing()) {
                                                pd.setProgress(pct);
                                                pd.setMessage(pct + "%");
                                            }
                                        }
                                    });
                                }
                            }, cancelled);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            downloading = false;
                            if (!isFinishing() && pd.isShowing()) pd.dismiss();
                            if (!cancelled.get()) promptInstall(apk);
                        }
                    });
                } catch (Exception e) {
                    final String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                    ui.post(new Runnable() {
                        @Override public void run() {
                            downloading = false;
                            if (!isFinishing() && pd.isShowing()) pd.dismiss();
                            if (!cancelled.get()) {
                                dialog("更新失败", "下载或校验失败：" + msg + "\n\n可以稍后重试。");
                            }
                        }
                    });
                }
            }
        }).start();
    }

    private void promptInstall(File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle("需要允许安装应用")
                    .setMessage("系统要求你允许本应用安装更新。点击「去设置」打开开关，然后回到应用再点一次「检查更新」。")
                    .setPositiveButton("去设置", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            try {
                                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + getPackageName())));
                            } catch (Exception e) {
                                toast("请到系统设置中允许安装未知应用");
                            }
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        try {
            AppUpdater.install(this, apk);
        } catch (Exception e) {
            dialog("无法打开安装器", "安装包已下载，但无法调起系统安装界面：" + e.getMessage());
        }
    }

    private void saveBase64(final String name, final String mime, final String data) {
        final String safe = sanitizeFilename(name);
        final byte[] bytes;
        try {
            bytes = Base64.decode(data, Base64.DEFAULT);
        } catch (Exception e) {
            toast("导出失败：数据无效");
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                String where;
                try {
                    String useMime = mime == null ? "text/csv" : mime;
                    int semi = useMime.indexOf(';');
                    if (semi > 0) useMime = useMime.substring(0, semi);
                    if (Build.VERSION.SDK_INT >= 29) {
                        where = MediaStoreDownload.save(MainActivity.this, safe, useMime, bytes);
                    } else {
                        File base = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                        if (base == null) base = getFilesDir();
                        File dir = new File(base, "PU++");
                        if (!dir.exists() && !dir.mkdirs()) throw new Exception("无法创建目录");
                        File f = new File(dir, safe);
                        FileOutputStream os = new FileOutputStream(f);
                        try {
                            os.write(bytes);
                        } finally {
                            os.close();
                        }
                        where = f.getAbsolutePath();
                    }
                } catch (Exception e) {
                    final String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                    ui.post(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(MainActivity.this, "导出失败：" + msg, Toast.LENGTH_LONG).show();
                        }
                    });
                    return;
                }
                final String path = where;
                ui.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(MainActivity.this, "已导出到 " + path, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private String sanitizeFilename(String name) {
        String out = name == null ? "export.csv" : name;
        out = out.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
        if (out.isEmpty()) out = "export.csv";
        if (out.length() > 120) {
            int dot = out.lastIndexOf('.');
            String ext = dot > 0 ? out.substring(dot) : "";
            out = out.substring(0, 120 - ext.length()) + ext;
        }
        if (!out.toLowerCase(Locale.US).endsWith(".csv")) out += ".csv";
        return out;
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackAt < 2000L) {
            super.onBackPressed();
        } else {
            lastBackAt = now;
            toast("再按一次退出");
        }
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (blocked) return;
        if (!Guard.ok(this)) {
            blocked = true;
            Guard.report(this);
            return;
        }
        if (web != null) web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            ViewGroup parent = (ViewGroup) web.getParent();
            if (parent != null) parent.removeView(web);
            web.removeAllViews();
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** 单独成类，避免 Android 9 及以下在类加载阶段解析 API 29 的 MediaStore.Downloads。 */
    private static final class MediaStoreDownload {
        static String save(Context ctx, String name, String mime, byte[] data) throws Exception {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/PU++");
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri item = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (item == null) throw new Exception("无法创建文件");
            OutputStream os = ctx.getContentResolver().openOutputStream(item, "w");
            if (os == null) throw new Exception("无法写入文件");
            try {
                os.write(data);
            } finally {
                os.close();
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            ctx.getContentResolver().update(item, done, null, null);
            return "下载/PU++/" + name;
        }
    }

    /** 只允许本站页面调用 JS 桥，避免页面内被注入的第三方内容借用原生能力。 */
    private boolean bridgeAllowed() {
        String url = currentPageUrl;
        return url != null && isSiteUrl(url);
    }

    private class Bridge {
        @JavascriptInterface
        public String getVersionName() {
            if (!bridgeAllowed()) return "";
            return versionName();
        }

        @JavascriptInterface
        public int getVersionCode() {
            if (!bridgeAllowed()) return 0;
            return versionCode();
        }

        @JavascriptInterface
        public void checkUpdate() {
            if (!bridgeAllowed()) return;
            runOnUiThread(new Runnable() {
                @Override public void run() { MainActivity.this.checkUpdate(true); }
            });
        }

        @JavascriptInterface
        public void openExternal(final String url) {
            if (!bridgeAllowed()) return;
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    try {
                        MainActivity.this.openExternal(Uri.parse(url));
                    } catch (Exception e) {
                        toast("无法打开链接");
                    }
                }
            });
        }

        @JavascriptInterface
        public void toast(final String msg) {
            if (!bridgeAllowed()) return;
            MainActivity.this.toast(msg);
        }

        @JavascriptInterface
        public void saveBase64(String name, String mime, String data) {
            if (!bridgeAllowed()) return;
            MainActivity.this.saveBase64(name, mime, data);
        }
    }
}
