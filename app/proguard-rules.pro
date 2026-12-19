# Keep JavascriptInterface methods so WebView JS can call AndroidBridge.onResult(...)
-keepattributes JavascriptInterface
-keepclassmembers class com.myrouter.app.data.router.WebViewBridge$JsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.myrouter.app.ui.learn.LearnModeBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep AndroidX Security Crypto classes
-keepclassmembers class androidx.security.crypto.** { *; }
-dontwarn com.google.errorprone.annotations.**
