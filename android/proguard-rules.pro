# PU++ Android release rules (R8)
# 组件类名被 AndroidManifest 直接引用，必须保留类名。
-keep public class * extends android.app.Activity
-keep class app.pufinder.tool.ApkProvider { *; }

# 生命周期方法名保留，其余成员仍可混淆。
-keepclassmembers class app.pufinder.tool.MainActivity {
    protected void onCreate(android.os.Bundle);
    protected void onStart();
    protected void onResume();
    protected void onPause();
    protected void onStop();
    protected void onDestroy();
    public void onBackPressed();
    protected void onSaveInstanceState(android.os.Bundle);
    protected void onRestoreInstanceState(android.os.Bundle);
    public void onWindowFocusChanged(boolean);
}

# 完整性校验类整体保留：Api28 内部类不能被内联回低版本也会加载的类。
-keep class app.pufinder.tool.Guard { *; }
-keep class app.pufinder.tool.Guard$Api28 { *; }

# MediaStore.Downloads 只在 API 29+ 执行，保持独立类，避免低版本类加载失败。
-keep class app.pufinder.tool.MainActivity$MediaStoreDownload { *; }

# JS 桥的方法名由网页按字符串调用，不能混淆。
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# WebViewClient 的回调由框架反射调用，保留覆写方法名。
-keepclassmembers class * extends android.webkit.WebViewClient {
    public void onPageFinished(android.webkit.WebView, java.lang.String);
    public void onReceivedError(android.webkit.WebView, android.webkit.WebResourceRequest, android.webkit.WebResourceError);
    public boolean shouldOverrideUrlLoading(android.webkit.WebView, android.webkit.WebResourceRequest);
}

-dontwarn android.**
