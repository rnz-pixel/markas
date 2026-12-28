# Project specific ProGuard rules. Keep WebView JavaScript interfaces explicit.

# Methods the page calls; without this a release build could rename them.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
