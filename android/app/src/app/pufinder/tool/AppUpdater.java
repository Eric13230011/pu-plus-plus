package app.pufinder.tool;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

final class AppUpdater {
    static final String MANIFEST = "https://nuist-pu-2026-11.pages.dev/app/latest.json";
    private static final String HOST = "nuist-pu-2026-11.pages.dev";
    private static final String MIME = "application/vnd.android.package-archive";

    private AppUpdater() {
    }

    static class Info {
        int versionCode;
        String versionName = "";
        String apkUrl = "";
        String sha256 = "";
        String notes = "";
        long size = 0;
    }

    interface Progress {
        void onProgress(int percent, long done, long total);
    }

    static Info fetch() throws Exception {
        JSONObject o = new JSONObject(read(MANIFEST + "?t=" + System.currentTimeMillis()));
        Info info = new Info();
        info.versionCode = o.getInt("versionCode");
        info.versionName = o.optString("versionName", String.valueOf(info.versionCode));
        info.apkUrl = absolute(o.getString("apkUrl"));
        info.sha256 = o.optString("sha256", "").toLowerCase(Locale.US);
        info.size = o.optLong("size", 0L);
        StringBuilder notes = new StringBuilder();
        JSONArray arr = o.optJSONArray("notes");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                String line = arr.optString(i, "").trim();
                if (line.isEmpty()) continue;
                if (notes.length() > 0) notes.append('\n');
                notes.append("· ").append(line);
            }
        }
        info.notes = notes.toString();
        return info;
    }

    static File download(Context ctx, Info info, Progress cb, AtomicBoolean cancel) throws Exception {
        File dir = ctx.getExternalFilesDir("updates");
        if (dir == null) dir = new File(ctx.getFilesDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建更新目录");

        String name = Uri.parse(info.apkUrl).getLastPathSegment();
        if (name == null || name.isEmpty()) name = "pufinder-update.apk";
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (!name.toLowerCase(Locale.US).endsWith(".apk")) name = name + ".apk";

        File tmp = new File(dir, name + ".part");
        File out = new File(dir, name);
        if (out.exists() && !out.delete()) throw new IOException("无法清理旧安装包");

        HttpURLConnection c = null;
        try {
            c = open(info.apkUrl, 20000);
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);

            long total = info.size > 0 ? info.size : c.getContentLength();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            long done = 0L;
            int lastPct = -1;
            InputStream in = c.getInputStream();
            FileOutputStream os = new FileOutputStream(tmp);
            try {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (cancel.get()) throw new IOException("已取消");
                    os.write(buf, 0, n);
                    md.update(buf, 0, n);
                    done += n;
                    if (total > 0) {
                        int pct = (int) Math.min(100L, done * 100L / total);
                        if (pct != lastPct) {
                            lastPct = pct;
                            cb.onProgress(pct, done, total);
                        }
                    }
                }
            } finally {
                try { os.close(); } catch (Exception ignored) { }
                try { in.close(); } catch (Exception ignored) { }
            }

            if (done <= 0) throw new IOException("下载内容为空");
            if (total > 0 && done != total) throw new IOException("下载不完整");
            if (!info.sha256.isEmpty()) {
                String got = hex(md.digest());
                if (!got.equalsIgnoreCase(info.sha256)) {
                    throw new IOException("安装包校验失败");
                }
            }
            if (out.exists() && !out.delete()) throw new IOException("无法写入安装包");
            if (!tmp.renameTo(out)) throw new IOException("无法保存安装包");
            try {
                Guard.verifyUpdateApk(ctx, out);
            } catch (Exception e) {
                out.delete();
                throw e;
            }
            cb.onProgress(100, done, done);

            File[] old = dir.listFiles();
            if (old != null) {
                for (File f : old) {
                    if (!f.equals(out) && f.getName().toLowerCase(Locale.US).endsWith(".apk")) {
                        // 旧版本安装包不再需要，失败也不影响本次更新
                        f.delete();
                    }
                }
            }
            return out;
        } catch (Exception e) {
            tmp.delete();
            throw e;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static void install(Context ctx, File apk) {
        Uri uri = new Uri.Builder()
                .scheme("content")
                .authority(ApkProvider.AUTHORITY)
                .appendPath(apk.getName())
                .build();
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, MIME);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    private static String read(String url) throws IOException {
        HttpURLConnection c = null;
        try {
            c = open(url, 15000);
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            } finally {
                try { in.close(); } catch (Exception ignored) { }
            }
            return new String(bos.toByteArray(), "UTF-8");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static HttpURLConnection open(String url, int timeout) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeout);
        c.setReadTimeout(timeout);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "PuFinderApp/1.0");
        c.setRequestProperty("Cache-Control", "no-cache");
        return c;
    }

    private static String absolute(String path) throws Exception {
        if (path == null || path.trim().isEmpty()) throw new Exception("更新包地址缺失");
        String p = path.trim();
        Uri u = Uri.parse(p);
        if (!u.isAbsolute()) {
            if (p.startsWith("/")) p = p.substring(1);
            u = Uri.parse("https://" + HOST + "/" + p);
        }
        if (!"https".equalsIgnoreCase(u.getScheme()) || !HOST.equalsIgnoreCase(u.getHost())) {
            throw new Exception("更新包地址不可信");
        }
        return u.toString();
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.US, "%02x", b & 0xff));
        }
        return sb.toString();
    }
}
