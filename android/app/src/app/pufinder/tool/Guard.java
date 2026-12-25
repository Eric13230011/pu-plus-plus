package app.pufinder.tool;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Debug;

import java.io.File;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * 安装包完整性校验。
 *
 * 正式包使用固定签名证书，这里保存证书的 SHA-256（异或后存放）。
 * 二次打包换签名后无法通过校验；更新包下载完成后也会校验签名，
 * 避免更新渠道被替换成魔改包。
 *
 * 说明：客户端校验只能提高篡改成本，不能做到绝对不可逆。
 */
final class Guard {
    private static final int XOR = 0x5A;
    private static final int[] EXPECTED = {
            98, 59, 99, 105, 56, 62, 110, 107, 106, 57, 110, 109,
            63, 99, 105, 56, 60, 56, 107, 57, 104, 109, 105, 56,
            60, 98, 107, 99, 105, 110, 108, 104, 104, 111, 98, 110,
            105, 60, 111, 99, 105, 57, 62, 99, 111, 106, 59, 60,
            99, 56, 59, 108, 107, 105, 57, 110, 106, 60, 104, 109,
            109, 109, 63, 109
    };

    private Guard() {
    }

    /** 安装包签名、可调试标志、调试器连接任意一项异常都拒绝运行。 */
    static boolean ok(Context ctx) {
        try {
            if (Debug.isDebuggerConnected()) return false;
            ApplicationInfo ai = ctx.getApplicationInfo();
            if ((ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) return false;
            return expected().equals(currentCert(ctx));
        } catch (Throwable t) {
            return false;
        }
    }

    static void report(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        try {
            new android.app.AlertDialog.Builder(activity)
                    .setTitle("安装包校验失败")
                    .setMessage("当前安装包与官方发布版本不一致，可能被修改过。\n\n请从官方页面重新下载安装。")
                    .setPositiveButton("知道了", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            activity.finish();
                        }
                    })
                    .setCancelable(false)
                    .show();
        } catch (Throwable t) {
            activity.finish();
        }
    }

    static String currentCert(Context ctx) throws Exception {
        PackageManager pm = ctx.getPackageManager();
        String pkg = ctx.getPackageName();
        if (Build.VERSION.SDK_INT >= 28) {
            return Api28.installed(pm, pkg);
        }
        PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
        return sha256(pi.signatures);
    }

    /** 下载的更新包：包名一致 + 签名证书一致才允许安装。 */
    static void verifyUpdateApk(Context ctx, File apk) throws Exception {
        PackageManager pm = ctx.getPackageManager();
        String path = apk.getAbsolutePath();
        PackageInfo pi;
        String cert;
        if (Build.VERSION.SDK_INT >= 28) {
            pi = pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES);
            cert = pi == null ? "" : Api28.archive(pi);
        } else {
            pi = pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES);
            cert = pi == null ? "" : sha256(pi.signatures);
        }
        if (pi == null) throw new Exception("安装包无法解析");
        if (!ctx.getPackageName().equals(pi.packageName)) throw new Exception("安装包包名不匹配");
        if (!expected().equals(cert)) throw new Exception("安装包签名不匹配");
    }

    private static String expected() {
        char[] out = new char[EXPECTED.length];
        for (int i = 0; i < EXPECTED.length; i++) {
            out[i] = (char) (EXPECTED[i] ^ XOR);
        }
        return new String(out);
    }

    private static String sha256(Signature[] sigs) throws Exception {
        if (sigs == null || sigs.length == 0) return "";
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(sigs[0].toByteArray());
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            sb.append(String.format(Locale.US, "%02x", b & 0xff));
        }
        return sb.toString();
    }

    /** 单独成类，避免 Android 9 及以下在类加载阶段解析 API 28 的 SigningInfo。 */
    private static final class Api28 {
        static String installed(PackageManager pm, String pkg) throws Exception {
            return cert(pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES));
        }

        static String archive(PackageInfo pi) throws Exception {
            return cert(pi);
        }

        private static String cert(PackageInfo pi) throws Exception {
            if (pi == null || pi.signingInfo == null) return "";
            Signature[] arr = pi.signingInfo.hasMultipleSigners()
                    ? pi.signingInfo.getApkContentsSigners()
                    : pi.signingInfo.getSigningCertificateHistory();
            return sha256(arr);
        }
    }
}
